package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheWindow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Cached
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReuseHeadersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SourceStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFatal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.titles.TitlesReload
import kotlinx.coroutines.flow.Flow

/**
 * Calls to a source's runtime (docs/extensions.md), the page cache in front of them (docs/network.md) and the source's refresh stats.
 * Koin holds one; the library builds it over its extensions, source relay and titles reload while the split from it goes on (#724).
 */
public class SourceCalls internal constructor(
    @PublishedApi internal val extensions: ExtensionRepository,
    @PublishedApi internal val relay: SourceRelay,
    private val cache: ChannelCacheDao,
    private val prefs: PrefStore,
    private val titles: TitlesReload,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) {
    /**
     * Runs [block] on [source]'s runtime, opened for this call and closed after (also on failure or cancellation). Not installed: throws [notInstalled].
     * A failure that looks like a block runs [block] once more through a paired device ([SourceRelay.reroute]).
     */
    public suspend inline fun <T> callSource(source: String, sourceId: String? = null, block: (ExtensionRuntime) -> T): T {
        val watch = relay.watch(source)
        while (true) {
            runCatchingExceptions {
                (extensions.openRuntime(source, sourceId) ?: throw notInstalled(source)).use(block).also { relay.succeeded(watch) }
            }.fold(
                onSuccess = { return it },
                // why: the failure is reported, never fatal here; a cancellation is not caught
                onFailure = { e -> if (!relay.reroute(watch, e)) throw e },
            )
        }
    }

    /** Like [callSource]; null when [source] is not installed or no longer loads ([ExtensionUnloadable]). Any other failure to open, or one inside [block], still throws. */
    public suspend inline fun <T> callSourceOrNull(source: String, sourceId: String? = null, block: (ExtensionRuntime) -> T): T? {
        val watch = relay.watch(source)
        while (true) {
            runCatchingExceptions {
                extensions.openRuntime(source, sourceId)?.use(block).also { relay.succeeded(watch) }
            }.fold(
                onSuccess = { return it },
                onFailure = { e ->
                    if (e is ExtensionUnloadable) {
                        // why: an OrNull caller asks whether the source can answer at all; the rejection itself shows where callSource reports source errors
                        CrashReports.error("extension", e)
                        return null
                    }
                    // why: the failure is reported, never fatal here; a cancellation is not caught
                    if (!relay.reroute(watch, e)) throw e
                },
            )
        }
    }

    /**
     * Opens [source] once and runs [each] for every item in order; one item's failure does not stop the rest.
     * Not installed: every item is [CallOutcome.NotInstalled]. Opening throws: every item is [CallOutcome.Failed] with that text.
     * [onOutcome] runs after each item. CancellationException always propagates, and so does a fatal Error ([isFatal]), after its item's outcome; the runtime is closed at the end.
     */
    public suspend fun <K> forEachOfSource(
        source: String,
        items: List<K>,
        onOutcome: suspend (K, CallOutcome) -> Unit,
        each: suspend (ExtensionRuntime, K) -> Unit,
    ) {
        // why: a batch runs from the scheduled feed refresh, so what one item's script throws, an Error from the engine included (a stack overflow, a class that does not link), is that item's failure: an Error that left would end every refresh
        val rt = runCatchingContained { extensions.openRuntime(source) }.getOrElse { e ->
            // why: the failure is reported, never fatal here; a cancellation is not caught
            CrashReports.error("extension", e)
            val failed = CallOutcome.Failed(e.errorText())
            for (k in items) onOutcome(k, failed)
            if (e.isFatal()) throw e
            return
        }
        if (rt == null) {
            for (k in items) onOutcome(k, CallOutcome.NotInstalled)
            return
        }
        rt.use {
            for (k in items) {
                var fatal: Throwable? = null
                val outcome = runCatchingContained<CallOutcome> {
                    each(rt, k)
                    CallOutcome.Ok
                }.getOrElse { e ->
                    // why: the item's failure is reported and the rest go on, unless the VM itself failed (isFatal): then the batch ends after this outcome
                    CrashReports.error("extension", e)
                    if (e.isFatal()) fatal = e
                    CallOutcome.Failed(e.errorText())
                }
                onOutcome(k, outcome)
                fatal?.let { throw it }
            }
        }
    }

    /** [entry]'s value with its freshness, in one read; null when there is no row or it no longer decodes (an older JSON shape counts as absent). */
    internal suspend fun <T> read(entry: CacheEntry<T>): Cached<T>? {
        val row = cache.get(entry.source, entry.owner, entry.key) ?: return null
        val value = try {
            lenientJson.decodeFromString(entry.serializer, row.json)
        } catch (e: IllegalArgumentException) {
            // why: our own code wrote this row, so only a stale shape fails here (SerializationException is an IllegalArgumentException); a background pass must not fail its caller, and the error log keeps the cause for the user to export
            CrashReports.error("source-cache", e)
            return null
        }
        // why: a row fetched before its source's titles language changed holds the old language, so it is fetched again (docs/library.md)
        return Cached(value, isFresh(row.fetchedAtMillis, clock(), windowMillis(entry.window)) && !titles.stale(entry.source, row.fetchedAtMillis))
    }

    /** Stores [value] for [entry], stamped with [clock]. */
    internal suspend fun <T> write(entry: CacheEntry<T>, value: T) {
        cache.put(ChannelCacheEntry(entry.source, entry.owner, entry.key, lenientJson.encodeToString(entry.serializer, value), clock()))
    }

    /** The cached value while it is fresh, else [fetch]'s answer, stored. A failed fetch stores nothing. One read. */
    internal suspend fun <T> cachedOrFetch(entry: CacheEntry<T>, fetch: suspend () -> T): T {
        read(entry)?.takeIf { it.fresh }?.let { return it.value }
        return fetch().also { write(entry, it) }
    }

    /** What this device knows about refreshing [source] ([SourceStats]), live. */
    public fun sourceStats(source: String): Flow<SourceStats> = prefs.pref(sourceStatsPref(source))

    private suspend fun windowMillis(window: CacheWindow): Long = when (window) {
        CacheWindow.HEADERS -> prefs.prefValue(ReuseHeadersPref).minutes
        CacheWindow.PAGES -> prefs.prefValue(ReusePagesPref).minutes
    } * 60_000
}
