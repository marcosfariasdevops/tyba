package io.gitlab.marcosfariasdev.tyba.desktop.webview

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.Duration
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Owns a helper process and the browser processes it starts. */
internal class WebViewProcess private constructor(val process: Process, private val job: WindowsWebViewJob?) : AutoCloseable {
    private var closed = false
    private val errors = ErrorTail(process.errorStream)

    /** The end of what the process and its children wrote to their error output. */
    fun errorOutput(): String = errors.read(if (process.isAlive) 0 else ERROR_WAIT_MILLIS)

    override fun close() {
        if (closed) return
        closed = true
        try {
            job?.close()
        } finally {
            stopTree(process)
        }
    }

    /** Waits a moment for a process whose pipes failed to end, so [errorOutput] then reads to the end of what it wrote. */
    fun awaitExit() {
        process.waitFor(ERROR_WAIT_MILLIS, TimeUnit.MILLISECONDS)
    }

    fun awaitBrowserExit() {
        job?.awaitEmpty(500)
    }

    companion object {
        private const val ERROR_WAIT_MILLIS = 500L

        fun start(builder: ProcessBuilder): WebViewProcess {
            val process = builder.redirectError(ProcessBuilder.Redirect.PIPE).start()
            var started = false
            try {
                val job = if (DesktopOs.current() == DesktopOs.WINDOWS) WindowsWebViewJob.attach(process) else null
                return WebViewProcess(process, job).also { started = true }
            } finally {
                if (!started) stopTree(process)
            }
        }

        private fun stopTree(process: Process) {
            val root = process.toHandle()
            val descendants = root.descendants().use { it.toList() }
            val linux = DesktopOs.current() == DesktopOs.LINUX
            val group = if (linux) LinuxWebViewProcess.groupMembers(root.pid().toInt()) else emptyList()
            val tracked = (descendants + group).filter { it.pid() != ProcessHandle.current().pid() }.distinctBy { it.pid() }
            try {
                if (linux) LinuxWebViewProcess.killGroup(root, group)
            } finally {
                // Process.destroyForcibly may close a pipe held by a blocked reader or writer.
                if (root.isAlive) root.destroyForcibly()
                tracked.forEach { if (it.isAlive) it.destroyForcibly() }
            }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            if (!process.waitFor(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) {
                throw IOException("Could not stop the WebView process")
            }
            while (tracked.any { it.isAlive && (!linux || !LinuxWebViewProcess.hasExited(it)) }) {
                if (System.nanoTime() >= deadline) throw IOException("Could not stop the WebView subprocesses")
                Thread.sleep(10)
            }
        }
    }
}

/** Reads [stream] to its end, so its writer never waits on a full pipe, and keeps the last [MAX_CHARS] characters, from the first whole word. */
private class ErrorTail(private val stream: InputStream) {
    private val tail = StringBuilder()
    private var cut = false
    private val reader = Thread.startVirtualThread(::drain)

    fun read(waitMillis: Long): String {
        if (waitMillis > 0) reader.join(Duration.ofMillis(waitMillis))
        // why: half an address or password at the cut would not be recognised as one (webViewFailure)
        return synchronized(tail) { if (cut) tail.dropWhile { !it.isWhitespace() }.toString() else tail.toString() }
    }

    private fun drain() {
        try {
            stream.reader(Charsets.UTF_8).use { source ->
                val chunk = CharArray(MAX_CHARS)
                while (true) {
                    val count = source.read(chunk)
                    if (count < 0) return
                    synchronized(tail) {
                        tail.appendRange(chunk, 0, count)
                        if (tail.length > MAX_CHARS) {
                            tail.delete(0, tail.length - MAX_CHARS)
                            cut = true
                        }
                    }
                }
            }
        } catch (_: IOException) {
            // why: stopping the process closes its pipes, which ends the reading
        }
    }

    private companion object {
        const val MAX_CHARS = 16_000
    }
}

internal fun runCaptured(builder: ProcessBuilder, stdin: String, timeoutMillis: Long?): CapturedRun = WebViewProcess.start(builder).use { child ->
    val process = child.process
    val deadline = timeoutMillis?.let { System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(it) }
    val output = FutureTask {
        process.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(stdin) }
        process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().trim() }
    }
    Thread.startVirtualThread(output)
    try {
        if (deadline == null) {
            process.waitFor()
        } else if (!process.waitFor(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) {
            return@use CapturedRun(null, "", child.errorOutput())
        }
        // Give the closing WebView2 controller time to flush its profile before ending the job.
        if (process.exitValue() == 0) child.awaitBrowserExit()
        // Descendants can inherit stdout. Stop them before waiting for EOF after the native host exits.
        child.close()
        val wait = deadline?.let { (it - System.nanoTime()).coerceAtLeast(TimeUnit.SECONDS.toNanos(2)) }
            ?: TimeUnit.SECONDS.toNanos(2)
        CapturedRun(process.exitValue(), output.get(wait, TimeUnit.NANOSECONDS), child.errorOutput())
    } catch (_: TimeoutException) {
        CapturedRun(null, "", child.errorOutput())
    } catch (_: ExecutionException) {
        throw IOException("WebView subprocess I/O failed")
    } finally {
        output.cancel(true)
    }
}

internal data class CapturedRun(val exitCode: Int?, val stdout: String, val stderr: String = "") {
    val timedOut: Boolean get() = exitCode == null
}

