package io.gitlab.marcosfariasdev.tyba.desktop.webview

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal fun webView2WorkerCacheName(extensionId: String, script: String): String = "TybaWebView2-${cacheHash(extensionId)}-${cacheHash(script)}"

private fun cacheHash(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8))
    .take(8)
    .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

internal fun interface DesktopWebViewRunner {
    suspend fun run(command: HelperCommand, timeoutMillis: Long?): HelperResult

    suspend fun clear(extensionId: String, deleteStorage: () -> Unit = {}) = deleteStorage()
}

internal class ProcessDesktopWebViewRunner(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val commandLine: () -> List<String> = { helperProcessCommand() },
    private val idleMillis: Long = 60_000L,
    private val onFailure: (String) -> Unit = { Diagnostics.fact("last webview failure", it) },
) : DesktopWebViewRunner {
    private val entries = mutableMapOf<String, ExtensionWorker>()
    private val workerScope = CoroutineScope(ioDispatcher + SupervisorJob())

    override suspend fun run(command: HelperCommand, timeoutMillis: Long?): HelperResult = withEntry(command.extensionId) { entry ->
        val generation = entry.generation
        entry.requests.withLock {
            var worker: Worker? = null
            var completed = false
            try {
                withContext(ioDispatcher) {
                    val active = synchronized(entry) {
                        if (entry.generation != generation) throw ExtensionRejected("WebView helper was cleared")
                        File(command.storageDir).mkdirs()
                        entry.idle?.cancel()
                        entry.idle = null
                        if (entry.worker?.isAlive == false) entry.stop()
                        (entry.worker ?: start(command.extensionId).also { entry.worker = it }).also { worker = it }
                    }
                    val result = exchange(active, command, timeoutMillis)
                    currentCoroutineContext().ensureActive()
                    synchronized(entry) {
                        if (entry.worker !== active) throw ExtensionRejected("WebView helper was cleared")
                        if (result.ok && !result.cancelled && active.isAlive) {
                            scheduleIdle(command.extensionId, entry, active)
                        } else {
                            runCatchingContained { entry.stop() }
                        }
                    }
                    result
                }.also { completed = true }
            } finally {
                val active = worker
                if (!completed && active != null) {
                    withContext(NonCancellable + ioDispatcher) {
                        synchronized(entry) {
                            if (entry.worker === active) runCatchingContained { entry.stop() }
                        }
                    }
                }
            }
        }
    }

    override suspend fun clear(extensionId: String, deleteStorage: () -> Unit) = withEntry(extensionId) { entry ->
        withContext(ioDispatcher) {
            synchronized(entry) {
                entry.generation++
                try {
                    entry.stop()
                } finally {
                    clearWebView2WorkerCache(extensionId)
                    deleteStorage()
                }
            }
        }
    }

    private suspend fun exchange(worker: Worker, command: HelperCommand, timeoutMillis: Long?): HelperResult {
        try {
            val result = answer(worker, command, timeoutMillis)
            if (!result.ok) onFailure(webViewFailure(command, result.error, result.detail?.ifBlank { null } ?: worker.errorOutput()))
            return result
        } catch (e: ExtensionRejected) {
            // why: a helper the app cleared did not fail
            if (!worker.stopped.isCompleted) onFailure(webViewFailure(command, e.message, worker.errorOutput()))
            throw e
        }
    }

    private suspend fun answer(worker: Worker, command: HelperCommand, timeoutMillis: Long?): HelperResult {
        // Pipe I/O runs outside the caller's job. Teardown kills the writers before the caller releases the request lock.
        val read = CompletableDeferred<HelperResult>()
        Thread.startVirtualThread {
            val _ = runCatching { worker.exchange(command) }.fold(read::complete, read::completeExceptionally)
        }
        suspend fun awaitFrame(): HelperResult = select {
            worker.stopped.onAwait { throw ExtensionRejected("WebView helper was cleared") }
            read.onAwait { it }
        }
        return if (timeoutMillis == null) {
            awaitFrame()
        } else {
            withTimeoutOrNull(timeoutMillis + PROCESS_GRACE_MILLIS) { awaitFrame() }
                ?: throw ExtensionRejected("WebView timed out after ${timeoutMillis}ms")
        }
    }

    private fun start(extensionId: String): Worker {
        try {
            val cache = if (DesktopOs.current() == DesktopOs.WINDOWS) ensureWebView2WorkerCache(extensionId) else null
            val builder = ProcessBuilder(commandLine())
            dropLauncherOptions(builder.environment())
            if (cache != null) builder.environment()[WEBVIEW2_WORKER_CACHE] = cache.absolutePath
            return Worker(WebViewProcess.start(builder))
        } catch (_: IOException) {
            throw ExtensionRejected("Could not start the WebView helper")
        }
    }

    private fun scheduleIdle(extensionId: String, entry: ExtensionWorker, worker: Worker) {
        // The job identity also protects a reused worker from its preceding idle timer.
        val idle = workerScope.launch(start = CoroutineStart.LAZY) {
            delay(idleMillis)
            val idleJob = currentCoroutineContext()[Job]
            try {
                synchronized(entry) {
                    if (entry.worker === worker && entry.idle === idleJob) {
                        entry.stop()
                    }
                }
            } finally {
                prune(extensionId, entry)
            }
        }
        entry.idle = idle
        idle.start()
    }

    private suspend fun <T> withEntry(extensionId: String, operation: suspend (ExtensionWorker) -> T): T {
        val entry = synchronized(entries) { entries.getOrPut(extensionId, ::ExtensionWorker).also { it.users++ } }
        try {
            return operation(entry)
        } finally {
            synchronized(entries) { entry.users-- }
            prune(extensionId, entry)
        }
    }

    private fun prune(extensionId: String, entry: ExtensionWorker) {
        synchronized(entries) {
            if (entry.users == 0 && entry.worker == null) entries.remove(extensionId, entry)
        }
    }

    private class ExtensionWorker {
        val requests = Mutex()

        // The entry monitor covers process creation, teardown and storage deletion.
        @Volatile
        var worker: Worker? = null
        var idle: Job? = null

        @Volatile
        var generation = 0L

        // Guarded by the registry monitor, including callers waiting for requests.
        var users = 0

        fun stop() {
            idle?.cancel()
            idle = null
            val active = worker ?: return
            try {
                active.stop()
            } finally {
                worker = null
            }
        }
    }

    private class Worker(private val child: WebViewProcess) {
        private val input by lazy { child.process.outputStream.bufferedWriter(Charsets.UTF_8) }
        private val output by lazy { child.process.inputStream.bufferedReader(Charsets.UTF_8) }
        val isAlive: Boolean get() = child.process.isAlive
        val stopped = CompletableDeferred<Unit>()

        fun errorOutput(): String = child.errorOutput()

        fun exchange(command: HelperCommand): HelperResult {
            val frame = try {
                input.write(helperJson.encodeToString(HelperCommand.serializer(), command))
                input.write("\n")
                input.flush()
                output.readHelperFrame() ?: throw pipeEnded("WebView helper exited before replying")
            } catch (_: IOException) {
                throw pipeEnded("WebView helper connection closed")
            }
            return try {
                helperJson.decodeFromString(HelperResult.serializer(), frame)
            } catch (_: SerializationException) {
                throw ExtensionRejected("WebView helper sent an invalid response")
            }
        }

        // why: a pipe ends before its process does, and the failure note reads the error output of an ended one
        private fun pipeEnded(message: String): ExtensionRejected {
            child.awaitExit()
            return ExtensionRejected(message)
        }

        fun stop() {
            stopped.complete(Unit)
            child.close()
        }
    }

    private companion object {
        const val PROCESS_GRACE_MILLIS = 3_000L

        fun webView2WorkerCache(extensionId: String): File? {
            val localAppData = localAppData() ?: return null
            return File(localAppData, webView2WorkerCacheName(extensionId, WebView2Driver.buildWebView2Script()))
        }

        fun ensureWebView2WorkerCache(extensionId: String): File {
            val cache = webView2WorkerCache(extensionId)
                ?: throw ExtensionRejected("WebView2 needs a per-user local app data directory")
            val prefix = "TybaWebView2-${cacheHash(extensionId)}-"
            cache.parentFile?.listFiles().orEmpty()
                .filter { it.isDirectory && it.name.startsWith(prefix) && it.name != cache.name }
                .forEach { it.deleteRecursively() }
            if (!cache.isDirectory && !cache.mkdirs()) throw ExtensionRejected("Could not create the WebView2 worker cache")
            return cache
        }

        fun clearWebView2WorkerCache(extensionId: String) {
            if (DesktopOs.current() != DesktopOs.WINDOWS) return
            val localAppData = localAppData() ?: return
            val prefix = "TybaWebView2-${cacheHash(extensionId)}-"
            localAppData.listFiles().orEmpty()
                .filter { it.isDirectory && it.name.startsWith(prefix) }
                .forEach { it.deleteRecursively() }
        }

        fun localAppData(): File? = System.getenv("LOCALAPPDATA")?.let(::File)
            ?.takeIf { it.isAbsolute && it.isDirectory }
    }
}
