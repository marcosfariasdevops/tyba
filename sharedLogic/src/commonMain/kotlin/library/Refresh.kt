package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CALL_TIMEOUT_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.forEachOfSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.onPref
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** [skipped]: subscriptions smart updates left for a later round. [leftToPeer]: another device holds the feed lease or the group refreshed recently, so this round did not run. */
public data class RefreshResult(val refreshed: Int, val failed: Map<SubKey, String>, val noExtension: Int, val skipped: Int = 0, val leftToPeer: Boolean = false)

// why: a refresh rewrites fetchedAtMillis of items still in a channel's upload list, so only items that fell out of every refresh for 90 days go; history, playlists and downloads are other tables.
internal const val FEED_KEEP_MILLIS: Long = 90L * 24 * 60 * 60 * 1000

public data class RefreshProgress(val done: Int, val total: Int)

/** The refresh as the whole app sees it: whether a round runs, how far it got and, per source under heavy load, its channels done of due. */
public data class UpdatesState(val running: Boolean = false, val progress: RefreshProgress? = null, val heavy: Map<String, RefreshProgress> = emptyMap())

internal class RefreshWrites(private val lib: Library, private val roundAt: Long = lib.clock()) {
    private class RefreshRow(val sub: SubKey, val atMillis: Long, val error: String?, val items: List<FeedItem>)

    private val batch = WriteBatch<RefreshRow>(lib, subscriptionOf = { it.sub }) { rows -> write(rows) }
    private var news: Set<SubKey>? = null
    private var posting: Set<SubKey>? = null

    suspend fun add(sub: Subscription, fetched: List<FeedItem>, error: String?) = batch.add(RefreshRow(sub.key, lib.clock(), error, fetched))

    suspend fun flush() = batch.flush()

    private suspend fun write(rows: List<RefreshRow>) {
        val subs = if (news == null || posting == null) lib.db.subscriptions().list() else emptyList()
        val channels = news ?: lib.newsChannels(subs).also { news = it }
        val notifying = posting ?: lib.notifyingChannels(subs).also { posting = it }
        val kept = rows.flatMap { it.items }
        val fresh = if (channels.isEmpty()) emptyList() else lib.onlyFirstCopies(lib.newUploadsAmong(kept, channels))
        lib.storeFeed(kept) {
            for (r in rows) lib.db.subscriptions().setRefreshed(r.sub.source, r.sub.creatorId, r.atMillis, r.error)
        }
        lib.recordUpdates(fresh, roundAt)
        lib.announce(fresh.filter { SubKey(it.source, it.creatorId) in notifying })
    }
}

/**
 * One refresh round, one at a time: [RefreshMode.SMART] refreshes the subscriptions [planRound] finds due, most watched first;
 * [RefreshMode.ALL] every one. Progress counts the due ones. Smart updates off: every subscription, as before.
 * Per source the round decides heavy load and stores the source's stats; a source limit stops that source until its retry.
 */
public suspend fun Library.refresh(mode: RefreshMode = RefreshMode.SMART, trigger: RefreshTrigger = RefreshTrigger.USER, onProgress: (RefreshProgress) -> Unit = {}): RefreshResult = refreshing.round(mode, trigger, onProgress)

/** Starts a [refresh] in [Library.scope] unless one is running; a failure is dropped (the next round retries). */
public fun Library.refreshLater(mode: RefreshMode = RefreshMode.SMART, trigger: RefreshTrigger = RefreshTrigger.USER): Job? = refreshing.later(mode, trigger)

/** Stops the running [refresh] round: what it already fetched stays written, the channels it had not checked keep their schedule. No round: nothing happens. */
public fun Library.stopRefresh(): Unit = refreshing.stop()

/** Refreshes one subscription like [refresh] does; returns the error message or null on success (which clears lastError). */
public suspend fun Library.refreshSubscription(source: String, creatorId: String): String? = refreshing.one(source, creatorId)

private const val REFRESH_SYNC_WAIT_MILLIS = 5_000L

