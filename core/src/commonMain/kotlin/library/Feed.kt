package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.CALL_TIMEOUT_MILLIS
import io.gitlab.marcosfariasdev.tyba.core.extension.CallOutcome
import io.gitlab.marcosfariasdev.tyba.core.extension.callSource
import io.gitlab.marcosfariasdev.tyba.core.extension.forEachOfSource
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

public data class FeedFilter(
    val groupId: Long? = null,
    val types: Set<ContentType> = emptySet(),
    val sources: Set<String> = emptySet(),
    /** Source categories (API 1.6.0) to keep, matched per item or per channel by the [CategoryMode]; an item whose category is not known yet is left out. */
    val categories: Set<String> = emptySet(),
    /** Upload frequencies to keep, by the channel's stored gap ([uploadFrequency]). */
    val frequencies: Set<UploadFrequency> = emptySet(),
)

public fun Group.includes(source: String, member: Boolean): Boolean =
    (allChannels || member) && (sources.isEmpty() || source in sources)

/** How many items the feed shows at first; the screen asks for this many more each time it scrolls near the end. */
public const val FEED_PAGE: Int = 200

/**
 * The newest [limit] feed items that pass [filter], newest first, updated on every write. A [FeedFilter.groupId]
 * that no longer exists acts as no group. Filtering and the limit run in SQL, so a write re-reads at most [limit] rows.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public fun Library.feed(filter: FeedFilter, limit: Int = FEED_PAGE): Flow<List<FeedItem>> {
    val group = filter.groupId?.let { id -> db.groups().observe().map { gs -> gs.firstOrNull { it.id == id } } } ?: flowOf(null)
    val mode = if (filter.categories.isEmpty()) flowOf(CategoryMode.OFF) else categoryMode()
    return combine(group, mode, distractions(), pref(HideWatchedPref)) { g, m, d, w -> FeedInputs(g, m, d, w) }.distinctUntilChanged()
        .flatMapLatest { (g, m, d, w) -> feedQuery(filter, g, m, d, w, limit) }
}

/** Feed › Hide watched: leaves out items whose history says finished. */
public val HideWatchedPref: Pref<Boolean> = boolPref("feed.hideWatched", false)

private data class FeedInputs(val group: Group?, val mode: CategoryMode, val distractions: Distractions, val hideWatched: Boolean)

// why: the DAO takes a flag per set, because an empty set means "any" and not "none"; this maps the filter to them once
private class FeedArgs(filter: FeedFilter, group: Group?, d: Distractions, hideWatched: Boolean) {
    val noGroup = group == null
    val allChannels = group?.allChannels ?: true
    val groupId = group?.id ?: 0
    val groupSources = group?.sources.orEmpty().toList()
    val groupTypes = group?.types.orEmpty().map { it.name }
    val types = filter.types.map { it.name }
    val sources = filter.sources.toList()
    val showShorts = !d.hideShorts
    val showLives = !d.hideLives
    val showWatched = !hideWatched
    val frequencies = filter.frequencies.map { it.name }
    val categories = filter.categories.toList()
}

// why: by channel an item takes its subscription's category, by video (or a stale filter with the mode off) its own
private fun Library.feedQuery(filter: FeedFilter, group: Group?, mode: CategoryMode, d: Distractions, hideWatched: Boolean, limit: Int): Flow<List<FeedItem>> = with(FeedArgs(filter, group, d, hideWatched)) {
    val dao = db.feed()
    when {
        categories.isEmpty() -> dao.observeFiltered(
            noGroup, allChannels, groupId, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes,
            types.isEmpty(), types, sources.isEmpty(), sources, showShorts, showLives, showWatched, frequencies.isEmpty(), frequencies, limit,
        )
        mode == CategoryMode.CHANNEL -> dao.observeFilteredByChannelCategory(
            noGroup, allChannels, groupId, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes,
            types.isEmpty(), types, sources.isEmpty(), sources, showShorts, showLives, showWatched, frequencies.isEmpty(), frequencies, categories, limit,
        )
        else -> dao.observeFilteredByItemCategory(
            noGroup, allChannels, groupId, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes,
            types.isEmpty(), types, sources.isEmpty(), sources, showShorts, showLives, showWatched, frequencies.isEmpty(), frequencies, categories, limit,
        )
    }
}

internal fun Item.toFeedItem(sub: Subscription, now: Long): FeedItem = FeedItem(
    sub.source, id, sub.creatorId, creator?.name ?: sub.name, type, title, url, thumbnail, durationSeconds, publishedAtMillis, now, membersOnly = membersOnly, short = short,
)

/** [skipped]: subscriptions smart updates left for a later round. */
public data class RefreshResult(val refreshed: Int, val failed: Map<SubKey, String>, val noExtension: Int, val skipped: Int = 0)

// why: a refresh rewrites fetchedAtMillis of items still in a channel's upload list, so only items that fell out of every refresh for 90 days go; history, playlists and downloads are other tables.
internal const val FEED_KEEP_MILLIS: Long = 90L * 24 * 60 * 60 * 1000

