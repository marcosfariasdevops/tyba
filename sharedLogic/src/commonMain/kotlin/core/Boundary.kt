package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import kotlinx.coroutines.CancellationException

/**
 * [block]'s result, with an [Exception] it throws as the failure; a [CancellationException] and an [Error] are not caught.
 *
 * why: a call into an extension (untrusted code), into what it described, or a read of a file or a reply an outsider wrote, can fail with
 * whatever its script, the parser, the network or the store throws, so the caller cannot name the exceptions to catch; it reports the failure
 * and goes on. This is the one place that owns that catch-all, in place of a `@Suppress("TooGenericExceptionCaught")` per site. A coroutine
 * that is cancelled must stop, so a bare `runCatching` (it also catches [CancellationException]) is not enough, and an [Error] (out of memory,
 * a broken JVM) is not a failure of the call. A call a person asked for (a tap, a search, an import) uses this, and so does a one-off pass
 * that is not repeated on its own; a loop uses [runCatchingContained].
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
 * Whether this is an [Error] that leaves the process unable to go on, so a loop that contains the other Errors still lets it leave: on the
 * JVM and Android a `VirtualMachineError` (out of memory, a stack overflow, an internal error) or a `LinkageError` (a class that cannot load).
 * Any other Error (an assertion, a `NotImplementedError`, a script engine's own) belongs to the one item that threw it, and an [Exception] is
 * never fatal.
 *
 * why: a stack overflow from one source's data or an assertion in a parser is that item's failure, and ending the app for it, up to once per
 * item, is worse than counting it as a failed attempt; a broken VM is not an item's failure, so it leaves.
 */
public expect fun Throwable.isFatal(): Boolean