/** Rounds one at a time, the state every screen sees, and one source-limit retry per source; [Library.refreshing] is the one instance. */
internal class Refresh(private val lib: Library) {
    private val lock = Mutex()
    private val retries = concurrentMap<String, Job>()
    val state: MutableStateFlow<UpdatesState> = MutableStateFlow(UpdatesState())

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
                    if (lib.prefValue(SyncOnPref) && lib.deviceSync.isRunning) {
                        try {
                            lib.deviceSync.catchUp(REFRESH_SYNC_WAIT_MILLIS)
                        } catch (e: CancellationException) {
                            // why: a stop or a cancelled caller must end the round, not be read as a failed catch-up
                            throw e
                        } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
                            // why: the catch-up only helps the smart refresh skip channels, so a failure must not stop the round
                        }
                    }
                    if (lib.prefValue(SyncOnPref) && lib.prefValue(SyncType.FEED.onPref)) {
                        val id = lib.deviceSync.identity().id
                        val now = lib.clock()
                        val onBattery = lib.onBattery.value
                        val intervalMillis = lib.prefValue(BackgroundCheckPref).minutes * 60_000
                        // why: read, check and put in one write transaction, so two rounds on this device cannot both see a free lease and claim it
                        claim = lib.db.useWriterConnection { tx ->
                            tx.immediateTransaction {
                                val held = lib.db.refreshLease().get()
                                if (leaseAllows(held, id, now, trigger, onBattery, intervalMillis)) {
                                    RefreshLease(0, id, now, now + LEASE_MILLIS, held?.finishedAtMillis).also { lib.db.refreshLease().put(it) }
                                } else {
                                    null
                                }
                            }
                        } ?: return@withContext RefreshResult(0, emptyMap(), 0, leftToPeer = true)
                    }
                    val all = lib.db.subscriptions().list()
                    val plan = planRound(all, lib.channelSignals(), lib.clock(), mode, lib.prefValue(SmartUpdatesPref))
                    val heavy = plan.due.map { it.source }.distinct().filter { lib.isHeavyLoad(it) }.toSet()
                    Round(lib, state, plan, all, heavy, onProgress, ::retryAt).also { round = it }.run()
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
                    val end = lib.clock()
                    runCatching { lib.db.refreshLease().put(mine.copy(untilMillis = end, finishedAtMillis = if (completed) end else mine.finishedAtMillis)) }
                }
            }
            running = null
            own.cancel()
            state.value = UpdatesState()
        }
    }

    fun later(mode: RefreshMode, trigger: RefreshTrigger): Job? {
        if (lock.isLocked) return null
        return lib.scope.launch {
            try {
                round(mode, trigger) {}
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                CrashReports.error("refresh", e)
                // why: a failed background round is dropped; the next round retries
            }
        }
    }

    suspend fun one(source: String, creatorId: String): String? {
        val sub = lib.db.subscriptions().get(source, creatorId) ?: return "not subscribed"
        var items = emptyList<FeedItem>()
        val error = try {
            items = if (source == RSS_SOURCE) lib.rssUploads(sub) else lib.callSource(source) { rt -> lib.uploadsOf(rt, sub) }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            e.errorText()
        }
        RefreshWrites(lib).run {
            add(sub, items, error)
            flush()
        }
        if (error == null) lib.categorizeLater()
        return error
    }

    // why: one retry per source: a later limit on the same source replaces the earlier one
    // why: a retry round runs inside the stored job, and cancelling it would skip the rest of that round's finish()
    private suspend fun retryAt(source: String, at: Long) {
        val self = currentCoroutineContext()[Job]
        retries.put(
            source,
            lib.scope.launch {
                delay((at - lib.clock()).coerceAtLeast(0))
                try {
                    round(RefreshMode.SMART, RefreshTrigger.USER) {}
                } catch (e: CancellationException) {
                    throw e
                } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                    CrashReports.error("refresh", e)
                    // why: a failed retry waits for the next round
                }
            },
        )?.takeIf { it !== self }?.cancel()
    }
}

private suspend fun Library.rssUploads(sub: Subscription): List<FeedItem> = fetchFeed(sub.creatorId).items

private suspend fun Library.uploadsOf(rt: ExtensionRuntime, sub: Subscription): List<FeedItem> = if (sub.kind == SubscriptionKind.SERIES) seriesFeed(rt, sub, clock()) else rt.uploads(sub.creatorId).items.map { it.toFeedItem(sub, clock()) }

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
    private val updates: MutableStateFlow<UpdatesState>,
    private val plan: RoundPlan,
    private val all: List<Subscription>,
    private val heavy: Set<String>,
    private val onProgress: (RefreshProgress) -> Unit,
    private val retryAt: suspend (source: String, at: Long) -> Unit,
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
        updates.value = UpdatesState(true, p, state)
        onProgress(p)
    }

    private fun heavyProgress(): Map<String, RefreshProgress> = heavy.associateWith { s -> tallies[s]?.let { RefreshProgress(it.attempted, it.total) } ?: RefreshProgress(0, 0) }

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
        updates.value = UpdatesState(true, RefreshProgress(0, plan.due.size), heavyProgress())
        val gate = Semaphore(4)
        coroutineScope {
            val (rss, ext) = plan.due.partition { it.source == RSS_SOURCE }
            val jobs = rss.map { sub ->
                async {
                    gate.withPermit {
                        try {
                            ok(sub, lib.rssUploads(sub))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                            // why: the failure is reported, never fatal here; CancellationException is rethrown above
                            fail(sub, e.errorText())
                        }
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

    fun result(): RefreshResult = synchronized(lock) { RefreshResult(refreshed, HashMap(failed), noExtension, plan.skipped) }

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
            }) { rt, sub -> fetched = lib.uploadsOf(rt, sub) }
        } catch (ignored: SourceLimited) {
            // why: the rest of the source keeps its state and is due again in the retry round
        }
    }

    /** Stores each source's stats and heavy load, schedules source-limit retries, then starts the deferred work. */
    suspend fun finish(complete: Boolean = true) {
        val now = lib.clock()
        val skippedByCadence = plan.skippedByCadence.groupingBy { it.source }.eachCount()
        val subsOf = all.groupingBy { it.source }.eachCount()
        for (source in all.map { it.source }.distinct()) {
            // why: a source a stop left unchecked keeps its stats; one that was limited keeps its retry
            val t = tallies[source]?.takeIf { complete || it.attempted > 0 || it.retryAt != null }
            val count = lib.pacers.drain(source)
            val before = lib.prefValue(sourceStatsPref(source))
            val checkedAll = complete && t != null && t.retryAt == null && t.total == subsOf.getValue(source)
            lib.set(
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
                ),
            )
            t?.retryAt?.let { retryAt(source, it) }
        }
        // why: a round where nothing was fetched (offline after a long break) must not age out the whole feed
        if (tallies.values.any { it.attempted > it.failed }) lib.db.feed().deleteFetchedBefore(now - FEED_KEEP_MILLIS)
        lib.rematchAll()
        lib.storeAllUploadGaps()
        lib.categorizeLater()
        if (heavy.isNotEmpty()) lib.fetchMissingAvatarsLater()
    }
}
