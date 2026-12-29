package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AddressLogPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.WriteBatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.heavyLoad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.heavyNow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFatal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.withAddresses
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.withCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RefreshLease
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ReleaseDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractionsNow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CALL_TIMEOUT_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isBuiltInSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isNoAnswer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lacksSetUp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.onPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Listed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.listed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NEW_UPLOAD_MAX_AGE_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyForPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.notifies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.uploadWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.workFollows
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

/** [skipped]: subscriptions smart updates left for a later round. [leftToPeer]: another device holds the feed lease or the group refreshed recently, so this round did not run. */
public data class RefreshResult(val refreshed: Int, val failed: Map<SubKey, String>, val noExtension: Int, val skipped: Int = 0, val leftToPeer: Boolean = false)

// why: a refresh keeps fetchedAtMillis of items still in a channel's upload list under ROWS_AGE_MILLIS old, so only items that fell out of every refresh for 90 days go; history, playlists and downloads are other tables.
internal const val FEED_KEEP_MILLIS: Long = 90 * DAY_MILLIS + ROWS_AGE_MILLIS

public data class RefreshProgress(val done: Int, val total: Int)

/** The refresh as the whole app sees it: whether a round runs, how far it got and, per source under heavy load, its channels done of due. */
public data class UpdatesState(val running: Boolean = false, val progress: RefreshProgress? = null, val heavy: Map<String, RefreshProgress> = emptyMap())

/** The refresh rounds' [UpdatesState], one per graph: the round writes it, and auto-grouping waits out a round on a source under heavy load. */
internal class RefreshState {
    val updates: MutableStateFlow<UpdatesState> = MutableStateFlow(UpdatesState())
}

/** What a refresh read of a follow: its feed [items], the [releases] its source dated beside them, and what the answer says of the dates it lacks ([listed]) ([FeedWrites.store]). */
internal class Fetched(val items: List<FeedItem> = emptyList(), val releases: List<ReleaseDate> = emptyList(), val listed: Listed? = null)

internal class RefreshWrites(private val refresh: Refresh, private val roundAt: Long = refresh.clock()) {
    private class RefreshRow(val sub: SubKey, val atMillis: Long, val error: String?, val fetched: Fetched, val alongside: (suspend () -> Unit)?)

    private val batch = WriteBatch<RefreshRow>(refresh.db, subscriptionOf = { it.sub }) { rows -> write(rows) }
    private var notifying: Set<SubKey>? = null

    /** [alongside] runs in the transaction that writes [fetched]. */
    suspend fun add(sub: Subscription, fetched: Fetched, error: String?, alongside: (suspend () -> Unit)? = null) = batch.add(RefreshRow(sub.key, refresh.clock(), error, fetched, alongside))

    /** As the other [add], for [items] alone: nothing is said of what is not among them. */
    suspend fun add(sub: Subscription, items: List<FeedItem>, error: String?): Unit = add(sub, Fetched(items), error)

    /** Writes what is left and settles the round. */
    suspend fun flush() {
        batch.flush()
        refresh.inbox.settle()
    }

    private suspend fun write(rows: List<RefreshRow>) {
        val channels = notifying ?: notifyingChannels().also { notifying = it }
        val kept = rows.flatMap { it.fetched.items }
        // why: one refresh at a time looks for what is new and stores it, or two that end at once would each announce their copy of one upload
        val fresh = refresh.writing.withLock {
            val fresh = if (channels.isEmpty()) emptyList() else refresh.copies.onlyFirstCopies(newUploadsAmong(kept, channels))
            refresh.feedWrites.store(
                kept,
                at = roundAt,
                checked = rows.filter { it.error == null }.associate { it.sub to it.fetched.listed },
                releases = rows.flatMap { it.fetched.releases },
            ) {
                for (r in rows) {
                    refresh.db.subscriptions().setRefreshed(r.sub.source, r.sub.creatorId, r.atMillis, r.error)
                    r.alongside?.invoke()
                }
            }
            fresh
        }
        announce(fresh)
    }

