@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDownloadDelegateProtocol
import platform.Foundation.NSURLSessionDownloadTask
import platform.Foundation.NSURLSessionTask
import platform.Foundation.setValue
import platform.Foundation.valueForHTTPHeaderField
import platform.darwin.NSObject
import kotlin.concurrent.Volatile

private const val SESSION = "io.gitlab.marcosfariasdev.tyba.downloads"
private const val FIRST_ERROR_STATUS = 400

/** Where a task writes, and from which byte on. It travels in the task's description, since the app may be gone before the task ends. */
private data class Target(val file: String, val from: Long) {
    fun encode() = "$from $file"

    companion object {
        fun of(task: NSURLSessionTask): Target? {
            val (from, file) = task.taskDescription?.split(' ', limit = 2)?.takeIf { it.size == 2 } ?: return null
            return from.toLongOrNull()?.let { Target(file, it) }
        }
    }
}

/**
 * [SystemDownloads] on a background NSURLSession, into files under [root], which moves with an update of the app. [handOver] is what the
 * app's time allows. One per process, made at start, since iOS hands it what ended while the app was gone; [onDelivered] is called, on any
 * thread, once it has all of that.
 */
// why: such a session takes no proxy that the app can answer for, since a suspended app answers nobody, so a routed app never uses it (ADR 0009)
public class IosSystemDownloads(private val root: Path, private val network: AppNetwork, handOver: Flow<HandOver>, scope: CoroutineScope, private val onDelivered: () -> Unit) : SystemDownloads {
    private class Running(val task: NSURLSessionTask) {
        val end = CompletableDeferred<Boolean>()

        @Volatile var progress: (done: Long, total: Long?) -> Unit = { _, _ -> }
    }

    private val lock = newLock()

    /** By [Target.file]. Guarded by [lock]. */
    private val running = mutableMapOf<String, Running>()

    /** The files the app writes itself, which no task may touch. Guarded by [lock]. */
    private val ours = mutableSetOf<String>()

    /** The files that what iOS fetched is being written into. Guarded by [lock]. */
    private val landing = mutableMapOf<String, CompletableDeferred<Unit>>()

    /** Done once the tasks of an earlier run are in [running]. */
    private val found = CompletableDeferred<Unit>()

    /** True once the stored settings apply, or cannot be read, which counts as routed; until then nobody knows the route. */
    private val stored = flow {
        emit(false)
        try {
            network.awaitStored()
        } catch (_: IOException) {
            // why: such a network is routed, which is all there is to know
        }
        emit(true)
    }

    override val wanted: StateFlow<HandOver> = combine(handOver, stored, network.changes) { what, known, _ -> what.takeIf { known && !network.routed } ?: HandOver.NOTHING }
        .stateIn(scope, SharingStarted.Eagerly, HandOver.NOTHING)

    private val delegate = object : NSObject(), NSURLSessionDownloadDelegateProtocol {
        override fun URLSession(session: NSURLSession, downloadTask: NSURLSessionDownloadTask, didFinishDownloadingToURL: NSURL) {
            // why: iOS deletes the file when this returns
            val target = Target.of(downloadTask) ?: return
            val response = downloadTask.response as? NSHTTPURLResponse ?: return
            val fetched = didFinishDownloadingToURL.path?.toPath() ?: return
            val answer = RestAnswer(target.from, response.statusCode.toInt(), response.valueForHTTPHeaderField("Content-Range"))
            val landed = CompletableDeferred<Unit>()
            if (!lock.withLock { (target.file !in ours).also { if (it) landing[target.file] = landed } }) return
            val whole = try {
                putRest(root / target.file, fetched, answer)
            } catch (_: IOException) {
                // why: a full disk leaves a shorter start of the same file, from which the next try goes on
                false
            } finally {
                lock.withLock { landing.remove(target.file) }
                landed.complete(Unit)
            }
            if (whole) lock.withLock { running[target.file] }?.end?.complete(true)
        }

        override fun URLSession(session: NSURLSession, downloadTask: NSURLSessionDownloadTask, didWriteData: Long, totalBytesWritten: Long, totalBytesExpectedToWrite: Long) {
            val target = Target.of(downloadTask) ?: return
            val from = if ((downloadTask.response as? NSHTTPURLResponse)?.statusCode?.toInt() == 206) target.from else 0
            lock.withLock { running[target.file] }?.progress?.invoke(from + totalBytesWritten, knownTotal(root / target.file))
        }

        override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didCompleteWithError: NSError?) {
            val target = Target.of(task) ?: return
            val ended = lock.withLock { running[target.file]?.takeIf { it.task.taskIdentifier == task.taskIdentifier }?.also { running.remove(target.file) } } ?: return
            val status = (task.response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 0
            // why: a whole file completed it already, and then this changes nothing
            ended.end.completeExceptionally(
                IOException(
                    when {
                        didCompleteWithError != null -> didCompleteWithError.localizedDescription
                        status >= FIRST_ERROR_STATUS -> "HTTP $status"
                        else -> "The server sent another file than before"
                    },
                ),
            )
        }

        override fun URLSessionDidFinishEventsForBackgroundURLSession(session: NSURLSession) = onDelivered()
    }

