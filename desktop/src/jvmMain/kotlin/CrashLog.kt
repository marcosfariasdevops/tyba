package io.gitlab.marcosfariasdev.tyba.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JOptionPane
import javax.swing.SwingUtilities

internal const val CRASH_LOG_MAX_BYTES: Long = 512 * 1024

/**
 * Appends every uncaught throwable of any thread (coroutines in Library.scope and the UI thread end there too) to [file].
 * The first OutOfMemoryError also shows [notice], which is loaded in [scope] now because it may not load once the heap is full.
 */
internal fun installCrashLog(file: File, scope: CoroutineScope, notice: suspend () -> String) {
    val text = AtomicReference<String?>(null)
    val told = AtomicBoolean(false)
    scope.launch { text.set(notice()) }
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, e ->
        appendCrash(file, thread.name, e)
        val shown = text.get()
        if (e.isOutOfMemory() && shown != null && told.compareAndSet(false, true)) {
            SwingUtilities.invokeLater { JOptionPane.showMessageDialog(null, shown, "Tyba", JOptionPane.ERROR_MESSAGE) }
        }
        previous?.uncaughtException(thread, e) ?: e.printStackTrace()
    }
}

/** Writes [e] with the time, [thread] and the heap cap to the end of [file], starting it over past [CRASH_LOG_MAX_BYTES]. Never throws. */
internal fun appendCrash(file: File, thread: String, e: Throwable, now: Instant = Instant.now()) {
    try {
        file.parentFile?.mkdirs()
        if (file.length() > CRASH_LOG_MAX_BYTES) file.delete()
        val heapCapMb = Runtime.getRuntime().maxMemory() / (1024 * 1024)
        file.appendText("$now [$thread] heap cap $heapCapMb MB\n${e.stackTraceToString()}\n")
    } catch (_: Throwable) {
        // why: the log must never throw out of the handler that is reporting a crash
    }
}

internal fun Throwable.isOutOfMemory(): Boolean = generateSequence(this) { it.cause?.takeIf { c -> c !== it } }.take(8).any { it is OutOfMemoryError }