    /**
     * Of a refresh batch, the items worth a notification: from a channel refreshed before (so a new subscription or an import stays quiet)
     * whose notifications are on, not in the feed yet, published in the last [NEW_UPLOAD_MAX_AGE_MILLIS], and not hidden by Distractions (switches and hidden words).
     */
    private suspend fun newUploadsAmong(items: List<FeedItem>, seasoned: Set<SubKey>): List<FeedItem> {
        val now = refresh.clock()
        val d = refresh.prefs.distractionsNow()
        val candidates = items.filter { i ->
            SubKey(i.source, i.creatorId) in seasoned && i.publishedAtMillis?.let { now - it <= NEW_UPLOAD_MAX_AGE_MILLIS } == true && !d.hides(Surface.NOTIFICATION, i.candidate())
        }
        if (candidates.isEmpty()) return emptyList()
        return candidates.groupBy { it.source }.flatMap { (source, list) ->
            val known = list.map { it.itemId }.chunked(500).flatMap { refresh.db.feed().known(source, it) }.toSet()
            list.filter { it.itemId !in known }
        }.distinctBy { it.source to it.itemId }.sortedByDescending { it.publishedAtMillis }
    }

    /** The channels whose new uploads post a notification by [notifies]: refreshed at least once; none while [NewUploadsPref] is off or nothing posts them. */
    private suspend fun notifyingChannels(): Set<SubKey> {
        if (refresh.device.onNewUploads == null || !refresh.prefs.prefValue(NewUploadsPref)) return emptySet()
        val global = refresh.prefs.prefValue(NotifyForPref)
        val tiers = if (global == NotifyFor.OFTEN) watchTiers(refresh.db.history().list(), refresh.clock()) else emptyMap()
        val subscriptions = refresh.db.subscriptions().list()
        // why: a work is followed once, so its first followed source says when it notifies, and what was watched on any of them counts
        val leading = workFollows(subscriptions, refresh.db.workSources().links())
        val best = subscriptions.groupBy { (leading[it.key] ?: it).key }.mapValues { (_, sources) -> sources.mapNotNull { tiers[it.key]?.tier }.minByOrNull { it.ordinal } }
        return subscriptions.filter { it.lastRefreshMillis != null && (leading[it.key] ?: it).let { lead -> notifies(global, lead.notify, best[lead.key]) } }.map { it.key }.toSet()
    }

    /** Hands [items] to the platform; a failure to post never fails the refresh. */
    private suspend fun announce(all: List<FeedItem>) {
        if (all.isEmpty()) return
        val gate = refresh.gatekeeper.contentGateNow()
        val items = all.filter(gate::mayName)
        if (items.isEmpty()) return
        val works = uploadWorks(items, refresh.db.workSources().links().associate { WorkKey(it.source, it.seriesId) to WorkKey(it.homeSource, it.homeSeriesId) })
        runCatchingContained {
            refresh.device.onNewUploads?.invoke(works)
        }.onFailure { e ->
            CrashReports.error("new-uploads", e)
            // why: a notification that cannot be posted is lost, the items are still in the feed
        }
    }
}

private const val REFRESH_SYNC_WAIT_MILLIS = 5_000L

