package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import kotlinx.coroutines.CancellationException

/** The one text for a failure shown to the user or stored as a lastError. */
public fun Throwable.errorText(): String = generateSequence(this) { it.cause?.takeIf { c -> c !== it } }.take(8)
    .firstNotNullOfOrNull { t -> t.message?.trim()?.takeIf { it.isNotEmpty() && it != "null" } }
    ?: this::class.simpleName ?: "error"

/** The one "not installed" outcome. */
public fun notInstalled(source: String): ExtensionRejected = ExtensionRejected("extension not installed: $source")

/**
 * Runs [block] on [source]'s runtime, opened for this call and closed after (also on failure or cancellation). Not installed: throws [notInstalled].
 * A failure that looks like a block runs [block] once more through a paired device ([io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay.reroute]).
 */
public suspend inline fun <T> Library.callSource(source: String, sourceId: String? = null, block: (ExtensionRuntime) -> T): T {
    val watch = sourceRelay.watch(source)
    while (true) {
        try {
            return (extensions.openRuntime(source, sourceId) ?: throw notInstalled(source)).use(block).also { sourceRelay.succeeded(watch) }
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            if (!sourceRelay.reroute(watch, e)) throw e
        }
    }
}

/** Like [callSource]; null when [source] is not installed or no longer loads ([ExtensionUnloadable]). Any other failure to open, or one inside [block], still throws. */
public suspend inline fun <T> Library.callSourceOrNull(source: String, sourceId: String? = null, block: (ExtensionRuntime) -> T): T? {
    val watch = sourceRelay.watch(source)
    while (true) {
        try {
            return extensions.openRuntime(source, sourceId)?.use(block).also { sourceRelay.succeeded(watch) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ExtensionUnloadable) {
            // why: an OrNull caller asks whether the source can answer at all; the rejection itself shows where callSource reports source errors
            CrashReports.error("extension", e)
            return null
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            if (!sourceRelay.reroute(watch, e)) throw e
        }
    }
}

/** How one item of a [forEachOfSource] batch ended. */
public sealed interface CallOutcome {
    public data object Ok : CallOutcome
    public data class Failed(val error: String) : CallOutcome
    public data object NotInstalled : CallOutcome
}

/**
 * Opens [source] once and runs [each] for every item in order; one item's failure does not stop the rest.
 * Not installed: every item is [CallOutcome.NotInstalled]. Opening throws: every item is [CallOutcome.Failed] with that text.
 * [onOutcome] runs after each item. CancellationException always propagates; the runtime is closed at the end.
 */
public suspend fun <K> Library.forEachOfSource(
    source: String,
    items: List<K>,
    onOutcome: suspend (K, CallOutcome) -> Unit,
    each: suspend (ExtensionRuntime, K) -> Unit,
) {
    val rt = try {
        extensions.openRuntime(source)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the failure is reported, never fatal here; CancellationException is rethrown above
        CrashReports.error("extension", e)
        val failed = CallOutcome.Failed(e.errorText())
        for (k in items) onOutcome(k, failed)
        return
    }
    if (rt == null) {
        for (k in items) onOutcome(k, CallOutcome.NotInstalled)
        return
    }
    rt.use {
        for (k in items) {
            val outcome = try {
                each(rt, k)
                CallOutcome.Ok
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: the failure is reported, never fatal here; CancellationException is rethrown above
                CrashReports.error("extension", e)
                CallOutcome.Failed(e.errorText())
            }
            onOutcome(k, outcome)
        }
    }
}
