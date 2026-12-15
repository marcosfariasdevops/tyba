package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import kotlinx.coroutines.CancellationException

/**
 * [block]'s result, with an [Exception] it throws as the failure; a [CancellationException] and an [Error] are not caught.
 *
 * why: an extension is untrusted code, and a call into it, or a download of what it described, can fail with whatever its script, the network
 * or the store throws, so the caller cannot name the exceptions to catch; it reports the failure and goes on. This is the one place that
 * owns that catch-all, in place of a `@Suppress("TooGenericExceptionCaught")` per site. A coroutine that is cancelled must stop, so a bare
 * `runCatching` (it also catches [CancellationException]) is not enough, and an [Error] (out of memory, a broken JVM) is not a failure of
 * the call.
 */
@PublishedApi
internal inline fun <T> runCatchingExceptions(block: () -> T): Result<T> = runCatching(block).onFailure { if (it is CancellationException || it !is Exception) throw it }