/** Rounds one at a time, the state every screen sees, and one source-limit retry per source; Koin builds one per graph, for the feed repository. */
internal class Refresh(
    val db: TybaDatabase,
    val prefs: PrefStore,
    val device: DeviceState,
    val pacers: Pacers,
    val sourceCalls: SourceCalls,
    val gatekeeper: ContentGatekeeper,
    val networkPolicy: NetworkPolicy,
    val deviceSync: SyncService,
    val copies: Copies,
    val feedWrites: FeedWrites,
    val rssFeeds: RssFeeds,
    val inbox: InboxRepository,
    val groups: GroupRepository,
    val seriesFeed: SeriesFeed,
    private val firstFetches: FirstFetches,
    refreshState: RefreshState,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    val scope: CoroutineScope,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    val clock: () -> Long,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher], for reading the RSS feeds. */
    val defaultDispatcher: CoroutineDispatcher,
    // why: lazy, since the feed repository and the media links (over the subscriptions, over the feed) are built over this refresh
    feed: Lazy<FeedRepository>,
    mediaLinks: Lazy<MediaLinkRepository>,
) {
    val feed: FeedRepository by feed
    val mediaLinkRepository: MediaLinkRepository by mediaLinks
    private val lock = Mutex()

    /** Held while a refresh, a round's or one subscription's, looks for new uploads and stores them. */
    val writing = Mutex()
    private val uploads = Uploads(this)
    private val retries = concurrentMap<String, Job>()
    private val failureMap = MutableStateFlow<Map<SubKey, Throwable>>(emptyMap())
    val state: MutableStateFlow<UpdatesState> = refreshState.updates

    /** Typed causes of the last failed refresh per subscription that recovery can act on; never persisted, cleared on success or replacement. */
    val failureCauses: StateFlow<Map<SubKey, Throwable>> = failureMap.asStateFlow()

    internal fun rememberFailure(key: SubKey, error: String?, cause: Throwable?) {
        if (error == null || cause == null || diagnoseSourceError(cause) == SourceErrorKind.OTHER) {
            failureMap.update { it - key }
        } else {
            failureMap.update { it + (key to cause) }
        }
    }

    internal fun retainFailures(keys: Set<SubKey>) {
        failureMap.update { before -> if (before.keys.all { it in keys }) before else before.filterKeys { it in keys } }
    }

    /** Refreshes the channels that this device lacked a set-up for and now does not, without waiting for a round, until their source asks for a pause. */
    private suspend fun refreshSetUp() {
        val waiting = LinkedHashSet<SubKey>()
        var before: ((String, String?) -> Throwable?)? = null
        sourceCalls.lacks.collectLatest { lacks ->
            runCatchingContained {
                val subs = db.subscriptions().list().filter { isBuiltInSource(it.source) }.map { it.key }
                before?.let { lacked -> subs.filterTo(waiting) { lacked(it.source, it.creatorId) != null } }
                before = lacks
                waiting.retainAll(subs.toSet())
                for (key in waiting.filter { lacks(it.source, it.creatorId) == null }) {
                    one(key.source, key.creatorId)
                    waiting -= key
                    if (db.subscriptions().get(key.source, key.creatorId)?.sourceLimitRetryAt() != null) break
                }
            }.onFailure { e ->
                CrashReports.error("refresh", e)
                // why: the next round refreshes them too
            }
        }
    }

    init {
        scope.launch { refreshSetUp() }
        scope.launch {
            db.subscriptions().observe().collect { subs -> retainFailures(subs.filter { it.lastError != null }.mapTo(HashSet()) { it.key }) }
        }
    }

    // why: the round runs under its own job so a stop cancels the round and not the caller (a screen's scope, a retry job)
    @Volatile private var running: Job? = null

    @Volatile private var stopRequested = false

    fun stop() {
        val job = running ?: return
        stopRequested = true
        job.cancel()
    }

    suspend fun round(mode: RefreshMode, trigger: RefreshTrigger, onProgress: (RefreshProgress) -> Unit): RefreshResult = lock.withLock {
        val own = Job(currentCoroutineContext()[Job])
        stopRequested = false
        running = own
        var round: Round? = null
        var claim: RefreshLease? = null
        var completed = false
        try {
            state.value = UpdatesState(running = true)
            var stopped = false
            val result = try {
                withContext(own) {
                    // why: a feed another device refreshed a moment ago arrives first, so the smart refresh skips those channels
                    if (prefs.prefValue(SyncOnPref) && deviceSync.isRunning) {
                        runCatchingContained {
                            deviceSync.catchUp(REFRESH_SYNC_WAIT_MILLIS)
                        }.onFailure { e ->
                            // why: the catch-up only helps the smart refresh skip channels, so a failure must not stop the round; an Error is logged, and only a VM failure leaves
                            if (e !is Exception) CrashReports.error("refresh-sync", e)
                            if (e.isFatal()) throw e
                        }
                    }
                    if (prefs.prefValue(SyncOnPref) && prefs.prefValue(SyncType.FEED.onPref)) {
                        val id = deviceSync.deviceId()
                        val now = clock()
                        val onBattery = device.onBattery.value
                        val intervalMillis = prefs.prefValue(BackgroundCheckPref).minutes * 60_000
                        // why: read, check and put in one write transaction, so two rounds on this device cannot both see a free lease and claim it
                        claim = db.useWriterConnection { tx ->
                            tx.immediateTransaction {
                                val held = db.refreshLease().get()
                                if (leaseAllows(held, id, now, trigger, onBattery, intervalMillis)) {
                                    RefreshLease(0, id, now, now + LEASE_MILLIS, held?.finishedAtMillis).also { db.refreshLease().put(it) }
                                } else {
                                    null
                                }
                            }
                        } ?: return@withContext RefreshResult(0, emptyMap(), 0, leftToPeer = true)
                    }
                    val all = db.subscriptions().list()
                    retainFailures(all.filter { it.lastError != null }.mapTo(HashSet()) { it.key })
                    val plan = planRound(all.filterNot { firstFetches.isRunning(it.key) }, channelSignals(), clock(), mode, prefs.prefValue(SmartUpdatesPref))
                    val sources = plan.due.map { it.source }.distinct()
                    val heavy = sources.filter { networkPolicy.isHeavyLoad(it) }.toSet()
                    val stats = sources.associateWith { prefs.prefValue(sourceStatsPref(it)) }
                    val hearings = stats.mapValues { (source, s) -> SourceHearing(s.silent, s.hanging, feeds = source == RSS_SOURCE) }
                    val asked = plan.copy(due = plan.due.groupBy { it.source }.flatMap { (source, subs) -> hearings.getValue(source).order(subs, clock()) })
                    Round(this@Refresh, state, asked, hearings, stats[RSS_SOURCE]?.large, all, heavy, onProgress, ::retryAt).also { round = it }.run()
                }
            } catch (e: CancellationException) {
                // why: only our own stop is swallowed; a cancelled caller still cancels the round without its finish, as before
                if (!stopRequested || !currentCoroutineContext().isActive) throw e
                stopped = true
                round?.result() ?: RefreshResult(0, emptyMap(), 0)
            }
            // why: a stopped round still stores its stats and schedules its retries, but never counts as a full refresh
            round?.finish(complete = !stopped)
            completed = !stopped && !result.leftToPeer
            result
        } finally {
            // why: a stopped or cancelled round still releases its lease; a round that did not finish keeps the group's last finish
            claim?.let { mine ->
                withContext(NonCancellable) {
                    val end = clock()
                    // why: scheduled, and the round's own result or failure must not be replaced by the release's: a lease that is not put back runs out on its own; an Error is logged
                    runCatchingContained { db.refreshLease().put(mine.copy(untilMillis = end, finishedAtMillis = if (completed) end else mine.finishedAtMillis)) }.onFailure { e -> if (e !is Exception) CrashReports.error("refresh", e) }
                }
            }
            running = null
            own.cancel()
            state.value = UpdatesState()
        }
    }

    // why: tiers come from history, cadence from the known uploads already in the feed, so planning a round costs no calls
    suspend fun channelSignals(): Map<SubKey, ChannelSignals> {
        val watch = watchTiers(db.history().list(), clock())
        val uploads = db.feed().publishedTimes().groupBy({ SubKey(it.source, it.creatorId) }, { it.publishedAtMillis })
        val families = db.feed().typeCounts().groupBy({ SubKey(it.source, it.creatorId) }, { it }).mapValues { (_, rows) -> dominantSubscriptionType(rows) }
        return (watch.keys + uploads.keys).associateWith { k ->
            val times = uploads[k].orEmpty()
            ChannelSignals(watch[k] ?: UNWATCHED, uploadCadence(uploadTimes(times, families[k])), weeklySlot(times))
        }
    }

    fun later(mode: RefreshMode, trigger: RefreshTrigger): Job? {
        if (lock.isLocked) return null
        return scope.launch {
            runCatchingContained {
                round(mode, trigger) {}
            }.onFailure { e ->
                CrashReports.error("refresh", e)
                // why: a failed background round is dropped; the next round retries
            }
        }
    }

    suspend fun one(source: String, creatorId: String): String? {
        val key = SubKey(source, creatorId)
        val sub = db.subscriptions().get(source, creatorId) ?: run {
            rememberFailure(key, null, null)
            return "not subscribed"
        }
        rememberFailure(key, null, null)
        var found = Fetched()
        var alongside: (suspend () -> Unit)? = null
        var cause: Throwable? = null
        val error = runCatchingExceptions {
            if (source == RSS_SOURCE) {
                // why: the user asks for this one feed, so what an earlier round remembers of it does not answer
                val fetched = rssFeeds.refresh(creatorId, collects = null)
                found = Fetched(fetched.items)
                alongside = fetched.alongside
            } else {
                found = sourceCalls.callSource(source) { rt -> uploads.of(rt, sub) }
            }
            null
        }.getOrElse { e ->
            cause = e
            e.errorText()
        }
        // why: what this device lacks is told as it is now and not stored, since the row syncs to devices that may have it
        if (lacksSetUp(cause)) return error
        val now = clock()
        RefreshWrites(this).run {
            add(sub, found, cause?.storedError(now), alongside)
            flush()
        }
        rememberFailure(key, error, cause)
        cause.pausedUntil(now)?.let { retryAt(source, it) }
        if (error == null) groups.categorizeLater()
        return error
    }

    // why: one retry per source: a later limit on the same source replaces the earlier one
    // why: a retry round runs inside the stored job, and cancelling it would skip the rest of that round's finish()
    private suspend fun retryAt(source: String, at: Long) {
        val self = currentCoroutineContext()[Job]
        retries.put(
            source,
            scope.launch {
                delay((at - clock()).coerceAtLeast(0))
                runCatchingContained {
                    round(RefreshMode.SMART, RefreshTrigger.USER) {}
                }.onFailure { e ->
                    CrashReports.error("refresh", e)
                    // why: a failed retry waits for the next round
                }
            },
        )?.takeIf { it !== self }?.cancel()
    }
}

