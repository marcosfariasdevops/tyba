package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * [block]'s result, with an [Exception] it throws as the failure; a [CancellationException] and an [Error] are not caught.
 *
 * why: a call into an extension (untrusted code), into what it described, or a read of a file or a reply an outsider wrote, can fail with
 * whatever its script, the parser, the network or the store throws, so the caller cannot name the exceptions to catch; it reports the failure
 * and goes on. This is the one place that owns that catch-all, in place of a `@Suppress("TooGenericExceptionCaught")` per site. A coroutine
 * that is cancelled must stop, so a bare `runCatching` (it also catches [CancellationException]) is not enough, and an [Error] (out of memory,
 * a broken JVM) is not a failure of the call. A call a person asked for (a tap, a search, an import) uses this, and so does a one-off pass
 * that is not repeated on its own; a loop uses [runCatchingContained]. So does a call a person asked for whose site already contained an [Error]
 * as that call's own failure (it showed it, as the stream detail read or the downloads move do): switching it here would let the Error leave a
 * screen action that used to report it, so such a site keeps [runCatchingContained] and only its cancellation changes.
 */
public inline fun <T> runCatchingExceptions(block: () -> T): Result<T> = runCatching(block).onFailure { if (it is CancellationException || it !is Exception) throw it }

/**
 * [block]'s result, with anything it throws, an [Error] included, as the failure; only a [CancellationException] is not caught.
 *
 * why: for a loop, a queue or a scheduled pass that has to outlive one bad run, where an Error that left would stop every run after it (a
 * background loop, a collector) or come back on every launch (a persisted queue). The caller says what an Error costs it: it records it,
 * goes on, or records it and rethrows it when [isFatal]. [runCatchingExceptions] is the default, for a call whose caller is not such a loop.
 */
public inline fun <T> runCatchingContained(block: () -> T): Result<T> = runCatching(block).onFailure { if (it is CancellationException) throw it }

/**
 * [block]'s result, with anything it throws as the failure, unless the calling coroutine itself was cancelled: then that cancellation leaves.
 *
 * why: a [CancellationException] does not always mean that this coroutine must stop. A timeout is one, and so is what a closed channel, a
 * cancelled client or another coroutine's result throws, and to the caller that is a failure like any other. For the site that has to tell
 * these apart (an accept loop, a connection of a proxy, a decode others wait for); [runCatchingContained] and [runCatchingExceptions] let every
 * cancellation leave.
 */
public suspend inline fun <T> runCatchingUnlessCancelled(block: () -> T): Result<T> = runCatching(block).onFailure { currentCoroutineContext().ensureActive() }

/**
 * Whether this is an [Error] that leaves the process unable to go on, so a loop that contains the other Errors still lets it leave: on the
 * JVM and Android a `VirtualMachineError` (out of memory, an internal error, an unknown error) except a stack overflow. Any other
 * Error (a stack overflow, a class that does not link, an assertion, a `NotImplementedError`, a script engine's own) belongs to the one item
 * that threw it, and an [Exception] is never fatal.
 *
 * why: a stack overflow has unwound when it is caught and a source's own data can cause it (a deeply nested value), so letting it leave would
 * end a scheduled refresh on every launch while that channel is due; a `LinkageError` from an extension that does not link fails that source,
 * not the app. What is left is the VM itself failing, which is not an item's failure, so it leaves.
 */
public expect fun Throwable.isFatal(): Boolean
