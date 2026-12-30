package io.gitlab.marcosfariasdev.tyba.sharedlogic.crash

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/** Saves an exception that no coroutine caught as a crash report, and the app goes on. An [Error], an exception that wraps one, or one that cannot be saved goes to the platform's own handler. */
internal val reportUncaught: CoroutineExceptionHandler = CoroutineExceptionHandler { _, e ->
    // why: what this handler throws reaches the platform's handler, which on Android ends the app; an Error leaves nothing worth going on with
    if (e.holdsError() || CrashReports.store?.record("coroutine", e) == null) throw e
    // why: the scripts in scripts/ios fail on this line, and a terminal shows it
    println("tyba: uncaught ${e.stackTraceToString()}")
}

// why: the desktop's out of memory notice looks through the causes too (CrashLog.kt); 8 deep, since causes can form a circle
private fun Throwable.holdsError(): Boolean = generateSequence(this) { it.cause }.take(8).any { it !is Exception }

/** A scope for work that outlives the call or the screen that starts it: a coroutine that fails leaves the others running, and what it did not catch becomes a crash report. Whoever makes it cancels it. */
public fun reportingScope(dispatcher: CoroutineDispatcher): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher + reportUncaught)
