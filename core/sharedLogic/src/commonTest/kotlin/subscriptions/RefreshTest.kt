@file:OptIn(ExperimentalCoroutinesApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RefreshLease
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshTrigger
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.sourceLimitRetryAt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.onPref
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val START = 1_000_000L
private const val SOURCE = "test.ext"
private const val LIMITED_BUNDLE = """globalThis.extension = { async uploads(id) {
    const res = await http.get("https://example.org/u/" + id);
    if (res.status !== 200) throw new Error("refused " + res.status);
    return { items: [] }; } };"""

class RefreshTest {
    private val keys = Keys()

    private fun sourceLibrary(
        scope: CoroutineScope = CoroutineScope(UnconfinedTestDispatcher()),
        clock: () -> Long = { START },
        pacers: Pacers = Pacers(),
        status: suspend () -> Int,
    ): TestGraph {
        val l = TestGraph(testDatabase(), extensionHttp = HttpFetcher { HttpResponse(it.url, status(), mapOf("retry-after" to "120"), "") }, scope = scope, clock = clock, pacers = pacers)
        val mb = lenientJson.encodeToString(manifest())
        runBlocking {
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            l.db.extensions().upsertInstalled(
                InstalledExtension(SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, LIMITED_BUNDLE, keys.sign(mb.encodeToByteArray(), LIMITED_BUNDLE.encodeToByteArray())),
            )
        }
        return l
    }

    private suspend fun TestGraph.sub(id: String): Subscription = db.subscriptions().list().first { it.creatorId == id }

    private suspend fun leaseGraph(syncOn: Boolean): TestGraph {
        val l = sourceLibrary { 200 }
        l.prefs.set(SyncOnPref, syncOn)
        l.prefs.set(SyncType.FEED.onPref, true)
        l.db.subscriptions().insertIgnore(listOf(Subscription(SOURCE, "ch1", "One", addedAtMillis = 1)))
        return l
    }

    @Test fun aBackgroundRoundLeavesTheFeedToTheDeviceHoldingTheLease() = runBlocking<Unit> {
        val l = leaseGraph(syncOn = true)
        l.db.refreshLease().put(RefreshLease(0, "other", START, START + 10 * 60_000))
        val left = l.feed.refresh(RefreshMode.ALL, RefreshTrigger.BACKGROUND)
        assertTrue(left.leftToPeer)
        assertNull(l.sub("ch1").lastRefreshMillis)
        val own = l.feed.refresh(RefreshMode.ALL, RefreshTrigger.USER)
        assertEquals(false, own.leftToPeer)
        assertNotNull(l.sub("ch1").lastRefreshMillis)
        l.scope.cancel()
    }

    @Test fun twoRoundsStartedTogetherOnADeviceHoldingNoLeaseBothLeaveTheFeedToThePeer() = runBlocking<Unit> {
        val l = leaseGraph(syncOn = true)
        val peer = RefreshLease(0, "other", START, START + 10 * 60_000)
        l.db.refreshLease().put(peer)
        val results = listOf(async { l.feed.refresh(RefreshMode.ALL, RefreshTrigger.BACKGROUND) }, async { l.feed.refresh(RefreshMode.ALL, RefreshTrigger.BACKGROUND) }).awaitAll()
        assertTrue(results.all { it.leftToPeer })
        assertEquals(peer.deviceId, l.db.refreshLease().get()?.deviceId)
        l.scope.cancel()
    }

    @Test fun twoRoundsStartedTogetherOnAFreeLeaseLeaveItHeldByThisDevice() = runBlocking<Unit> {
        val l = leaseGraph(syncOn = true)
        listOf(async { l.feed.refresh(RefreshMode.ALL, RefreshTrigger.BACKGROUND) }, async { l.feed.refresh(RefreshMode.ALL, RefreshTrigger.BACKGROUND) }).awaitAll()
        assertEquals(l.deviceSync.identity().id, l.db.refreshLease().get()?.deviceId)
        l.scope.cancel()
    }

    @Test fun aRoundWritesTheLeaseAndStampsItsEnd() = runBlocking<Unit> {
        val l = leaseGraph(syncOn = true)
        l.feed.refresh(RefreshMode.ALL)
        val lease = assertNotNull(l.db.refreshLease().get())
        assertEquals(l.deviceSync.identity().id, lease.deviceId)
        assertTrue(lease.untilMillis <= START)
        assertNotNull(lease.finishedAtMillis)
        l.scope.cancel()
    }

    @Test fun withSyncOffNoLeaseIsWritten() = runBlocking<Unit> {
        val l = leaseGraph(syncOn = false)
        l.feed.refresh(RefreshMode.ALL)
        assertNull(l.db.refreshLease().get())
        l.scope.cancel()
    }

    @Test fun aSubscriptionRemovedBeforeTheFlushNeverPoisonsTheBuffer() = runBlocking<Unit> {
        val lib = testGraph()
        val a = Subscription(SOURCE, "a", "A")
        val b = Subscription(SOURCE, "b", "B")
        lib.db.subscriptions().upsert(a)
        lib.db.subscriptions().upsert(b)
        val w = RefreshWrites(lib.koin.get())
        w.add(a, listOf(FeedItem(SOURCE, "ia", "a", "A", ContentType.VIDEO, "ta", "u")), null)
        w.add(b, listOf(FeedItem(SOURCE, "ib", "b", "B", ContentType.VIDEO, "tb", "u")), null)
        lib.db.subscriptions().delete(b.source, b.creatorId)
        w.flush()
        assertEquals(listOf("ia"), lib.db.feed().list().map { it.itemId })
        assertNotNull(lib.db.subscriptions().get(SOURCE, "a")!!.lastRefreshMillis)
        w.flush()
        assertEquals(listOf("ia"), lib.db.feed().list().map { it.itemId })
    }

    @Test fun sourceLimitStopsTheSourceWithoutFailing() = runBlocking<Unit> {
        val l = sourceLibrary { 429 }
        l.db.subscriptions().insertIgnore(listOf(Subscription(SOURCE, "ch1", "One", addedAtMillis = 1), Subscription(SOURCE, "ch2", "Two", addedAtMillis = 2)))
        val r = l.feed.refresh()
        assertTrue(r.failed.isEmpty(), "a source limit is not a failure: ${r.failed}")
        val retryAt = assertNotNull(l.sub("ch1").sourceLimitRetryAt())
        assertTrue(retryAt in START + 60_000..START + 120_000, "retry at $retryAt")
        assertNull(l.sub("ch2").lastRefreshMillis)
        assertTrue(l.subscriptions.failed().first().isEmpty())
        assertEquals(retryAt, l.prefs.pref(sourceStatsPref(SOURCE)).first().retryAtMillis)
        l.scope.cancel()
    }

    @Test fun aSourceLimitRetriesTheRoundAtItsTime() = runTest {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val clock = { START + testScheduler.currentTime }
        val calls = AtomicInt(0)
        var limited = true
        val l = sourceLibrary(scope, clock, Pacers(clock)) {
            val _ = calls.incrementAndFetch()
            if (limited) 429 else 200
        }
        l.db.subscriptions().insertIgnore(listOf(Subscription(SOURCE, "ch1", "One")))
        l.feed.refresh()
        assertEquals(START + 120_000, l.sub("ch1").sourceLimitRetryAt())
        limited = false
        advanceTimeBy(119_999)
        runCurrent()
        assertEquals(1, calls.load(), "no call before the retry time")
        advanceTimeBy(1)
        // why: the retry's last write clears the stored retry time, and Room's flow tells the test when it is there
        l.prefs.pref(sourceStatsPref(SOURCE)).first { it.retryAtMillis == null }
        l.feed.updates.first { !it.running }
        assertNull(l.sub("ch1").lastError)
        assertEquals(2, calls.load())
        assertEquals(START + 120_000, l.sub("ch1").lastRefreshMillis)
        scope.cancel()
    }

    @Test fun aRetryRoundThatIsLimitedAgainStillFinishes() = runTest {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val clock = { START + testScheduler.currentTime }
        val l = sourceLibrary(scope, clock, Pacers(clock)) { 429 }
        l.db.subscriptions().insertIgnore(listOf(Subscription(SOURCE, "ch1", "One")))
        l.feed.refresh()
        val day = 24 * 60 * 60 * 1000L
        l.db.feed().upsertAll((1..4).map { FeedItem(SOURCE, "i$it", "ch1", "One", ContentType.VIDEO, "T", "u", publishedAtMillis = it * day, fetchedAtMillis = START) })
        assertNull(l.sub("ch1").uploadGapMillis)
        advanceTimeBy(120_000)
        l.subscriptions.all().first { subs -> subs.single().uploadGapMillis != null }
        scope.cancel()
    }

    @Test fun stoppingARoundKeepsWhatItFetchedAndTheRestKeepsItsSchedule() = runBlocking<Unit> {
        val calls = AtomicInt(0)
        val reached = CompletableDeferred<Unit>()
        var hang = true
        val l = sourceLibrary {
            if (hang && calls.incrementAndFetch() == 2) {
                reached.complete(Unit)
                awaitCancellation()
            } else {
                200
            }
        }
        l.db.subscriptions().insertIgnore(listOf(Subscription(SOURCE, "ch1", "One", addedAtMillis = 1), Subscription(SOURCE, "ch2", "Two", addedAtMillis = 2), Subscription(SOURCE, "ch3", "Three", addedAtMillis = 3)))
        val round = async { l.feed.refresh(RefreshMode.ALL) }
        reached.await()
        assertTrue(l.feed.updates.value.running)
        l.feed.stopRefresh()
        val r = round.await()
        assertEquals(1, r.refreshed)
        assertTrue(r.failed.isEmpty(), "a stop is not a failure: ${r.failed}")
        assertEquals(START, l.sub("ch1").lastRefreshMillis, "what was fetched stays written")
        assertNull(l.sub("ch2").lastRefreshMillis)
        assertNull(l.sub("ch3").lastRefreshMillis)
        assertNull(l.sub("ch2").lastError)
        assertTrue(!l.feed.updates.value.running)
        assertNull(l.prefs.pref(sourceStatsPref(SOURCE)).first().lastFullRefreshMillis, "a stopped round is not a full refresh")
        hang = false
        val again = l.feed.refresh(RefreshMode.ALL)
        assertEquals(3, again.refreshed)
        assertNotNull(l.prefs.pref(sourceStatsPref(SOURCE)).first().lastFullRefreshMillis)
        l.scope.cancel()
    }

    @Test fun aSecondRefreshOfTheSameItemKeepsItsFirstSeenTime() = runBlocking<Unit> {
        var now = START
        val lib = testGraph(clock = { now })
        val sub = Subscription(SOURCE, "a", "A")
        lib.db.subscriptions().upsert(sub)
        val item = FeedItem(SOURCE, "i", "a", "A", ContentType.VIDEO, "t", "u", publishedAtMillis = START - 1_000)
        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(item), null)
            flush()
        }
        assertEquals(START, lib.db.feed().get(SOURCE, "i")?.firstSeenAtMillis)

        now = START + 10_000
        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(item.copy(fetchedAtMillis = now, firstSeenAtMillis = now)), null)
            flush()
        }
        assertEquals(START, lib.db.feed().get(SOURCE, "i")?.firstSeenAtMillis)
    }

    @Test fun stoppingWithoutARoundDoesNothing() = runBlocking<Unit> {
        val l = sourceLibrary { 200 }
        l.feed.stopRefresh()
        l.db.subscriptions().insertIgnore(listOf(Subscription(SOURCE, "ch1", "One", addedAtMillis = 1)))
        assertEquals(1, l.feed.refresh(RefreshMode.ALL).refreshed)
        l.scope.cancel()
    }
}