public data class RefreshProgress(val done: Int, val total: Int)

/** The refresh as the whole app sees it: whether a round runs, how far it got and, per source under heavy load, its channels done of due. */
public data class UpdatesState(val running: Boolean = false, val progress: RefreshProgress? = null, val heavy: Map<String, RefreshProgress> = emptyMap())

// why: a buffer of writes is due after [size] entries or [every] since the last flush, so a slow source still shows its results
internal class FlushRule(private val size: Int = WRITE_BATCH, private val every: Duration = 1.seconds) {
    private var last = TimeSource.Monotonic.markNow()
    fun due(pending: Int): Boolean = pending >= size || (pending > 0 && last.elapsedNow() >= every)
    fun flushed() { last = TimeSource.Monotonic.markNow() }
}

// why: every write wakes every observer of the table, so refresh and categorize write in batches, not once per subscription or item
internal const val WRITE_BATCH: Int = 50

private class RefreshWrites(private val lib: Library) {
    private val lock = Mutex()
    private val items = ArrayList<FeedItem>()
    private val results = ArrayList<Triple<SubKey, Long, String?>>()
    private val rule = FlushRule()

    suspend fun add(sub: Subscription, fetched: List<FeedItem>, error: String?) = lock.withLock {
        items += fetched
        results += Triple(sub.key, lib.clock(), error)
        if (rule.due(results.size)) write()
    }

    suspend fun flush() = lock.withLock { write() }

    private suspend fun write() {
        if (results.isEmpty()) return
        lib.db.useWriterConnection { tx ->
            tx.immediateTransaction {
                lib.db.feed().upsertAll(items)
                lib.collectSmart(items)
                for ((key, at, error) in results) lib.db.subscriptions().setRefreshed(key.source, key.creatorId, at, error)
                lib.storeUploadGaps(items.map { SubKey(it.source, it.creatorId) })
            }
        }
        items.clear()
        results.clear()
        rule.flushed()
    }
}

/**
 * One refresh round, one at a time: [RefreshMode.SMART] refreshes the subscriptions [planRound] finds due, most watched first;
 * [RefreshMode.ALL] every one. Progress counts the due ones. Smart updates off: every subscription, as before.
 * Per source the round decides heavy load and stores the source's stats; a source limit stops that source until its retry.
 */
public suspend fun Library.refresh(mode: RefreshMode = RefreshMode.SMART, onProgress: (RefreshProgress) -> Unit = {}): RefreshResult = refreshLock.withLock {
    try {
        updateState.value = UpdatesState(running = true)
        val all = db.subscriptions().list()
        val plan = planRound(all, channelSignals(), tierCadencesNow(), clock(), mode, prefValue(SmartUpdatesPref))
        val heavy = plan.due.map { it.source }.distinct().filter { isHeavyLoad(it) }.toSet()
        val round = Round(this, plan, all, heavy, onProgress)
        round.run().also { round.finish() }
    } finally {
        updateState.value = UpdatesState()
    }
}

