package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlaybackStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SeriesKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.seriesAudioPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.survivableErrors
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.FakePeers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.FakeSystemDownloads
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.IOException
import okio.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun item(id: String, type: ContentType = ContentType.VIDEO) = PlayItem("ext", id, type, "Title $id", "https://e/$id")
private fun prog(url: String, h: Int = 720) = Stream(url, StreamKind.PROGRESSIVE, "video/mp4", h)

private class Env(manifests: Boolean = false, scope: CoroutineScope? = null, peers: FakePeers? = null, resolve: (suspend (PlayItem) -> Pair<Detail?, Streams>)? = null) {
    var now = 1_000_000L
    val lib = TestGraph(
        Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build(),
        scope = CoroutineScope(UnconfinedTestDispatcher()),
        clock = { now },
        relayPeers = peers,
    )
    val dir: Path = tempDirectory("mgr")
    val host = fakeHost(dir, manifests)
    val requests = mutableListOf<Pair<String, String?>>()
    var status = HttpStatusCode.OK

    /** A server that announces a file and sends none of it. */
    var stalled = false
    val answered = CompletableDeferred<Unit>()
    val bodies = mutableMapOf<String, ByteArray>()
    var streams = Streams(listOf(prog("https://m/v.mp4")), playerHeaders = mapOf("Referer" to "r"))
    var detail = Detail(Item("x", ContentType.VIDEO, "T", "u"), description = "d")
    val http = HttpClient(
        MockEngine { req ->
            val u = req.url.toString()
            requests += u to req.headers["Referer"]
            if (status != HttpStatusCode.OK) {
                respond("", status)
            } else {
                val b = bodies[u] ?: u.encodeToByteArray()
                answered.complete(Unit)
                respond(if (stalled) ByteChannel() else ByteReadChannel(b), HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, b.size.toString()))
            }
        },
    )
    val m = downloadManager(lib, host, http, scope ?: lib.scope, { "de" }, resolve ?: { detail to streams })
    val dao get() = lib.db.downloads()
    suspend fun row(id: String) = dao.get("ext", id)!!
    fun files(sub: String = "a") = testFile(dir, sub).list().toList()
}

// why: mirrors the cap the manager keeps; the constant is private to its file
private const val KEPT = 500

// why: an Error that is not a VM failure (a stack overflow from source data, an assertion in a parser) is one item's failure, so a test throws one of its own
private class ItemError : Error("item")

class ManagerTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    // why: Room flows run on real time, outside the test scheduler; the timeout only guards a hang
    private suspend fun <T> Flow<T>.await(p: (T) -> Boolean): T = threads.run { withTimeout(10_000) { first(p) } }

    @Test fun manualProgressive() = runTest {
        val t = Env()
        t.bodies["https://m/v.mp4"] = ByteArray(1000) { it.toByte() }
        t.m.download(item("1"))
        assertTrue(t.m.runNext())
        val r = t.row("1")
        assertEquals(DownloadStatus.DONE, r.status)
        val path = assertNotNull(r.path)
        val file = testFile(path)
        assertTrue(path.endsWith(".mp4"))
        assertEquals(testFile(t.dir, "a"), file.parentFile)
        assertContentEquals(t.bodies["https://m/v.mp4"], file.readBytes())
        assertEquals(1000, r.sizeBytes)
        assertEquals(t.detail, decodeDetail(r.detailJson))
        assertEquals("r", t.requests.single().second)
        assertTrue(t.files().none { it.endsWith(".part") })
        assertFalse(t.m.runNext())
    }

    @Test fun separateAv() = runTest {
        val t = Env()
        t.streams = Streams(listOf(Stream("https://m/v", StreamKind.VIDEO_ONLY, "video/mp4", 1080), Stream("https://m/a", StreamKind.AUDIO_ONLY, "audio/mp4")))
        t.m.download(item("1"))
        t.m.runNext()
        val r = t.row("1")
        assertEquals(DownloadStatus.DONE, r.status)
        assertTrue(r.path!!.endsWith(".mkv"))
        assertEquals(1, t.host.muxed.size)
        assertTrue(t.files().none { it.endsWith(".part") })
    }

    @Test fun anEpisodeIsDownloadedWithTheAudioOfItsSeries() = runTest {
        val t = Env()
        t.streams = Streams(listOf(Stream("https://m/v", StreamKind.VIDEO_ONLY, "video/mp4", 1080)) + listOf("en", "pt").map { Stream("https://m/$it", StreamKind.AUDIO_ONLY, "audio/mp4", language = it) })
        t.lib.prefs.set(seriesAudioPref(SeriesKey("ext", "sr")), "pt")
        t.m.download(item("1").copy(entry = EntryRef("sr", "Show", "s1", 1, 1.0)))
        t.m.runNext()
        assertEquals(setOf("https://m/v", "https://m/pt"), t.requests.map { it.first }.toSet())
        t.requests.clear()
        t.m.download(item("2"))
        t.m.runNext()
        assertEquals(setOf("https://m/v", "https://m/en"), t.requests.map { it.first }.toSet())
    }

    @Test fun manifestOnly() = runTest {
        val manifest = Streams(listOf(Stream("https://m/x.m3u8", StreamKind.HLS)))
        val no = Env().apply { streams = manifest }
        no.m.download(item("1"))
        no.m.runNext()
        assertEquals(DownloadStatus.FAILED, no.row("1").status)
        assertEquals(UNAVAILABLE_ERROR, no.row("1").error)
        assertFalse(no.m.runNext())
        val yes = Env(manifests = true).apply { streams = manifest }
        yes.m.download(item("1"))
        yes.m.runNext()
        assertEquals(DownloadStatus.DONE, yes.row("1").status)
        assertTrue(yes.row("1").path!!.endsWith(".mkv"))
        assertEquals("manifest:https://m/x.m3u8:1080:false", yes.host.fetched.single())
    }

    @Test fun retries() = runTest {
        val t = Env()
        t.status = HttpStatusCode.InternalServerError
        t.m.download(item("1"))
        for ((i, delay) in listOf(30_000L, 60_000L, 120_000L).withIndex()) {
            assertTrue(t.m.runNext())
            val r = t.row("1")
            assertEquals(DownloadStatus.QUEUED, r.status)
            assertEquals(i + 1, r.attempts)
            assertEquals(t.now + delay, r.retryAtMillis)
            assertFalse(t.m.runNext())
            t.now = r.retryAtMillis
        }
        assertTrue(t.m.runNext())
        assertEquals(DownloadStatus.FAILED, t.row("1").status)
        assertNotNull(t.row("1").error)
        t.status = HttpStatusCode.OK
        t.m.resume("ext", "1")
        assertEquals(0, t.row("1").attempts)
        assertTrue(t.m.runNext())
        assertEquals(DownloadStatus.DONE, t.row("1").status)
    }

    @Test fun anExceptionFromTheSourceIsAFailedAttempt() = runTest {
        val t = Env(resolve = { error("source down") })
        t.m.download(item("1"))
        assertTrue(t.m.runNext())
        val r = t.row("1")
        assertEquals(DownloadStatus.QUEUED, r.status)
        assertEquals(1, r.attempts)
    }

    @Test fun anErrorThatIsNotFatalIsOneFailedAttemptAndDoesNotLeave() = runTest {
        val t = Env(resolve = { throw ItemError() })
        t.m.download(item("1"))
        for ((i, delay) in listOf(30_000L, 60_000L, 120_000L).withIndex()) {
            assertTrue(t.m.runNext(), "the Error stays in process: it is not a VM failure, so it does not end the app")
            val r = t.row("1")
            assertEquals(DownloadStatus.QUEUED, r.status, "the attempt is recorded, so a relaunch does not replay it at once")
            assertEquals(i + 1, r.attempts)
            assertEquals(t.now + delay, r.retryAtMillis)
            t.now = r.retryAtMillis
        }
        assertTrue(t.m.runNext())
        assertEquals(DownloadStatus.FAILED, t.row("1").status)
        assertNotNull(t.row("1").error)
        assertFalse(t.m.runNext())
    }

    @Test fun aVmFailureIsRecordedAsAnAttemptAndThenLeaves() = runTest {
        val t = Env(resolve = { throw OutOfMemoryError("test") })
        t.m.download(item("1"))
        assertFailsWith<OutOfMemoryError> { t.m.runNext() }
        val r = t.row("1")
        assertEquals(DownloadStatus.QUEUED, r.status, "recorded before it leaves, so a relaunch does not claim it again at once")
        assertEquals(1, r.attempts)
    }

    @Test fun aSurvivableErrorFromTheSourceIsOneFailedAttemptAndStays() = runTest {
        for (error in survivableErrors()) {
            val t = Env(resolve = { throw error })
            t.m.download(item("1"))
            assertTrue(t.m.runNext())
            val r = t.row("1")
            assertEquals(DownloadStatus.QUEUED, r.status, "$error")
            assertEquals(1, r.attempts, "$error")
        }
    }

    @Test fun aCancelledDownloadIsNotAFailedAttempt() = runTest {
        val reached = CompletableDeferred<Unit>()
        val t = Env(resolve = {
            reached.complete(Unit)
            awaitCancellation()
        })
        t.m.download(item("1"))
        val job = launch { t.m.runNext() }
        threads.run { withTimeout(10_000) { reached.await() } }
        job.cancelAndJoin()
        val r = t.row("1")
        assertEquals(DownloadStatus.RUNNING, r.status)
        assertEquals(0, r.attempts)
    }

    @Test fun holdPutsWhatRunsBackAndStartsNothingUntilGoOn() = runTest {
        val reached = CompletableDeferred<Unit>()
        val scope = threads.scope()
        var stuck = true
        val done = prog("https://m/v.mp4")
        val t = Env(scope = scope, resolve = {
            if (stuck) {
                reached.complete(Unit)
                awaitCancellation()
            }
            Detail(Item("x", ContentType.VIDEO, "T", "u")) to Streams(listOf(done))
        })
        t.m.start()
        t.m.download(item("1"))
        threads.run { withTimeout(10_000) { reached.await() } }
        t.m.hold()
        val r = t.row("1")
        assertEquals(DownloadStatus.QUEUED, r.status)
        assertEquals(0, r.attempts)
        assertFalse(t.m.runNext())
        stuck = false
        t.m.goOn()
        t.dao.observe().await { rows -> rows.single().status == DownloadStatus.DONE }
        scope.cancel()
    }

    @Test fun holdLeavesWhatTheSystemFetches() = runTest {
        val finish = CompletableDeferred<Unit>()
        val scope = threads.scope()
        val t = Env(scope = scope)
        val system = FakeSystemDownloads {
            finish.await()
            it.part.writeBytes(ByteArray(1000))
            true
        }
        t.host.systemDownloads = system
        t.bodies["https://m/v.mp4"] = ByteArray(1000)
        t.stalled = true
        t.streams = t.streams.copy(playerHeaders = emptyMap())
        t.m.start()
        t.m.download(item("1"))
        threads.run { withTimeout(10_000) { t.answered.await() } }
        system.wanted.value = HandOver.BEGUN
        system.asked.await { it.isNotEmpty() }
        t.m.hold()
        assertEquals(DownloadStatus.RUNNING, t.row("1").status)
        finish.complete(Unit)
        t.dao.observe().await { rows -> rows.single().status == DownloadStatus.DONE }
        scope.cancel()
    }

    @Test fun relayedRowsWaitWhileSyncIsClosedAndOthersGoOn() = runTest {
        val peers = FakePeers()
        val reached = CompletableDeferred<Unit>()
        val scope = threads.scope()
        val t = Env(scope = scope, peers = peers, resolve = {
            reached.complete(Unit)
            awaitCancellation()
        })
        t.lib.prefs.set(relayRoutePref("ext"), RelayRoute.Through("peer-1"))
        t.m.start()
        t.m.download(item("1"))
        threads.run { withTimeout(10_000) { reached.await() } }
        t.m.holdRelayed()
        peers.relaying = emptyList()
        val r = t.row("1")
        assertEquals(DownloadStatus.QUEUED, r.status)
        assertEquals(0, r.attempts)
        assertFalse(t.m.runNext())
        // why: a task of the system's would otherwise last until its time is over
        t.m.pending().await { !it }
        peers.relaying = listOf("peer-1")
        t.m.goOnRelayed()
        t.m.pending().await { it }
        scope.cancel()
    }

    @Test fun aSourceMovedToARelayWaitsToo() = runTest {
        val peers = FakePeers()
        val t = Env(peers = peers)
        assertTrue(t.lib.sourceRelay.reroute(t.lib.sourceRelay.watch("ext"), IOException("blocked")))
        t.m.download(item("1"))
        t.m.holdRelayed()
        peers.relaying = emptyList()
        assertFalse(t.m.runNext())
        // why: any look at the route while the device is gone puts the source back on direct
        assertNull(t.lib.sourceRelay.peerFor("ext"))
        t.m.holdRelayed()
        assertFalse(t.m.runNext())
        peers.relaying = listOf("peer-1")
        t.m.goOnRelayed()
        assertTrue(t.m.runNext())
    }

    @Test fun aBlockedRowWaitsForRelaysAndKeepsItsAttempts() = runTest {
        val t = Env(peers = FakePeers(emptyList()), resolve = { throw IOException("HTTP 403") })
        t.lib.prefs.set(SyncOnPref, true)
        t.m.download(item("1"))
        t.m.holdRelayed()
        assertTrue(t.m.runNext())
        assertEquals(DownloadStatus.QUEUED to 0, t.row("1").let { it.status to it.attempts })
        assertFalse(t.m.runNext())
        t.m.goOnRelayed()
        assertTrue(t.m.runNext())
        assertEquals(1, t.row("1").attempts)
    }

    @Test fun aBlockedRowLeavesTheOthersOfItsSourceGoing() = runTest {
        val t = Env(peers = FakePeers(emptyList()), resolve = { if (it.itemId == "1") throw IOException("not available in your country") else Detail(Item("x", ContentType.VIDEO, "T", "u")) to Streams(listOf(prog("https://m/v.mp4"))) })
        t.lib.prefs.set(SyncOnPref, true)
        t.m.download(item("1"))
        t.now++
        t.m.download(item("2"))
        t.m.holdRelayed()
        assertTrue(t.m.runNext())
        assertTrue(t.m.pending().first())
        assertTrue(t.m.runNext())
        assertEquals(DownloadStatus.DONE, t.row("2").status)
        assertEquals(DownloadStatus.QUEUED to 0, t.row("1").let { it.status to it.attempts })
        assertFalse(t.m.pending().first())
        // why: a second closing of device sync is no reason to try it again
        t.m.holdRelayed()
        assertFalse(t.m.runNext())
    }

    @Test fun onReturnARowGoesOnOnlyOnceItsOwnDeviceRelays() = runTest {
        val peers = FakePeers(emptyList())
        val t = Env(peers = peers)
        t.lib.prefs.set(relayRoutePref("ext"), RelayRoute.Through("desktop"))
        t.lib.prefs.set(relayRoutePref("other"), RelayRoute.Through("laptop"))
        t.m.holdRelayed()
        t.m.download(item("1"))
        t.now++
        t.m.download(item("2").copy(source = "other"))
        t.m.goOnWhereRelayed()
        assertFalse(t.m.runNext())
        peers.relaying = listOf("laptop")
        t.m.goOnWhereRelayed()
        assertTrue(t.m.runNext())
        // why: the fake device carries no traffic, so what says that it was tried is the attempt
        assertEquals(1, t.dao.get("other", "2")?.attempts)
        assertFalse(t.m.runNext())
        assertEquals(DownloadStatus.QUEUED to 0, t.row("1").let { it.status to it.attempts })
        peers.relaying = listOf("laptop", "desktop")
        t.m.goOnWhereRelayed()
        assertTrue(t.m.runNext())
    }

    @Test fun aDeviceThatRelaysAfterTheReturnStartsTheRowsThatWaitedForIt() = runTest {
        val peers = FakePeers(emptyList())
        val reached = CompletableDeferred<Unit>()
        val scope = threads.scope()
        val t = Env(scope = scope, peers = peers, resolve = {
            reached.complete(Unit)
            awaitCancellation()
        })
        t.lib.prefs.set(relayRoutePref("ext"), RelayRoute.Through("peer-1"))
        t.m.start(relayed = false)
        t.m.download(item("1"))
        t.m.goOnWhereRelayed()
        assertFalse(t.m.pending().first())
        peers.relaying = listOf("peer-1")
        t.m.goOnWhereRelayed()
        threads.run { withTimeout(10_000) { reached.await() } }
        scope.cancel()
    }

    // why: a device of its own is there, so a row that is blocked again would else start over at once, with no end
    @Test fun aRowBlockedWithItsDeviceThereLosesAnAttempt() = runTest {
        val peers = FakePeers(emptyList())
        val t = Env(peers = peers, resolve = { throw IOException("HTTP 403") })
        t.lib.prefs.set(SyncOnPref, true)
        t.m.download(item("1"))
        t.m.holdRelayed()
        t.m.goOnWhereRelayed()
        assertTrue(t.m.runNext())
        assertEquals(0, t.row("1").attempts)
        assertFalse(t.m.runNext())
        peers.relaying = listOf("peer-1")
        t.m.goOnWhereRelayed()
        assertTrue(t.m.runNext())
        assertEquals(1, t.row("1").attempts)
    }

    @Test fun aBlockedRowThatNoDeviceCanHelpFailsAndTheNextOneRuns() = runTest {
        suspend fun check(what: String, source: String = "ext", setUp: suspend (Env) -> Unit) {
            val t = Env(peers = FakePeers(emptyList()), resolve = { if (it.itemId == "1") throw IOException("HTTP 403") else Detail(Item("x", ContentType.VIDEO, "T", "u")) to Streams(listOf(prog("https://m/v.mp4"))) })
            t.lib.prefs.set(SyncOnPref, true)
            setUp(t)
            t.m.download(item("1").copy(source = source))
            t.now++
            t.m.download(item("2").copy(source = source))
            t.m.holdRelayed()
            assertTrue(t.m.runNext(), what)
            assertEquals(1, t.dao.get(source, "1")?.attempts, what)
            assertTrue(t.m.runNext(), what)
            assertEquals(DownloadStatus.DONE, t.dao.get(source, "2")?.status, what)
        }
        check("the route is off") { it.lib.prefs.set(relayRoutePref("ext"), RelayRoute.Off) }
        check("sync is off") { it.lib.prefs.set(SyncOnPref, false) }
        check("the tunnel is on") { it.lib.prefs.set(TunnelOnPref, true) }
        check("a podcast", RSS_SOURCE) {}
    }

    @Test fun aQueueStartedWithoutRelaysStartsOnlyWhatNeedsNone() = runTest {
        val scope = threads.scope()
        val t = Env(scope = scope, peers = FakePeers(emptyList()))
        t.lib.prefs.set(relayRoutePref("ext"), RelayRoute.Through("peer-1"))
        t.dao.upsert(item("1").toDownloadEntry(DownloadKind.MANUAL, false, null, 1))
        t.dao.upsert(item("2").copy(source = "direct").toDownloadEntry(DownloadKind.MANUAL, false, null, 2))
        t.m.start(relayed = false)
        t.dao.observe().await { rows -> rows.single { it.source == "direct" }.status == DownloadStatus.DONE }
        val r = t.row("1")
        assertEquals(DownloadStatus.QUEUED, r.status)
        assertEquals(0, r.attempts)
        scope.cancel()
    }

    @Test fun pauseAndDeleteStopWhatAnEarlierRunLeftToTheSystem() = runTest {
        val t = Env()
        val system = FakeSystemDownloads().also { t.host.systemDownloads = it }
        t.m.download(item("1"))
        val base = fileBase(t.row("1"))
        t.m.pause("ext", "1")
        assertEquals(listOf(base), system.stoppedBases.value)
        t.m.delete("ext", "1")
        assertEquals(listOf(base, base), system.stoppedBases.value)
    }

    @Test fun aRelayStopsWhatTheSystemFetchesDirectly() = runTest {
        val scope = threads.scope()
        val t = Env(scope = scope)
        val system = FakeSystemDownloads().also { t.host.systemDownloads = it }
        t.dao.upsert(item("1").toDownloadEntry(DownloadKind.MANUAL, false, null, 1).copy(retryAtMillis = t.now + 600_000))
        t.m.start()
        t.lib.prefs.set(relayRoutePref("ext"), RelayRoute.Through("peer"))
        assertEquals(fileBase(t.row("1")), system.stoppedBases.await { it.isNotEmpty() }.first())
        scope.cancel()
    }

    @Test fun pauseResume() = runTest {
        val t = Env()
        t.m.download(item("1"))
        t.m.pause("ext", "1")
        assertEquals(DownloadStatus.PAUSED, t.row("1").status)
        assertFalse(t.m.runNext())
        t.m.resume("ext", "1")
        assertTrue(t.m.runNext())
        assertEquals(DownloadStatus.DONE, t.row("1").status)
    }

    @Test fun wifiOnly() = runTest {
        val t = Env()
        t.host.metered = true
        t.m.archive(item("a"), null, false)
        assertFalse(t.m.runNext())
        t.m.download(item("m"))
        assertTrue(t.m.runNext())
        assertEquals(DownloadStatus.DONE, t.row("m").status)
        assertEquals(DownloadStatus.QUEUED, t.row("a").status)
        assertFalse(t.m.runNext())
        t.lib.prefs.set(ArchiveWifiOnlyPref, false)
        assertTrue(t.m.runNext())
    }

    @Test fun pauseWhileClaimingIsNotLost() = runTest {
        val t = Env()
        t.m.archive(item("1"), null, false)
        t.host.onUnmetered = { kotlinx.coroutines.runBlocking { t.dao.pause("ext", "1") } }
        assertFalse(t.m.runNext())
        assertEquals(DownloadStatus.PAUSED, t.row("1").status)
        assertTrue(t.requests.isEmpty())
    }

    @Test fun pendingIgnoresAnArchiveWaitingForWifi() = runTest {
        val t = Env()
        t.host.metered = true
        t.m.archive(item("a"), null, false)
        assertFalse(t.m.pending().first())
        t.dao.upsert(item("m").toDownloadEntry(DownloadKind.MANUAL, false, null, 1).copy(retryAtMillis = t.now + 60_000))
        assertTrue(t.m.pending().first())
    }

    @Test fun eviction() = runTest {
        val t = Env()
        t.lib.prefs.set(ArchiveCapPref, 100)
        val adir = testFile(t.dir, "a").apply { mkdirs() }
        suspend fun put(id: String, kind: DownloadKind, size: Long, at: Long, pinned: Boolean = false) {
            val f = testFile(adir, "$id.mp4").apply { writeBytes(ByteArray(size.toInt())) }
            t.dao.upsert(item(id).toDownloadEntry(kind, false, null, at).copy(status = DownloadStatus.DONE, path = f.path, sizeBytes = size, completedAtMillis = at, pinned = pinned))
        }
        put("old", DownloadKind.ARCHIVE, 60, 1)
        put("new", DownloadKind.ARCHIVE, 60, 2)
        put("man", DownloadKind.MANUAL, 500, 3)
        put("pin", DownloadKind.ARCHIVE, 500, 4, pinned = true)
        t.m.archive(item("incoming"), null, false)
        assertTrue(t.m.runNext())
        assertNull(t.dao.get("ext", "old"))
        assertFalse(testFile(adir, "old.mp4").exists())
        assertEquals(setOf("new", "man", "pin", "incoming"), t.dao.list().map { it.itemId }.toSet())
        assertTrue(testFile(adir, "new.mp4").exists())
    }

    @Test fun evictsAfterDownload() = runTest {
        val t = Env()
        t.lib.prefs.set(ArchiveCapPref, 100)
        val adir = testFile(t.dir, "a").apply { mkdirs() }
        val f = testFile(adir, "old.mp4").apply { writeBytes(ByteArray(60)) }
        t.dao.upsert(item("old").toDownloadEntry(DownloadKind.ARCHIVE, false, null, 1).copy(status = DownloadStatus.DONE, path = f.path, sizeBytes = 60, completedAtMillis = 1))
        t.bodies["https://m/v.mp4"] = ByteArray(60)
        t.m.archive(item("new"), null, false)
        assertTrue(t.m.runNext())
        assertNull(t.dao.get("ext", "old"))
        assertFalse(f.exists())
        val r = t.row("new")
        assertEquals(DownloadStatus.DONE, r.status)
        assertTrue(testFile(r.path!!).exists())
    }

    @Test fun deleteLeavesOutsideFile() = runTest {
        val t = Env()
        val f = tempFile("outside", ".mp4")
        suspend fun put() = t.dao.upsert(item("1").toDownloadEntry(DownloadKind.ARCHIVE, false, null, 1).copy(status = DownloadStatus.DONE, path = f.path, sizeBytes = 1, subtitlesJson = encodeSubtitles(listOf(Subtitle(f.path, "en")))))
        put()
        t.m.moveTo(t.m.locations()[1])
        assertTrue(f.exists())
        assertEquals(f.path, t.row("1").path)
        t.m.delete("ext", "1")
        assertNull(t.dao.get("ext", "1"))
        assertTrue(f.exists())
    }

    @Test fun pauseDoneIsNoop() = runTest {
        val t = Env()
        t.m.download(item("1"))
        t.m.runNext()
        val path = t.row("1").path
        t.m.pause("ext", "1")
        assertEquals(DownloadStatus.DONE, t.row("1").status)
        t.m.setPinned("ext", "1", true)
        assertTrue(t.row("1").pinned)
        assertEquals(path, t.row("1").path)
    }

    @Test fun archiveRules() = runTest {
        val t = Env()
        t.m.archiveWatched(item("1"), 480, true)
        assertNull(t.dao.get("ext", "1"))
        t.lib.prefs.set(ArchivePref, true)
        t.m.archiveWatched(item("1"), 480, true)
        val r = t.row("1")
        assertEquals(DownloadKind.ARCHIVE, r.kind)
        assertEquals(480, r.height)
        assertTrue(r.audioOnly)
        t.m.archiveWatched(item("live", ContentType.LIVE), 480, false)
        assertNull(t.dao.get("ext", "live"))
        t.m.download(item("1"))
        assertEquals(DownloadKind.MANUAL, t.row("1").kind)
    }

    @Test fun comicsAreDownloadableButNeverArchivedAndSeriesCardsAreNeither() = runTest {
        val t = Env()
        t.lib.prefs.set(ArchivePref, true)
        val comic = item("c", ContentType.COMIC)
        t.m.archive(comic, 480, false)
        assertNull(t.dao.get("ext", "c"))
        t.m.download(comic)
        assertEquals(DownloadKind.MANUAL, t.row("c").kind)
        assertEquals(ContentType.COMIC, t.row("c").type)
        val series = item("s").copy(kind = ItemKind.SERIES)
        t.m.download(series)
        t.m.archive(series, 480, false)
        assertNull(t.dao.get("ext", "s"))
        assertNull(t.lib.streams.archivePlan(comic, 480, false))
    }

    @Test fun alwaysArchive() = runTest {
        val t = Env()
        t.lib.db.subscriptions().upsert(Subscription("ext", "c", "C", alwaysArchiveSinceMillis = 1000))
        fun f(id: String, at: Long) = FeedItem("ext", id, "c", "C", ContentType.VIDEO, "T$id", "u$id", publishedAtMillis = at)
        t.lib.db.feed().upsertAll(listOf(f("new", 2000), f("old", 500)))
        t.m.queueAlwaysArchive(t.lib.db.feed().observe().first())
        val rows = t.dao.list()
        assertEquals(listOf("new"), rows.map { it.itemId })
        assertEquals(DownloadKind.ARCHIVE, rows.single().kind)
    }

    @Test fun alwaysArchiveSkipsRemovedItems() = runTest {
        val t = Env()
        t.lib.db.subscriptions().upsert(Subscription("ext", "c", "C", alwaysArchiveSinceMillis = 1000))
        t.lib.db.feed().upsertAll(listOf(FeedItem("ext", "new", "c", "C", ContentType.VIDEO, "T", "u", publishedAtMillis = 2000)))
        val feed = t.lib.db.feed().observe().first()
        t.m.queueAlwaysArchive(feed)
        t.m.delete("ext", "new")
        t.m.queueAlwaysArchive(feed)
        assertEquals(emptyList(), t.dao.list())
        t.m.download(item("new"))
        assertEquals(DownloadKind.MANUAL, t.row("new").kind)
    }

    @Test fun removedItemStaysOutOfTheArchiveUntilRestored() = runTest {
        val t = Env()
        t.lib.prefs.set(ArchivePref, true)
        t.m.archiveWatched(item("1"), 480, false)
        t.m.delete("ext", "1")
        val removed = t.lib.prefs.prefValue(RemovedDownloadsPref).single()
        assertEquals(RemovedDownload("ext", "1", "Title 1", null, removed.removedAtMillis), removed)
        t.m.archiveWatched(item("1"), 480, false)
        assertEquals(emptyList(), t.dao.list())
        t.lib.prefs.restoreRemovedDownload(removed.key)
        t.m.archiveWatched(item("1"), 480, false)
        assertEquals(DownloadKind.ARCHIVE, t.row("1").kind)
    }

    // why: the list of removed ones goes through the content gate, and the row that knew the rating is gone
    @Test fun aRemovedItemKeepsItsRating() = runTest {
        val t = Env()
        t.m.download(item("1").copy(contentRating = ContentRating.EROTICA))
        t.m.delete("ext", "1")
        assertEquals(ContentRating.EROTICA, t.lib.prefs.prefValue(RemovedDownloadsPref).single().contentRating)
    }

    @Test fun archiveRulesSkipAndShapeArchivesButNotManualDownloads() = runTest {
        val t = Env()
        t.lib.prefs.set(ArchivePref, true)
        t.lib.prefs.set(ArchiveRulesPref, listOf(ArchiveRule(source = "ext", type = ContentType.PODCAST), ArchiveRule(action = ArchiveAction.AUDIO_ONLY)))
        t.m.archiveWatched(item("p", ContentType.PODCAST), 480, false)
        t.m.archiveWatched(item("v"), 480, false)
        assertEquals(listOf("v"), t.dao.list().map { it.itemId })
        assertTrue(t.row("v").audioOnly)
        t.m.download(item("p", ContentType.PODCAST))
        assertEquals(DownloadKind.MANUAL, t.row("p").kind)
    }

    @Test fun manualDownloadTakesTheItemOffTheRemovedList() = runTest {
        val t = Env()
        t.m.download(item("1"))
        t.m.delete("ext", "1")
        t.m.download(item("1"))
        assertEquals(emptyList(), t.lib.prefs.prefValue(RemovedDownloadsPref))
    }

    @Test fun downloadQueuesAFailedArchiveRowAndAPausedOne() = runTest {
        val t = Env()
        t.dao.upsert(item("1").toDownloadEntry(DownloadKind.ARCHIVE, false, null, 1).copy(status = DownloadStatus.FAILED, attempts = 9, error = "x"))
        t.m.download(item("1"))
        assertEquals(DownloadKind.MANUAL, t.row("1").kind)
        assertEquals(DownloadStatus.QUEUED, t.row("1").status)
        t.m.pause("ext", "1")
        t.m.download(item("1"))
        assertEquals(DownloadStatus.QUEUED, t.row("1").status)
    }

    @Test fun removedListKeepsOnlyTheNewest() = runTest {
        val t = Env()
        t.lib.prefs.set(RemovedDownloadsPref, List(600) { RemovedDownload("old", "$it") })
        t.m.download(item("1"))
        t.m.delete("ext", "1")
        val removed = t.lib.prefs.prefValue(RemovedDownloadsPref)
        assertEquals(500, removed.size)
        assertEquals("ext/1", removed.first().key)
    }

    @Test fun pendingEmitsNothingOnAProgressWrite() = runTest {
        val t = Env()
        t.dao.upsert(item("1").toDownloadEntry(DownloadKind.MANUAL, false, null, 1).copy(status = DownloadStatus.RUNNING))
        t.m.pending().test {
            assertTrue(awaitItem())
            t.dao.setProgress("ext", "1", 1, 2)
            expectNoEvents()
            t.m.delete("ext", "1")
            assertFalse(awaitItem())
        }
    }

    @Test fun deleteAllWritesTheRemovedListOnceNewestFirst() = runTest {
        val t = Env()
        for (id in listOf("1", "2", "3")) t.m.download(item(id))
        t.lib.prefs.set(RemovedDownloadsPref, listOf(RemovedDownload("old", "0")))
        t.lib.prefs.pref(RemovedDownloadsPref).test {
            assertEquals(listOf("old/0"), awaitItem().map { it.key })
            t.now += 10
            t.m.deleteAll(t.dao.list())
            val written = awaitItem()
            assertEquals(setOf("ext/1", "ext/2", "ext/3"), written.take(3).map { it.key }.toSet())
            assertEquals("old/0", written.last().key)
            assertEquals(4, written.size)
            expectNoEvents()
        }
        assertEquals(emptyList(), t.dao.list())
    }

    @Test fun deleteAllKeepsOnlyTheNewestRemovedEntries() = runTest {
        val t = Env()
        t.lib.prefs.set(RemovedDownloadsPref, List(KEPT) { RemovedDownload("old", "$it") })
        for (id in listOf("1", "2", "3")) t.m.download(item(id))
        t.m.deleteAll(t.dao.list())
        val removed = t.lib.prefs.prefValue(RemovedDownloadsPref)
        assertEquals(KEPT, removed.size)
        assertEquals(setOf("ext/1", "ext/2", "ext/3"), removed.take(3).map { it.key }.toSet())
        assertEquals("old/${KEPT - 4}", removed.last().key)
    }

    @Test fun lateProgressDoesNotTouchAFinishedRow() = runTest {
        val t = Env()
        t.m.download(item("1"))
        assertTrue(t.m.runNext())
        val done = t.row("1")
        t.dao.setProgress("ext", "1", 1, 2)
        assertEquals(done, t.row("1"))
    }

    @Test fun removedListReadsTheOldOneKeyPerLineValue() {
        assertEquals(listOf(RemovedDownload("ext", "a/b"), RemovedDownload("rss", "x")), RemovedDownloadsPref.decode("ext/a/b\nrss/x\n"))
    }

    @Test fun alwaysArchiveIgnoredWithoutOptIn() = runTest {
        val t = Env()
        t.lib.db.subscriptions().upsert(Subscription("ext", "c", "C"))
        t.lib.db.feed().upsertAll(listOf(FeedItem("ext", "new", "c", "C", ContentType.VIDEO, "T", "u", publishedAtMillis = 2000)))
        t.m.queueAlwaysArchive(t.lib.db.feed().observe().first())
        assertEquals(emptyList(), t.dao.list())
    }

    @Test fun subtitlesAndCancel() = runTest {
        val t = Env()
        t.streams = Streams(listOf(prog("https://m/v.mp4")), subtitles = listOf(Subtitle("https://m/en.srt", "en"), Subtitle("https://m/de.vtt", "de")))
        t.m.download(item("1"))
        t.m.runNext()
        val r = t.row("1")
        val subs = decodeSubtitles(r.subtitlesJson)
        assertEquals(setOf("en", "de"), subs.map { it.language }.toSet())
        assertTrue(subs.all { testFile(it.url).exists() && it.url.startsWith(testFile(t.dir, "a").path) })
        t.m.delete("ext", "1")
        assertNull(t.dao.get("ext", "1"))
        assertEquals(emptyList(), t.files())
    }

    private suspend fun languagesKept(streams: List<Stream> = listOf(prog("https://m/v.mp4")), originalLanguage: String? = null, set: suspend (PrefStore) -> Unit = {}): Set<String> {
        val t = Env()
        set(t.lib.prefs)
        t.detail = t.detail.copy(item = t.detail.item.copy(originalLanguage = originalLanguage))
        t.streams = Streams(streams, subtitles = listOf("en", "de", "ja", "pt").map { Subtitle("https://m/$it.vtt", it) })
        t.m.download(item("1"))
        t.m.runNext()
        return decodeSubtitles(t.row("1").subtitlesJson).map { it.language }.toSet()
    }

    @Test fun aDownloadKeepsTheLanguagesIReadAndTheOriginalAudios() = runTest {
        val japanese = listOf(prog("https://m/v.mp4"), Stream("https://m/a.m4a", StreamKind.AUDIO_ONLY, language = "ja", original = true))
        assertEquals(setOf("pt", "ja"), languagesKept(japanese) { it.set(KeptLanguagesPref, "pt") })
    }

    @Test fun theWorksOriginalLanguageCountsWhenNoAudioSaysIt() = runTest {
        assertEquals(setOf("de", "ja"), languagesKept(originalLanguage = "ja"))
    }

    @Test fun theDownloadSettingPicksTheSubtitles() = runTest {
        assertEquals(setOf("en", "de", "ja", "pt"), languagesKept { it.set(DownloadSubtitlesPref, SubtitleKeep.ALL) })
        assertEquals(
            setOf("ja", "pt"),
            languagesKept {
                it.set(DownloadSubtitlesPref, SubtitleKeep.CHOSEN)
                it.set(DownloadSubtitleLanguagesPref, "ja,pt")
            },
        )
    }

    private suspend fun downloadedWith(vararg listed: Subtitle): Env {
        val t = Env()
        t.streams = Streams(listOf(prog("https://m/v.mp4")), subtitles = listed.toList())
        t.m.download(item("1"))
        t.m.runNext()
        return t
    }

    @Test fun aFinishedDownloadFetchesMoreSubtitlesAlone() = runTest {
        val t = downloadedWith(Subtitle("https://m/en.vtt", "en"), Subtitle("https://m/fr.vtt", "fr"), Subtitle("https://m/es.vtt", "es"))
        val found = t.m.subtitles("ext", "1")
        assertEquals(listOf("en"), found.kept.map { it.language })
        assertEquals(listOf("fr", "es"), found.offered.map { it.language })
        assertEquals(1, t.m.addSubtitles("ext", "1", found, found.offered.take(1)))
        val kept = decodeSubtitles(t.row("1").subtitlesJson)
        assertEquals(listOf("en", "fr"), kept.map { it.language })
        assertTrue(kept.all { testFile(it.url).exists() })
        assertEquals(1, t.requests.count { it.first == "https://m/v.mp4" })
    }

    @Test fun aSubtitleAddedInAKeptLanguageHasItsOwnFile() = runTest {
        val t = downloadedWith(Subtitle("https://m/en.vtt", "en"))
        t.streams = t.streams.copy(subtitles = t.streams.subtitles + Subtitle("https://m/sdh.vtt", "en", label = "SDH"))
        val found = t.m.subtitles("ext", "1")
        t.m.addSubtitles("ext", "1", found, found.offered)
        val kept = decodeSubtitles(t.row("1").subtitlesJson)
        assertEquals(2, kept.map { it.url }.toSet().size)
        assertTrue(kept.all { testFile(it.url).exists() })
    }

    @Test fun subtitlesOfADeletedDownloadAreNotKept() = runTest {
        val t = downloadedWith(Subtitle("https://m/en.vtt", "en"), Subtitle("https://m/fr.vtt", "fr"))
        val found = t.m.subtitles("ext", "1")
        t.m.delete("ext", "1")
        assertFails { t.m.addSubtitles("ext", "1", found, found.offered) }
        assertEquals(emptyList(), t.files())
    }

    private suspend fun stored(body: String, sub: Subtitle): Subtitle {
        val t = Env()
        t.bodies[sub.url] = body.encodeToByteArray()
        t.streams = Streams(listOf(prog("https://m/v.mp4")), subtitles = listOf(sub))
        t.m.download(item("1"))
        t.m.runNext()
        assertTrue(t.files().none { it.endsWith(".sub.part") })
        return decodeSubtitles(t.row("1").subtitlesJson).single().also { assertTrue(testFile(it.url).exists()) }
    }

    @Test fun subtitlesConvertedOrKept() = runTest {
        val bcc = stored("""{"body":[{"from":1,"to":2.5,"content":"hi"}]}""", Subtitle("https://m/b.json", "zh", format = "bcc"))
        assertTrue(bcc.url.endsWith(".vtt"))
        assertEquals("vtt", bcc.format)
        assertTrue(testFile(bcc.url).readText().contains("00:00:01.000 --> 00:00:02.500"))
        val ass = stored("[Script Info]\n[Events]\nDialogue: 0,0:00:01.00,0:00:02.00,D,,0,0,0,,Hi\n", Subtitle("https://m/a.ass", "ja"))
        assertTrue(ass.url.endsWith(".ass"))
        assertEquals("ass", ass.format)
        assertTrue(stored("WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n", Subtitle("https://m/v.vtt", "en")).url.endsWith(".vtt"))
        val junk = stored("nothing", Subtitle("https://m/junk.txt", "de"))
        assertTrue(junk.url.endsWith(".txt"))
        assertNull(junk.format)
    }

    @Test fun cancelRemovesPart() = runTest {
        val t = Env()
        t.m.download(item("1"))
        val e = t.row("1")
        val base = fileBase(e)
        val part = testFile(testFile(t.dir, "a").apply { mkdirs() }, "$base.part").apply { writeText("x") }
        t.m.cancel("ext", "1")
        assertNull(t.dao.get("ext", "1"))
        assertFalse(part.exists())
    }

    @Test fun move() = runTest {
        val t = Env()
        t.m.download(item("1"))
        t.m.runNext()
        val old = t.row("1").path!!
        t.m.moveTo(t.m.locations()[1])
        val p = t.row("1").path!!
        assertEquals(testFile(t.dir, "b").path, testFile(p).parent.toString())
        assertTrue(testFile(p).exists())
        assertFalse(testFile(old).exists())
        assertEquals(t.m.locations()[1], t.m.currentLocation())
    }

    @Test fun theFreeSpaceIsThatOfTheFolderTheDownloadsGoTo() = runTest {
        val t = Env()
        t.host.free[testFile(t.dir, "a")] = 10L
        t.host.free[testFile(t.dir, "b")] = 20L
        assertEquals(10L, t.m.freeBytes())
        t.m.moveTo(t.m.locations()[1])
        assertEquals(20L, t.m.freeBytes())
    }

    @Test fun failedMoveStillRequeuesRunningRows() = runTest {
        val t = Env()
        t.m.download(item("1"))
        t.m.runNext()
        t.dao.upsert(item("2").toDownloadEntry(DownloadKind.MANUAL, false, null, 2).copy(status = DownloadStatus.RUNNING))
        val blocked = testFile(t.dir, "b").apply { writeText("not a directory") }
        assertFails { t.m.moveTo(DownloadLocation(blocked.path)) }
        assertEquals(DownloadStatus.QUEUED, t.row("2").status)
        assertEquals(DownloadStatus.DONE, t.row("1").status)
        assertTrue(testFile(t.row("1").path!!).exists())
        assertTrue(t.m.runNext())
    }

    @Test fun aFailedCopyOfALaterRowLeavesEveryRowAndTheChosenFolderWhereTheyWere() = runTest {
        val t = Env()
        val adir = testFile(t.dir, "a").apply { mkdirs() }
        val bdir = testFile(t.dir, "b").apply { mkdirs() }
        val first = testFile(adir, "one.mp4").apply { writeText("1") }
        val second = testFile(adir, "two.mp4").apply { writeText("2") }
        t.dao.upsert(item("1").toDownloadEntry(DownloadKind.MANUAL, false, null, 1).copy(status = DownloadStatus.DONE, path = first.path, sizeBytes = 1))
        t.dao.upsert(item("2").toDownloadEntry(DownloadKind.MANUAL, false, null, 2).copy(status = DownloadStatus.DONE, path = second.path, sizeBytes = 1))
        testFile(testFile(bdir, "two.mp4").apply { mkdirs() }, "keep").writeText("x")
        assertFails { t.m.moveTo(t.m.locations()[1]) }
        assertEquals(first.path, t.row("1").path)
        assertEquals(second.path, t.row("2").path)
        assertTrue(first.exists() && second.exists())
        assertFalse(testFile(bdir, "one.mp4").exists(), "the copy of the first row is rolled back")
        assertEquals(t.m.locations()[0], t.m.currentLocation())
    }

    @Test fun theConditionalWritesRefuseARowThatIsNoLongerRunning() = runTest {
        val t = Env()
        t.dao.upsert(item("1").toDownloadEntry(DownloadKind.MANUAL, false, null, 1).copy(status = DownloadStatus.PAUSED))
        assertEquals(0, t.dao.completeIfRunning("ext", "1", "/p", 5, 9, null, null))
        assertEquals(0, t.dao.completeChapterIfRunning("ext", "1", "/p", 5, 2, 9))
        assertEquals(0, t.dao.requeueIfRunning("ext", "1", 1, 9))
        assertEquals(0, t.dao.failIfRunning("ext", "1", 1, "x"))
        assertEquals(DownloadStatus.PAUSED, t.row("1").status)
        assertNull(t.row("1").path)
    }

    @Test fun theConditionalWritesChangeARunningRow() = runTest {
        val t = Env()
        suspend fun running() = t.dao.upsert(item("1").toDownloadEntry(DownloadKind.MANUAL, false, null, 1).copy(status = DownloadStatus.RUNNING, error = "old"))
        running()
        assertEquals(1, t.dao.completeIfRunning("ext", "1", "/p", 5, 9, "d", "s"))
        t.row("1").let {
            assertEquals(DownloadStatus.DONE, it.status)
            assertEquals("/p", it.path)
            assertEquals(5, it.downloadedBytes)
            assertNull(it.error)
        }
        running()
        assertEquals(1, t.dao.requeueIfRunning("ext", "1", 2, 77))
        assertEquals(DownloadStatus.QUEUED, t.row("1").status)
        assertEquals(77, t.row("1").retryAtMillis)
        running()
        assertEquals(1, t.dao.failIfRunning("ext", "1", 3, "boom"))
        assertEquals("boom", t.row("1").error)
        running()
        assertEquals(1, t.dao.completeChapterIfRunning("ext", "1", "/f", 8, 4, 9))
        assertEquals(4, t.row("1").pagesDone)
        assertEquals(8L, t.row("1").totalBytes)
    }

    @Test fun startRecovers() = runTest {
        val scope = CoroutineScope(threads.dispatcher + SupervisorJob())
        val t = Env(scope = scope)
        t.dao.upsert(item("run").toDownloadEntry(DownloadKind.MANUAL, false, null, 1).copy(status = DownloadStatus.RUNNING))
        t.dao.upsert(item("gone").toDownloadEntry(DownloadKind.MANUAL, false, null, 2).copy(status = DownloadStatus.DONE, path = testFile(t.dir, "nope.mp4").path))
        t.m.start()
        t.m.start()
        t.dao.observe().await { rows -> rows.any { it.itemId == "run" && it.status == DownloadStatus.DONE } && rows.any { it.itemId == "gone" && it.status == DownloadStatus.MISSING } }
        scope.cancel()
    }

    @Test fun watcher() = runTest {
        val t = Env()
        t.lib.prefs.set(ArchivePref, true)
        val engine = FakeEngine()
        val c = PlayerController(t.lib, engine, backgroundScope)
        t.m.watchPlayback(c, backgroundScope) { t.now }
        val rss = PlayItem(RSS_SOURCE, "p", ContentType.PODCAST, "P", "https://x/p.mp3")
        suspend fun listen() {
            c.play(rss)
            runCurrent()
            for (i in 0..30) {
                engine.state.value = EngineState(loaded = true, playing = true, positionMillis = i * 1000L, stats = PlaybackStats(height = 480))
                runCurrent()
                t.now += 1000
            }
        }
        listen()
        t.dao.observe().await { rows -> rows.any { it.source == RSS_SOURCE && it.itemId == "p" } }
        val r = t.dao.get(RSS_SOURCE, "p")!!
        assertEquals(DownloadKind.ARCHIVE, r.kind)
        assertEquals(480, r.height)
        listen()
        delay(200)
        assertEquals(1, t.dao.list().size)
    }
}