    private val session = NSURLSession.sessionWithConfiguration(
        NSURLSessionConfiguration.backgroundSessionConfigurationWithIdentifier(SESSION).apply {
            setSessionSendsLaunchEvents(true)
            setHTTPCookieStorage(null)
            setURLCache(null)
            setRequestCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
        },
        delegate,
        delegateQueue = null,
    )

    init {
        session.getAllTasksWithCompletionHandler { tasks ->
            lock.withLock {
                for (task in tasks.orEmpty().filterIsInstance<NSURLSessionTask>()) {
                    val _ = Target.of(task)?.let { running.getOrPut(it.file) { Running(task) } } ?: task.cancel()
                }
            }
            found.complete(Unit)
            if (wanted.value == HandOver.NOTHING) giveBackWaiting()
        }
        scope.launch { wanted.collect { if (it == HandOver.NOTHING) giveBackWaiting() } }
        scope.launch {
            found.await()
            // why: until the stored settings apply nobody knows the route, and what already runs began on a direct one
            stored.first { it }
            network.changes.collect { if (network.routed) giveBackAll() }
        }
    }

    override fun isFetching(base: String): Boolean = lock.withLock { running.keys.any { it.isOf(base) } }

    override suspend fun join(part: Path, onProgress: (done: Long, total: Long?) -> Unit): Boolean {
        found.await()
        val file = part.relativeTo(root).toString()
        val left = lock.withLock { running[file] ?: null.also { ours += file } }
        if (left != null) return waitFor(file, left, onProgress)
        landed(file)
        return false
    }

    override suspend fun fetch(rest: RestOfFile, onProgress: (done: Long, total: Long?) -> Unit): Boolean {
        val file = rest.part.relativeTo(root).toString()
        val address = NSURL.URLWithString(rest.url) ?: throw IOException("This address cannot be read")
        val from = rest.part.size()
        val request = NSMutableURLRequest(address).apply {
            rest.headers.forEach { (name, value) -> setValue(value, forHTTPHeaderField = name) }
            setValue("bytes=$from-", forHTTPHeaderField = "Range")
            setAllowsCellularAccess(!rest.unmeteredOnly)
            setAllowsExpensiveNetworkAccess(!rest.unmeteredOnly)
        }
        val started = lock.withLock {
            // why: checked with the lock held, so a route that changes now finds the task and stops it
            if (network.routed) return@withLock null
            Running(session.downloadTaskWithRequest(request)).also {
                it.task.taskDescription = Target(file, from).encode()
                running[file] = it
                ours -= file
                it.task.resume()
            }
        } ?: return false
        return waitFor(file, started, onProgress)
    }

    private suspend fun waitFor(file: String, running: Running, onProgress: (done: Long, total: Long?) -> Unit): Boolean {
        running.progress = onProgress
        val whole = try {
            running.end.await()
        } catch (e: CancellationException) {
            giveBack(file, running)
            throw e
        } catch (e: IOException) {
            lock.withLock { ours += file }
            throw e
        }
        if (!whole) {
            lock.withLock { ours += file }
            landed(file)
        }
        return whole
    }

    /** Waits for what is being written into [file], which began before the file was the app's own. */
    private suspend fun landed(file: String) {
        lock.withLock { landing[file] }?.await()
    }

    override suspend fun stop(part: Path) {
        found.await()
        val file = part.relativeTo(root).toString()
        lock.withLock { running[file] }?.let { giveBack(file, it) }
        lock.withLock { ours += file }
        landed(file)
    }

    override suspend fun stopAll(base: String) {
        found.await()
        lock.withLock { running.filterKeys { it.isOf(base) } }.forEach { (file, task) -> giveBack(file, task) }
    }

    private fun String.isOf(base: String) = substringAfterLast('/').startsWith("$base.")

    /** Stops [running], whose file is the app's own to fetch from here on. */
    private fun giveBack(file: String, running: Running) {
        lock.withLock {
            this.running.remove(file)
            ours += file
        }
        running.end.complete(false)
        running.task.cancel()
    }

    /** Takes back what has not started: iOS puts off a task made while the app was off the screen, until Wi-Fi and power if it likes. */
    private fun giveBackWaiting() = lock.withLock { running.filterValues { it.task.countOfBytesReceived == 0L } }.forEach { (file, task) -> giveBack(file, task) }

    private fun giveBackAll() = lock.withLock { running.toMap() }.forEach { (file, task) -> giveBack(file, task) }
}