/** Starts a [refresh] in [Library.scope] unless one is running; a failure is dropped (the next round retries). */
public fun Library.refreshLater(mode: RefreshMode = RefreshMode.SMART): Job? {
    if (refreshLock.isLocked) return null
    return scope.launch {
        try {
            refresh(mode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // why: a failed background round is dropped; the next round retries
        }
    }
}

// why: thrown out of forEachOfSource's callback to stop the rest of that source once its rate limit says wait
private class SourceLimited : Exception()

private class SourceTally {
    var total = 0
    var attempted = 0
    var failed = 0
    var retryAt: Long? = null
}

private class Round(
    private val lib: Library,
    private val plan: RoundPlan,
    private val all: List<Subscription>,
    private val heavy: Set<String>,
    private val onProgress: (RefreshProgress) -> Unit,
) {
    private val lock = Any()
    private val failed = HashMap<SubKey, String>()
    private var refreshed = 0
    private var noExtension = 0
    private var done = 0
    private val writes = RefreshWrites(lib)
    private val tallies = plan.due.groupBy { it.source }.mapValues { (_, subs) -> SourceTally().also { it.total = subs.size } }

    // why: the callback runs outside the lock, with the counts captured inside it
    private fun advance(sub: Subscription, n: Int, ok: Boolean?) {
        val (d, state) = synchronized(lock) {
            done += n
            val t = tallies.getValue(sub.source)
            if (ok != null) {
                t.attempted += n
                if (!ok) t.failed += n
            }
            done to heavyProgress()
        }
        val p = RefreshProgress(d, plan.due.size)
        lib.updateState.value = UpdatesState(true, p, state)
        onProgress(p)
    }

    private fun heavyProgress(): Map<String, RefreshProgress> =
        heavy.associateWith { s -> tallies[s]?.let { RefreshProgress(it.attempted, it.total) } ?: RefreshProgress(0, 0) }

    private suspend fun ok(sub: Subscription, items: List<FeedItem>) {
        writes.add(sub, items, null)
        synchronized(lock) { refreshed++ }
        advance(sub, 1, true)
    }

    private suspend fun fail(sub: Subscription, error: String) {
        writes.add(sub, emptyList(), error)
        synchronized(lock) { failed[sub.key] = error }
        advance(sub, 1, false)
    }

    suspend fun run(): RefreshResult {
        onProgress(RefreshProgress(0, plan.due.size))
        lib.updateState.value = UpdatesState(true, RefreshProgress(0, plan.due.size), heavyProgress())
        val gate = Semaphore(4)
        coroutineScope {
            val (rss, ext) = plan.due.partition { it.source == RSS_SOURCE }
            val jobs = rss.map { sub ->
                async {
                    gate.withPermit {
                        try {
                            ok(sub, lib.fetchFeed(sub.creatorId).items)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            fail(sub, e.errorText())
                        }
                    }
                }
            } + ext.groupBy { it.source }.map { (source, group) -> async { refreshSource(source, group) } }
            try { jobs.awaitAll() } finally { withContext(NonCancellable) { writes.flush() } }
        }
        return RefreshResult(refreshed, failed, noExtension, plan.skipped)
    }

    private suspend fun refreshSource(source: String, group: List<Subscription>) {
        var fetched = emptyList<FeedItem>()
        var left = group.size
        try {
            lib.forEachOfSource(source, group, onOutcome = { sub, outcome ->
                left--
                when (outcome) {
                    CallOutcome.Ok -> ok(sub, fetched)
                    is CallOutcome.Failed -> {
                        val wait = lib.pacers.blockedFor(source)
                        if (wait > CALL_TIMEOUT_MILLIS) {
                            val retryAt = lib.clock() + wait
                            synchronized(lock) { tallies.getValue(source).retryAt = retryAt }
                            writes.add(sub, emptyList(), sourceLimitError(retryAt))
                            advance(sub, 1 + left, null)
                            throw SourceLimited()
                        }
                        fail(sub, outcome.error)
                    }
                    CallOutcome.NotInstalled -> {
                        synchronized(lock) { noExtension++ }
                        advance(sub, 1, null)
                    }
                }
                fetched = emptyList()
            }) { rt, sub -> fetched = rt.uploads(sub.creatorId).items.map { it.toFeedItem(sub, lib.clock()) } }
        } catch (e: SourceLimited) {
            // why: the rest of the source keeps its state and is due again in the retry round
        }
    }

    /** Stores each source's stats and heavy load, schedules source-limit retries, then starts the deferred work. */
    suspend fun finish() {
        val now = lib.clock()
        val skippedByCadence = plan.skippedByCadence.groupingBy { it.source }.eachCount()
        val subsOf = all.groupingBy { it.source }.eachCount()
        for (source in all.map { it.source }.distinct()) {
            val t = tallies[source]
            val count = lib.pacers.drain(source)
            val before = lib.prefValue(sourceStatsPref(source))
            val checkedAll = t != null && t.retryAt == null && t.total == subsOf.getValue(source)
            lib.set(
                sourceStatsPref(source),
                before.withCalls(count, now).copy(
                    heavy = source != RSS_SOURCE && if (t == null) before.heavy || subsOf.getValue(source) > HEAVY_SUBSCRIPTIONS
                        else heavyLoad(subsOf.getValue(source), count.refusals, t.attempted, t.failed),
                    lastRoundMillis = if (t != null) now else before.lastRoundMillis,
                    lastFullRefreshMillis = if (checkedAll) now else before.lastFullRefreshMillis,
                    failures = t?.failed ?: before.failures,
                    skippedByCadence = skippedByCadence[source] ?: 0,
                    retryAtMillis = t?.retryAt,
                ),
            )
            t?.retryAt?.let { lib.retryAt(source, it) }
        }
        lib.db.feed().deleteFetchedBefore(now - FEED_KEEP_MILLIS)
        lib.storeAllUploadGaps()
        lib.categorizeLater()
        if (heavy.isNotEmpty()) lib.fetchMissingAvatarsLater()
    }
}

// why: one retry per source: a later limit on the same source replaces the earlier one
private fun Library.retryAt(source: String, at: Long) {
    retries.put(source, scope.launch {
        delay((at - clock()).coerceAtLeast(0))
        try {
            refresh(RefreshMode.SMART)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // why: a failed retry waits for the next round
        }
    })?.cancel()
}

/** Refreshes one subscription like [refresh] does; returns the error message or null on success (which clears lastError). */
public suspend fun Library.refreshSubscription(source: String, creatorId: String): String? {
    val sub = db.subscriptions().get(source, creatorId) ?: return "not subscribed"
    val error = try {
        val items = if (source == RSS_SOURCE) fetchFeed(creatorId).items else {
            callSource(source) { rt -> rt.uploads(creatorId).items.map { it.toFeedItem(sub, clock()) } }
        }
        writeFeed(items)
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e.errorText()
    }
    db.subscriptions().setRefreshed(source, creatorId, clock(), error)
    if (error == null) categorizeLater()
    return error
}
