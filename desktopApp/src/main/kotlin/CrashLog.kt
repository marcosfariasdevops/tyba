package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JOptionPane
import javax.swing.SwingUtilities

/**
 * Saves every uncaught throwable of any thread as a report in [store]: the UI thread ends there too, and so do a coroutine that met an Error or an
 * exception that wraps one, and one whose own report could not be saved (`reportingScope`).
 * The first OutOfMemoryError also shows [notice], which is loaded in [scope] now because it may not load once the heap is full.
 */
internal fun installCrashLog(store: CrashStore, scope: CoroutineScope, notice: suspend () -> String) {
    val text = AtomicReference<String?>(null)
    val told = AtomicBoolean(false)
    scope.launch { text.set(notice()) }
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, e ->
        store.record(thread.name, e)
        val shown = text.get()
        if (e.isOutOfMemory() && shown != null && told.compareAndSet(false, true)) {
            SwingUtilities.invokeLater { JOptionPane.showMessageDialog(null, shown, "Tyba", JOptionPane.ERROR_MESSAGE) }
        }
        previous?.uncaughtException(thread, e) ?: e.printStackTrace()
    }
}

internal fun Throwable.isOutOfMemory(): Boolean = generateSequence(this) { it.cause?.takeIf { c -> c !== it } }.take(8).any { it is OutOfMemoryError }