// why: a round and a one-subscription refresh fetch uploads the same way; it holds nothing, so each makes its own
private class Uploads(private val refresh: Refresh) {
    suspend fun of(rt: ExtensionRuntime, sub: Subscription): Fetched = if (sub.kind == SubscriptionKind.SERIES) {
        refresh.seriesFeed.fetch(rt, sub, refresh.clock())
    } else {
        val page = rt.uploads(sub.creatorId)
        Fetched(page.items.map { it.toFeedItem(sub, refresh.clock()) }, listed = page.listed())
    }
}

// why: thrown out of forEachOfSource's callback to stop the rest of that source once its rate limit says wait
private class SourceLimited : Exception()

// why: as SourceLimited, once the source has not answered several calls in a row
private class SourceSilent : Exception()

private class SourceTally {
    var total = 0
    var attempted = 0
    var failed = 0
    var retryAt: Long? = null

    /** Channels the round left out because nothing answered. */
    var left = 0

    /** Whether that was the source's fault. */
    var blamed = false
}

private class Round(
    private val refresh: Refresh,
    private val updates: MutableStateFlow<UpdatesState>,
    private val plan: RoundPlan,
    /** Who of each source due answers; [plan] has the channels in their order. */
    private val hearings: Map<String, SourceHearing>,
    largeFeeds: Set<Int>?,
    private val all: List<Subscription>,
    private val heavy: Set<String>,
    private val onProgress: (RefreshProgress) -> Unit,
    private val retryAt: suspend (source: String, at: Long) -> Unit,
) {
    private val lock = Mutex()
    private val failed = HashMap<SubKey, String>()
    private var refreshed = 0
    private var noExtension = 0
    private var done = 0
    private val writes = RefreshWrites(refresh)
    private val uploads = Uploads(refresh)
    private val echo = RoundEcho()
    private val feeds = FeedFetches(refresh.defaultDispatcher, largeFeeds)
    private val tallies = plan.due.groupBy { it.source }.mapValues { (_, subs) -> SourceTally().also { it.total = subs.size } }

    // why: told inside the lock, since fetches end on several threads and an older count told after a newer one would step back
    private suspend fun advance(sub: Subscription, n: Int, ok: Boolean?) = lock.withLock {
        done += n
        val t = tallies.getValue(sub.source)
        if (ok != null) {
            t.attempted += n
            if (!ok) t.failed += n
        }
        val p = RefreshProgress(done, plan.due.size)
        updates.value = UpdatesState(true, p, heavyProgress())
        onProgress(p)
    }

    private fun heavyProgress(): Map<String, RefreshProgress> = heavy.associateWith { s -> tallies[s]?.let { RefreshProgress(it.attempted, it.total) } ?: RefreshProgress(0, 0) }

    private suspend fun ok(sub: Subscription, fetched: Fetched, alongside: (suspend () -> Unit)? = null) {
        writes.add(sub, fetched, null, alongside)
        refresh.rememberFailure(sub.key, null, null)
        lock.withLock { refreshed++ }
        advance(sub, 1, true)
    }

    private suspend fun fail(sub: Subscription, error: String, cause: Throwable? = null) {
        writes.add(sub, emptyList(), error)
        refresh.rememberFailure(sub.key, error, cause)
        lock.withLock { failed[sub.key] = error }
        advance(sub, 1, false)
    }

    /** Takes down that [call], for [sub], was answered. */
    private fun heard(sub: Subscription, call: Int) {
        echo.answered(call)
        hearings.getValue(sub.source).answered(sub)
    }

    /** Takes down what the failure of [call], for [sub], says of who answers. */
    private fun notHeard(sub: Subscription, call: Int, error: Throwable?) {
        val hearing = hearings.getValue(sub.source)
        if (error?.isNoAnswer() != true) return hearing.refused()
        hearing.missed(sub, call)
        // why: a channel known to hang says nothing of the connection
        if (!hearing.hangs(sub)) echo.silent(sub.source, call)
    }

    /** The round goes on without [subs], one source's channels, which keep what they have stored and so are due again. */
    private suspend fun leave(subs: List<Subscription>) {
        val source = subs.firstOrNull()?.source ?: return
        lock.withLock { tallies.getValue(source).left += subs.size }
        advance(subs.first(), subs.size, null)
    }

    /** As [leave], for a source that is itself silent: its channels say so. */
    private suspend fun giveUp(source: String, subs: List<Subscription>) {
        lock.withLock {
            tallies.getValue(source).blamed = true
            subs.forEach { failed[it.key] = SOURCE_SILENT }
        }
        subs.map { it.creatorId }.chunked(500).forEach { refresh.db.subscriptions().setErrors(source, it, SOURCE_SILENT) }
        subs.forEach { refresh.rememberFailure(it.key, SOURCE_SILENT, null) }
        leave(subs)
    }

    suspend fun run(): RefreshResult {
        onProgress(RefreshProgress(0, plan.due.size))
        updates.value = UpdatesState(true, RefreshProgress(0, plan.due.size), heavyProgress())
        coroutineScope {
            val (rss, ext) = plan.due.partition { it.source == RSS_SOURCE }
            val collects = if (rss.isEmpty()) "" else smartCollection(refresh.db, refresh.prefs)
            val jobs = rss.map { sub ->
                async {
                    feeds.run(sub) {
                        if (hearings.getValue(sub.source).enough) return@run leave(listOf(sub))
                        val call = echo.ask()
                        runCatchingContained {
                            val fetched = refresh.rssFeeds.refresh(sub.creatorId, collects)
                            feeds.read(sub, fetched.bytes)
                            ok(sub, Fetched(fetched.items), fetched.alongside)
                        }.onFailure { e ->
                            // why: as forEachOfSource does for the other sources of the round: an Error is logged and fails this subscription, and a VM failure leaves after that
                            if (e !is Exception) CrashReports.error("refresh", e)
                            notHeard(sub, call, e)
                            fail(sub, e.errorText(), e)
                            if (e.isFatal()) throw e
                        }.onSuccess { heard(sub, call) }
                    }
                }
            } + ext.groupBy { it.source }.map { (source, group) -> async { refreshSource(source, group) } }
            try {
                jobs.awaitAll()
            } finally {
                withContext(NonCancellable) { writes.flush() }
            }
        }
        return result()
    }

    suspend fun result(): RefreshResult = lock.withLock { RefreshResult(refreshed, HashMap(failed), noExtension, plan.skipped) }

    private suspend fun refreshSource(source: String, group: List<Subscription>) {
        var fetched = Fetched()
        var left = group.size
        val hearing = hearings.getValue(source)
        var call = 0
        try {
            refresh.sourceCalls.forEachOfSource(source, group, onOutcome = { sub, outcome ->
                left--
                when (outcome) {
                    CallOutcome.Ok -> {
                        heard(sub, call)
                        ok(sub, fetched)
                    }

                    is CallOutcome.Failed -> {
                        notHeard(sub, call, outcome.cause)
                        val now = refresh.clock()
                        val blocked = refresh.pacers.blockedFor(source)
                        val retryAt = listOfNotNull(outcome.cause.pausedUntil(now), (now + blocked).takeIf { blocked > CALL_TIMEOUT_MILLIS }).maxOrNull()
                        if (retryAt != null) {
                            lock.withLock { tallies.getValue(source).retryAt = retryAt }
                            writes.add(sub, emptyList(), sourceLimitError(retryAt))
                            refresh.rememberFailure(sub.key, sourceLimitError(retryAt), null)
                            advance(sub, 1 + left, null)
                            throw SourceLimited()
                        }
                        // why: a device without the account has nothing to store or to count: the Feed says what is missing as it is now
                        if (lacksSetUp(outcome.cause)) advance(sub, 1, null) else fail(sub, outcome.error, outcome.cause)
                        if (hearing.enough) {
                            val rest = group.takeLast(left)
                            if (!hearing.hangs(sub) && echo.onlySilent(source, hearing.silentFrom)) giveUp(source, rest) else leave(rest)
                            throw SourceSilent()
                        }
                    }

                    CallOutcome.NotInstalled -> {
                        refresh.rememberFailure(sub.key, "not installed", null)
                        lock.withLock { noExtension++ }
                        advance(sub, 1, null)
                    }
                }
                fetched = Fetched()
            }) { rt, sub ->
                call = echo.ask()
                fetched = uploads.of(rt, sub)
            }
        } catch (ignored: SourceLimited) {
            // why: the rest of the source keeps its state and is due again in the retry round
        } catch (ignored: SourceSilent) {
            // why: the rest of the source is due again in the next round
        }
    }

    /** Stores each source's stats and heavy load, schedules source-limit retries, then starts the deferred work. */
    suspend fun finish(complete: Boolean = true) {
        val now = refresh.clock()
        val skippedByCadence = plan.skippedByCadence.groupingBy { it.source }.eachCount()
        val subsOf = all.groupingBy { it.source }.eachCount()
        val followed = all.mapTo(HashSet()) { it.code }
        val drained = mutableMapOf<String, CallCount>()
        for (source in all.map { it.source }.distinct()) {
            // why: a source a stop left unchecked keeps its stats; one that was limited keeps its retry
            val t = tallies[source]?.takeIf { complete || it.attempted > 0 || it.retryAt != null }
            val count = refresh.pacers.drain(source).also { drained[source] = it }
            val before = refresh.prefs.prefValue(sourceStatsPref(source))
            val checkedAll = complete && t != null && t.retryAt == null && t.left == 0 && t.total == subsOf.getValue(source)
            refresh.prefs.set(
                sourceStatsPref(source),
                before.withCalls(count, now).copy(
                    heavy = if (t == null) {
                        heavyNow(source, { before }, { subsOf.getValue(source) })
                    } else {
                        source != RSS_SOURCE && heavyLoad(subsOf.getValue(source), count.refusals, t.attempted, t.failed)
                    },
                    lastRoundMillis = if (t != null) now else before.lastRoundMillis,
                    lastFullRefreshMillis = if (checkedAll) now else before.lastFullRefreshMillis,
                    failures = t?.failed ?: before.failures,
                    skippedByCadence = skippedByCadence[source] ?: 0,
                    retryAtMillis = t?.retryAt,
                    silent = if (t == null) before.silent else hearings.getValue(source).silent(t.blamed),
                    hanging = if (t == null) before.hanging else hearings.getValue(source).hanging() intersect followed,
                    large = if (source == RSS_SOURCE && t != null) feeds.large intersect followed else before.large,
                ),
            )
            t?.retryAt?.let { retryAt(source, it) }
        }
        // why: an extension nothing is followed from still made calls, which its health shows
        if (complete) {
            for (source in refresh.pacers.counted() - all.mapTo(HashSet()) { it.source }) {
                val count = refresh.pacers.drain(source).also { drained[source] = it }
                refresh.prefs.set(sourceStatsPref(source), refresh.prefs.prefValue(sourceStatsPref(source)).withCalls(count, now))
            }
        }
        refresh.feedWrites.storeAllReleaseDates()
        // why: written every round, calls or not, so old addresses age out
        refresh.prefs.atOnce { refresh.prefs.set(AddressLogPref, refresh.prefs.prefValue(AddressLogPref).withAddresses(drained, now)) }
        // why: a round where nothing was fetched (offline after a long break) must not age out the whole feed
        if (tallies.values.any { it.attempted > it.failed }) refresh.db.feed().deleteFetchedBefore(now - FEED_KEEP_MILLIS)
        refresh.mediaLinkRepository.rematchAll()
        refresh.feedWrites.storeAllUploadGaps()
        refresh.groups.categorizeLater()
        if (heavy.isNotEmpty()) refresh.feed.fetchMissingAvatarsLater()
    }
}
