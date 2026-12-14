package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentSet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock

/**
 * The feed (docs/library.md): the subscriptions' uploads, the refresh rounds that fetch them, and the channel avatars and details
 * fetched beside them.
 */
public interface FeedRepository {
    /** Whether a refresh round runs and its progress, for every screen. */
    public val updates: StateFlow<UpdatesState>

    /**
     * The newest [limit] feed items that pass [filter], newest first, updated on every write. A [FeedFilter.groupId]
     * that no longer exists acts as no group. Filtering and the limit run in SQL, so a write re-reads at most [limit] rows;
     * with hidden words set it reads more as needed to fill the page.
     */
    public fun items(filter: FeedFilter, limit: Int = FEED_PAGE, text: String = ""): Flow<List<FeedItem>>

    /** The Feed screen's list over [items], growing a page at a time. */
    public fun pager(scope: CoroutineScope, limit: Int = FEED_PAGE): FeedPager

    /** A feed item by its key, for a notification that opens it. */
    public suspend fun item(source: String, itemId: String): FeedItem?

    /**
     * One refresh round, one at a time: [RefreshMode.SMART] refreshes the subscriptions [planRound] finds due, most watched first;
     * [RefreshMode.ALL] every one. Progress counts the due ones. Smart updates off: every subscription, as before.
     * Per source the round decides heavy load and stores the source's stats; a source limit stops that source until its retry.
     */
    public suspend fun refresh(mode: RefreshMode = RefreshMode.SMART, trigger: RefreshTrigger = RefreshTrigger.USER, onProgress: (RefreshProgress) -> Unit = {}): RefreshResult

    /** Starts a [refresh] in [Library.scope] unless one is running; a failure is dropped (the next round retries). */
    public fun refreshLater(mode: RefreshMode = RefreshMode.SMART, trigger: RefreshTrigger = RefreshTrigger.USER): Job?

    /** Stops the running [refresh] round: what it already fetched stays written, the channels it had not checked keep their schedule. No round: nothing happens. */
    public fun stopRefresh()

    /** Refreshes one subscription like [refresh] does; returns the error message or null on success (which clears lastError). */
    public suspend fun refreshSubscription(source: String, creatorId: String): String?

    /** Whether any subscription is in the Frequent watch tier now. */
    public fun hasFrequentChannels(): Flow<Boolean>

    /** Every subscribed source's overview, most subscriptions first, again after every round and subscription change. */
    public fun updateOverview(): Flow<List<SourceOverview>>

    /** [source]'s channels with their tier, cadence and next check, in the order a round walks them. */
    public suspend fun channelUpdates(source: String): List<ChannelUpdate>

    /**
     * Fetches creator() for every subscription without an avatar or a stored description whose source supports it, at most [AVATAR_CONCURRENCY]
     * at a time; saves each avatar, description and tags as they arrive (descriptions and tags feed group rules, docs/library.md).
     * A source under heavy load waits for the refresh round, takes only channels refreshed without error, one call at a time with a pause.
     * A failing call sets the lastError of a subscription that had no avatar. Returns how many avatars were saved.
     */
    public suspend fun fetchMissingAvatars(): Int

    /** Starts [fetchMissingAvatars] in [Library.scope] unless a run is already going; returns that run. */
    public fun fetchMissingAvatarsLater(): Job

    /**
     * Fetches the avatars of [onScreen] channels that have none and whose source is under heavy load (after an import the sweep
     * leaves them for later), one call at a time, each channel asked at most once per app run.
     */
    public fun fetchAvatarsOnScreen(onScreen: List<Subscription>): Job?
}

// why: takes Library for what is not a feed row: the content gate, the groups, distractions and prefs the filter reads, the extensions a refresh and the avatar sweep call
internal class RoomFeedRepository(private val library: Library) : FeedRepository {
    private val db get() = library.db

    // why: one instance, so rounds run one at a time and every screen sees the same state
    private val refreshing: Refresh by lazy { Refresh(library) }

    @Volatile private var avatarJob: Job? = null
    private val onScreenAvatars = Mutex()
    private val avatarsAsked: MutableSet<SubKey> = concurrentSet()

    override val updates: StateFlow<UpdatesState> get() = refreshing.state

    override fun items(filter: FeedFilter, limit: Int, text: String): Flow<List<FeedItem>> = library.gated(library.feedBeforeGate(filter, limit, text))

    override fun pager(scope: CoroutineScope, limit: Int): FeedPager = FeedPager(scope, { f, t, n -> items(f, n, t) }, library.channels.autoload(AutoloadList.FEED), limit)

