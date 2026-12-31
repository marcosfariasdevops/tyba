package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentSet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SharedRead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.heavyNow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.last24h
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HeldType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isBuiltInSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isNoAnswer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lacksSetUp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.ChannelUpdate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.SourceOverview
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlin.concurrent.Volatile

internal class RoomFeedRepository(
    private val db: TybaDatabase,
    // why: one instance, so rounds run one at a time and every screen sees the same state
    private val refreshing: Refresh,
    private val feedReads: FeedReads,
    private val gatekeeper: ContentGatekeeper,
    private val channelRepository: ChannelRepository,
    private val extensionRepository: ExtensionRepository,
    private val prefs: PrefStore,
    private val pacers: Pacers,
    private val networkPolicy: NetworkPolicy,
    private val sourceCalls: SourceCalls,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val backgroundScope: CoroutineScope,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : FeedRepository {

    @Volatile private var avatarJob: Job? = null
    private val avatarLock = newLock()
    private val onScreenAvatars = Mutex()
    private val avatarsAsked: MutableSet<SubKey> = concurrentSet()

    // why: the counts go through every feed row and the Feed reads three things off them at once
    private val typeCounts = SharedRead(backgroundScope, db.settledTypeCounts())

    override val updates: StateFlow<UpdatesState> get() = refreshing.state

    override fun items(filter: FeedFilter, limit: Int, text: String): Flow<List<FeedItem>> = feedReads.page(filter, limit, text, gatekeeper.contentGate())

    override fun pager(scope: CoroutineScope, limit: Int): FeedPager = FeedPager(scope, { f, t, n -> items(f, n, t) }, prefs.pref(autoloadPref(AutoloadList.FEED)), limit)

    override suspend fun item(source: String, itemId: String): FeedItem? = db.feed().get(source, itemId)

    override suspend fun refresh(mode: RefreshMode, trigger: RefreshTrigger, onProgress: (RefreshProgress) -> Unit): RefreshResult = refreshing.round(mode, trigger, onProgress)

    override fun refreshLater(mode: RefreshMode, trigger: RefreshTrigger): Job? = refreshing.later(mode, trigger)

    override fun stopRefresh(): Unit = refreshing.stop()

    override suspend fun refreshSubscription(source: String, creatorId: String): String? = refreshing.one(source, creatorId)

    override val failureCauses: Flow<Map<SubKey, Throwable>> =
        combine(refreshing.failureCauses, db.subscriptions().observe(), sourceCalls.lacks) { causes, subs, lacks ->
            buildMap {
                for (sub in subs) {
                    val lacking = if (isBuiltInSource(sub.source)) lacks(sub.source, sub.creatorId) else null
                    (lacking ?: causes[sub.key].takeIf { sub.lastError != null })?.let { put(sub.key, it) }
                }
            }
        }.distinctUntilChanged()

    override fun hasFrequentChannels(): Flow<Boolean> = combine(db.subscriptions().observe(), db.history().observeChannelWatches()) { subs, watches ->
        val now = clock()
        // why: the same rule as [watchTiers], read off each channel's newest watch instead of every history row
        val frequent = watches.filter { now - it.lastWatchedAtMillis <= FREQUENT_WINDOW_MILLIS }.map { SubKey(it.source, it.creatorId) }.toSet()
        subs.any { it.key in frequent }
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun updateOverview(): Flow<List<SourceOverview>> = combine(db.subscriptions().observe(), updates.map { it.running }.distinctUntilChanged()) { subs, _ -> subs }.mapLatest { overviewOf(it) }

    /** The lines of [updateOverview] for [subs]. */
    private suspend fun overviewOf(subs: List<Subscription>): List<SourceOverview> {
        val now = clock()
        val watched = watchTiers(db.history().list(), now)
        return subs.groupBy { it.source }.map { (source, ofSource) ->
            val stats = prefs.prefValue(sourceStatsPref(source))
            val rss = source == RSS_SOURCE
            SourceOverview(
                source,
                ofSource.size,
                ofSource.groupingBy { (watched[it.key] ?: UNWATCHED).tier }.eachCount(),
                stats.last24h(now),
                if (rss) RateLimit.Off else prefs.prefValue(rateLimitPref(source)),
                if (rss) 0 else pacers.autoGap(source),
                heavyNow(source, { stats }, { ofSource.size }),
                stats,
            )
        }.sortedByDescending { it.subscriptions }
    }

    override suspend fun channelUpdates(source: String): List<ChannelUpdate> {
        val signals = refreshing.channelSignals()
        val subs = db.subscriptions().list().filter { it.source == source }
        val order = planRound(subs, signals, clock(), RefreshMode.ALL, smart = true).due
        return order.map { sub ->
            val s = signals[sub.key] ?: ChannelSignals()
            ChannelUpdate(sub, s.watch, s.cadence, nextCheckAt(sub.lastRefreshMillis, s.cadence, s.slot), s.slot)
        }
    }

    override fun followedFamilies(): Flow<Set<FeedKind>> = typeCounts.flow.map(::heldFamilies).distinctUntilChanged()

    override fun subscriptionFamilies(): Flow<Map<FeedKind, Int>> = typeCounts.flow.map(::familyCounts).distinctUntilChanged()

    override fun familiesByFollow(): Flow<Map<SubKey, Set<FeedKind>>> = typeCounts.flow.map(::familiesBySubscription).distinctUntilChanged()

    override fun subscriptionItemTypes(): Flow<Map<SubKey, Set<HeldType>>> = typeCounts.flow.map(::heldTypes).distinctUntilChanged()

    override fun subscriptionFrequencies(): Flow<Map<SubKey, UploadFrequency>> = db.subscriptions().observe()
        .map { subs -> subs.associate { it.key to it.frequency() } }
        .distinctUntilChanged()

    override fun consumedFamilies(): Flow<Map<FeedKind, Int>> = consumedFamilies(clock)

    // why: the DAO query takes the window start, so every history or subscription write re-reads it with the current clock instead of keeping the
    // one first read
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun consumedFamilies(now: () -> Long): Flow<Map<FeedKind, Int>> = combine(db.history().observeCount(), db.subscriptions().observe()) { _, _ -> Unit }
        .flatMapLatest { db.history().observeTypeCountsSince(now() - AUTOMATIC_WINDOW_MILLIS) }
        .map(::historyFamilyCounts)
        .distinctUntilChanged()

    override suspend fun fetchMissingAvatars(): Int = coroutineScope {
        val gate = Semaphore(AVATAR_CONCURRENCY)
        db.subscriptions().missingDetails().groupBy { it.source }.filterKeys { channelRepository.supportsCreator(it) }
            .map { (source, found) -> async { avatarsOf(source, found, gate) } }.awaitAll().sum()
    }

    override fun fetchMissingAvatarsLater(): Job = avatarLock.withLock {
        avatarJob?.takeIf { it.isActive } ?: backgroundScope.launch {
            runCatchingContained {
                fetchMissingAvatars()
            }.onFailure { e ->
                // why: a background pass must not fail its caller; the error log keeps the cause for the user to export
                CrashReports.error("avatars", e)
                // a failed sweep must not crash the scope; the next run retries
            }
        }.also { avatarJob = it }
    }

    override fun fetchAvatarsOnScreen(onScreen: List<Subscription>): Job? {
        val wanted = onScreen.filter { it.avatar == null && it.source != RSS_SOURCE && avatarsAsked.add(it.key) }
        if (wanted.isEmpty()) return null
        return backgroundScope.launch {
            onScreenAvatars.withLock {
                for ((source, subs) in wanted.groupBy { it.source }) {
                    if (!networkPolicy.isHeavyLoad(source) || !channelRepository.supportsCreator(source)) {
                        subs.forEach { avatarsAsked.remove(it.key) }
                        continue
                    }
                    // why: user-triggered (channels on screen); a source that cannot open now is asked again when they come back on screen
                    runCatchingExceptions {
                        sourceCalls.callSourceOrNull(source) { rt -> for (sub in subs) fetchAvatar(rt, sub) }
                    }.onFailure { subs.forEach { sub -> avatarsAsked.remove(sub.key) } }
                }
            }
        }
    }

    /** One source's share of [FeedRepository.fetchMissingAvatars]: its workers take [found] (or, under heavy load, the channels refreshed without error) from one queue. */
    private suspend fun avatarsOf(source: String, found: List<Subscription>, gate: Semaphore): Int = coroutineScope {
        val heavy = networkPolicy.isHeavyLoad(source)
        if (heavy) updates.first { !it.running }
        val subs = if (heavy) db.subscriptions().missingDetails().filter { it.source == source && it.lastRefreshMillis != null && !it.failed } else found
        // why: shuffled, so channels whose details alone hang do not stand in front of the others on every run; those with an error go last
        val queue = Channel<Subscription>(Channel.UNLIMITED).also { q ->
            subs.shuffled().sortedBy { it.failed }.forEach { q.trySend(it) }
            q.close()
        }
        // why: a call with no answer takes a whole timeout and holds one of the [gate]'s places, which the other sources wait for
        val hearing = SourceHearing(null, emptySet())
        val workers = if (heavy) 1 else minOf(AVATAR_CONCURRENCY, subs.size)
        List(workers) {
            async {
                // runtimes are per worker: QuickJS is not shared between coroutines
                // why: scheduled (the avatar sweep, whose own runCatchingContained logs an Error); a source that cannot open adds none
                runCatchingExceptions {
                    sourceCalls.callSourceOrNull(source) { rt ->
                        var saved = 0
                        for (sub in queue) {
                            if (gate.withPermit { !hearing.enough && fetchAvatar(rt, sub, hearing) }) saved++
                            if (hearing.enough) break
                            if (heavy) delay(HEAVY_AVATAR_PAUSE_MILLIS)
                        }
                        saved
                    } ?: 0
                }.getOrDefault(0)
            }
        }.awaitAll().sum()
    }

    /** Fetches and stores [sub]'s details and, when it has none, its avatar; true when an avatar was saved. [hearing] takes down whether it was answered. */
    private suspend fun fetchAvatar(rt: ExtensionRuntime, sub: Subscription, hearing: SourceHearing? = null): Boolean = runCatchingExceptions {
        val c = rt.creator(sub.creatorId)
        hearing?.answered(sub)
        storeDetails(db, clock, sub.source, sub.creatorId, c)
        val avatar = c.avatar
        if (sub.avatar == null && !avatar.isNullOrBlank()) {
            db.subscriptions().setAvatar(sub.source, sub.creatorId, avatar)
            true
        } else {
            false
        }
    }.getOrElse { e ->
        if (e.isNoAnswer()) hearing?.missed(sub, 0) else hearing?.refused()
        // why: a channel that has its avatar only lacked a description; its refresh says whether it is healthy
        if (sub.avatar == null && !lacksSetUp(e)) db.subscriptions().setError(sub.source, sub.creatorId, e.storedError(clock()))
        false
    }
}