internal object LinuxWebViewProcess {
    private const val SIGKILL = 9
    private val libc by lazy { Native.load(Platform.C_LIBRARY_NAME, WebViewHelperLibC::class.java) }

    fun protocolOutput(): FileOutputStream {
        // Isolate GTK/WebKit children for teardown and keep native stdout out of the protocol.
        val pid = ProcessHandle.current().pid().toInt()
        check(libc.setpgid(0, 0) == 0 || libc.getpgid(0) == pid) { "Could not isolate the WebView process group" }
        val output = FileOutputStream("/proc/self/fd/1", true)
        if (libc.dup2(2, 1) == 1) return output
        output.close()
        error("Could not reserve stdout for the WebView protocol")
    }

    fun killGroup(process: ProcessHandle, members: List<ProcessHandle>) {
        val pid = process.pid().toInt()
        if (members.isNotEmpty() || (process.isAlive && libc.getpgid(pid) == pid)) libc.kill(-pid, SIGKILL)
    }

    fun groupMembers(pgid: Int): List<ProcessHandle> {
        val current = ProcessHandle.current().pid()
        return File("/proc").listFiles().orEmpty().mapNotNull { entry ->
            val pid = entry.name.toLongOrNull() ?: return@mapNotNull null
            if (pid == current) return@mapNotNull null
            val stat = try {
                File(entry, "stat").readText()
            } catch (_: IOException) {
                return@mapNotNull null
            }
            val fields = stat.substringAfterLast(") ").split(' ')
            if (fields.getOrNull(2)?.toIntOrNull() != pgid) return@mapNotNull null
            ProcessHandle.of(pid).orElse(null)
        }
    }

    fun hasExited(process: ProcessHandle): Boolean {
        // A zombie has stopped using the profile even if the system has yet to reap it.
        val stat = File("/proc/${process.pid()}/stat")
        return try {
            stat.readText().substringAfterLast(") ").startsWith("Z ")
        } catch (_: IOException) {
            !process.isAlive
        }
    }
}

internal interface WebViewHelperLibC : Library {
    fun dup2(oldFd: Int, newFd: Int): Int
    fun setpgid(pid: Int, group: Int): Int
    fun getpgid(pid: Int): Int
    fun kill(pid: Int, signal: Int): Int
}

private class WindowsWebViewJob private constructor(private val job: Pointer) : AutoCloseable {
    override fun close() {
        try {
            if (!kernel.TerminateJobObject(job, 1)) throw IOException("Could not stop the WebView process job")
            if (!awaitEmpty(2_000)) throw IOException("WebView process job did not stop")
        } finally {
            kernel.CloseHandle(job)
        }
    }

    fun awaitEmpty(timeoutMillis: Long): Boolean {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
        Memory(48).use { accounting ->
            while (kernel.QueryInformationJobObject(job, BASIC_ACCOUNTING, accounting, accounting.size().toInt(), null)) {
                if (accounting.getInt(40L) == 0) return true
                if (System.nanoTime() >= deadline) break
                Thread.sleep(10)
            }
            return false
        }
    }

    companion object {
        private const val BASIC_ACCOUNTING = 1
        private const val EXTENDED_LIMITS = 9
        private const val KILL_ON_JOB_CLOSE = 0x2000
        private const val PROCESS_SET_QUOTA_AND_TERMINATE = 0x0101

        private val kernel by lazy { Native.load("kernel32", WebViewKernel32::class.java) }

        fun attach(process: Process): WindowsWebViewJob {
            val job = kernel.CreateJobObjectW(null, null) ?: throw IOException("Could not create the WebView process job")
            var attached = false
            try {
                // JOBOBJECT_EXTENDED_LIMIT_INFORMATION, including alignment of the 64-bit counters.
                Memory(if (Native.POINTER_SIZE == 8) 144L else 112L).use { info ->
                    info.clear()
                    info.setInt(16L, KILL_ON_JOB_CLOSE)
                    if (!kernel.SetInformationJobObject(job, EXTENDED_LIMITS, info, info.size().toInt())) {
                        throw IOException("Could not configure the WebView process job")
                    }
                }
                val target = kernel.OpenProcess(PROCESS_SET_QUOTA_AND_TERMINATE, false, process.pid().toInt())
                    ?: throw IOException("Could not open the WebView process for cleanup")
                try {
                    if (!kernel.AssignProcessToJobObject(job, target)) throw IOException("Could not contain the WebView process")
                    attached = true
                } finally {
                    kernel.CloseHandle(target)
                }
                return WindowsWebViewJob(job)
            } finally {
                if (!attached) kernel.CloseHandle(job)
            }
        }
    }
}

// why: JNA binds by name, so these are kernel32's functions
@Suppress("FunctionName")
internal interface WebViewKernel32 : StdCallLibrary {
    fun CreateJobObjectW(attributes: Pointer?, name: Pointer?): Pointer?
    fun SetInformationJobObject(job: Pointer, infoClass: Int, info: Pointer, length: Int): Boolean
    fun QueryInformationJobObject(job: Pointer, infoClass: Int, info: Pointer, length: Int, returnedLength: Pointer?): Boolean
    fun OpenProcess(access: Int, inheritHandle: Boolean, processId: Int): Pointer?
    fun AssignProcessToJobObject(job: Pointer, process: Pointer): Boolean
    fun TerminateJobObject(job: Pointer, exitCode: Int): Boolean
    fun CloseHandle(handle: Pointer): Boolean
}