    override suspend fun item(source: String, itemId: String): FeedItem? = db.feed().get(source, itemId)

    override suspend fun refresh(mode: RefreshMode, trigger: RefreshTrigger, onProgress: (RefreshProgress) -> Unit): RefreshResult = refreshing.round(mode, trigger, onProgress)

    override fun refreshLater(mode: RefreshMode, trigger: RefreshTrigger): Job? = refreshing.later(mode, trigger)

    override fun stopRefresh(): Unit = refreshing.stop()

    override suspend fun refreshSubscription(source: String, creatorId: String): String? = refreshing.one(source, creatorId)

    override fun hasFrequentChannels(): Flow<Boolean> = combine(db.subscriptions().observe(), db.history().observeChannelWatches()) { subs, watches ->
        val now = library.clock()
        // why: the same rule as [watchTiers], read off each channel's newest watch instead of every history row
        val frequent = watches.filter { now - it.lastWatchedAtMillis <= FREQUENT_WINDOW_MILLIS }.map { SubKey(it.source, it.creatorId) }.toSet()
        subs.any { it.key in frequent }
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun updateOverview(): Flow<List<SourceOverview>> = combine(db.subscriptions().observe(), updates) { subs, state -> subs to state.running }.mapLatest { (subs, _) -> overviewOf(subs) }

    /** The lines of [updateOverview] for [subs]. */
    private suspend fun overviewOf(subs: List<Subscription>): List<SourceOverview> {
        val signals = library.channelSignals()
        val now = library.clock()
        return subs.groupBy { it.source }.map { (source, ofSource) ->
            val stats = library.prefValue(sourceStatsPref(source))
            val rss = source == RSS_SOURCE
            SourceOverview(
                source,
                ofSource.size,
                ofSource.groupingBy { (signals[it.key]?.watch ?: UNWATCHED).tier }.eachCount(),
                stats.last24h(now),
                if (rss) RateLimit.Off else library.rateLimitOf(source),
                if (rss) 0 else library.pacers.autoGap(source),
                heavyNow(source, { stats }, { ofSource.size }),
                stats,
            )
        }.sortedByDescending { it.subscriptions }
    }

    override suspend fun channelUpdates(source: String): List<ChannelUpdate> {
        val signals = library.channelSignals()
        val subs = db.subscriptions().list().filter { it.source == source }
        val order = planRound(subs, signals, library.clock(), RefreshMode.ALL, smart = true).due
        return order.map { sub ->
            val s = signals[sub.key] ?: ChannelSignals()
            ChannelUpdate(sub, s.watch, s.cadence, nextCheckAt(sub.lastRefreshMillis, s.cadence, s.slot), s.slot)
        }
    }

    override suspend fun fetchMissingAvatars(): Int = coroutineScope {
        val gate = Semaphore(AVATAR_CONCURRENCY)
        db.subscriptions().missingDetails().groupBy { it.source }.filterKeys { library.channels.supportsCreator(it) }
            .map { (source, found) -> async { library.avatarsOf(source, found, gate) } }.awaitAll().sum()
    }

    override fun fetchMissingAvatarsLater(): Job = synchronized(this) {
        avatarJob?.takeIf { it.isActive } ?: library.scope.launch {
            try {
                fetchMissingAvatars()
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: a background pass must not fail its caller; the error log keeps the cause for the user to export
                CrashReports.error("avatars", e)
                // a failed sweep must not crash the scope; the next run retries
            }
        }.also { avatarJob = it }
    }

    override fun fetchAvatarsOnScreen(onScreen: List<Subscription>): Job? {
        val wanted = onScreen.filter { it.avatar == null && it.source != RSS_SOURCE && avatarsAsked.add(it.key) }
        if (wanted.isEmpty()) return null
        return library.scope.launch {
            onScreenAvatars.withLock {
                for ((source, subs) in wanted.groupBy { it.source }) {
                    if (!library.isHeavyLoad(source) || !library.channels.supportsCreator(source)) {
                        subs.forEach { avatarsAsked.remove(it.key) }
                        continue
                    }
                    try {
                        library.callSourceOrNull(source) { rt -> for (sub in subs) library.fetchAvatar(rt, sub) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (ignored: Exception) {
                        // why: a source that cannot open now is asked again when the channels come back on screen
                        subs.forEach { avatarsAsked.remove(it.key) }
                    }
                }
            }
        }
    }
}
