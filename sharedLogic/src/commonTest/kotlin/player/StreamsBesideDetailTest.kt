package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.PartRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.historyRecordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.FakePeers
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val EXT = "two.ext"

// why: "film" has parts, "ep" is an entry that only its detail names, "work" is a whole work that only its detail names, "song" is music by its category, and "keyed" gives its streams only to a detail that came before; streams() echoes the id, so a test sees what loaded
private const val BUNDLE = """
async function ask(path) {
  const r = await http.get("https://example.org/" + path);
  if (r.status !== 200) throw new Error("HTTP " + r.status);
}
globalThis.extension = {
  async detail(id) {
    await ask("detail/" + id);
    if (id === "keyed") store.set("key", "k");
    const item = { id, type: "video", title: id, url: "https://e/" + id };
    if (id === "ep") item.entry = { seriesId: "s", seriesTitle: "Show" };
    if (id === "work") item.kind = "work";
    return { item, description: "about " + id, category: id === "song" ? "Music" : null, chapters: [{ title: "One", startSeconds: 0 }],
      parts: id === "film" ? [{ id: "p1", title: "A" }, { id: "p2", title: "B" }] : [] };
  },
  async streams(id) {
    if (id === "keyed" && store.get("key") === null) throw new Error("no key");
    await ask("streams/" + id);
    return { streams: [{ url: "https://e/" + id, kind: "progressive", height: 720 }] };
  } };"""

// why: a source on a device that is busy: its engines open slowly and its detail, which asks no server, takes longer still
private const val BUSY_BUNDLE = """
function work(millis) { const start = Date.now(); while (Date.now() - start < millis); }
work(200);
globalThis.extension = {
  detail(id) { work(500); return { item: { id, type: "video", title: id, url: "https://e/" + id }, parts: [{ id: "p1", title: "A" }, { id: "p2", title: "B" }] }; },
  streams(id) { return { streams: [{ url: "https://e/" + id, kind: "progressive", height: 720 }] }; } };"""

// why: a device whose engines take very long to open
private const val SLOW_BUNDLE = "const start = Date.now(); while (Date.now() - start < 1500);$BUNDLE"

/** docs/player.md, "Pipeline": an item's streams are asked for beside its detail, and which items start before the detail is there. */
class StreamsBesideDetailTest {
    private val threads = TestThreads()

    // why: the app's player runs on one thread, the main one
    private val main = TestThreads(threads = 1)

    @AfterTest
    fun closeThreads() {
        threads.close()
        main.close()
    }

    /** Answers "detail/<id>" and "streams/<id>" once their [gate] opens; a path without one is answered at once. */
    private class Server {
        val asked = copyOnWriteList<String>()
        val status = concurrentMap<String, Int>()
        private val gates = concurrentMap<String, CompletableDeferred<Unit>>()

        fun gate(path: String): CompletableDeferred<Unit> = gates.getOrCreate(path) { CompletableDeferred() }

        val fetcher = HttpFetcher { req ->
            val path = req.url.removePrefix("https://example.org/")
            asked += path
            gates[path]?.await()
            HttpResponse(req.url, status[path] ?: 200, emptyMap(), "")
        }
    }

    private inner class Fixture(val graph: TestGraph, val engine: FakeEngine, val controller: PlayerController, val server: Server) {
        val loaded get() = engine.loaded.map { it.url.substringAfterLast('/') }
        val playing get() = assertNotNull(controller.nowPlaying.value)

        fun item(id: String, type: ContentType = ContentType.VIDEO, entry: EntryRef? = null) = PlayItem(EXT, id, type, id, "https://e/$id", entry = entry)

        suspend fun awaitNowPlaying(p: (NowPlaying) -> Boolean): NowPlaying = checkNotNull(controller.nowPlaying.await { it != null && p(it) })

        /** Waits for [path] to be asked for after the first [from] requests. */
        suspend fun awaitAsked(path: String, from: Int = 0) = withTimeout(10_000) { while (path !in server.asked.drop(from)) delay(5) }

        /** Opens [id], whose streams answer and whose detail does not, and checks that it does not start in the time a start alone takes. */
        suspend fun waitsForItsDetail(item: PlayItem) {
            val before = engine.loaded.toList()
            val detail = server.gate("detail/${item.itemId}")
            val asked = server.asked.size
            main.run { controller.open(item) }
            awaitAsked("detail/${item.itemId}", from = asked)
            delay(700)
            assertEquals(before, engine.loaded.toList())
            detail.complete(Unit)
            assertNull(awaitNowPlaying { !it.loading }.error)
        }
    }

    private fun player(peers: FakePeers? = null, bundle: String = BUNDLE, capabilities: Set<Capability> = setOf(Capability.DETAIL, Capability.STREAMS), block: suspend Fixture.() -> Unit) = runTest {
        val server = Server()
        val graph = TestGraph(testDatabase(), extensionHttp = server.fetcher, scope = CoroutineScope(UnconfinedTestDispatcher()), relayPeers = peers)
        val scope = CoroutineScope(main.dispatcher + Job())
        try {
            val keys = Keys()
            graph.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            val info = lenientJson.encodeToString(manifest().copy(id = EXT, capabilities = capabilities))
            graph.db.extensions().upsertInstalled(InstalledExtension(EXT, "https://repo.test/index.json", "T", "1.0.0", info, bundle, keys.sign(info.encodeToByteArray(), bundle.encodeToByteArray())))
            threads.run {
                val engine = FakeEngine()
                val controller = main.run { PlayerController(graph, engine, scope) }
                graph.prefs.prefRows.filterNotNull().first()
                Fixture(graph, engine, controller, server).block()
            }
        } finally {
            scope.cancel()
        }
    }

    // why: Room flows and the extension calls run on real time, outside the test scheduler; the timeout only guards a hang
    private suspend fun <T> Flow<T>.await(p: (T) -> Boolean): T = withTimeout(10_000) { first(p) }

    @Test fun aVideoStartsWithoutItsDetailAndGetsItWithoutALoad() = player {
        graph.history.recordProgress(item("a"), 90_000, 600_000, false)
        val detail = server.gate("detail/a")
        main.run { controller.play(item("a")) }
        assertEquals(listOf("a"), loaded)
        assertEquals(90_000, engine.loaded.single().startMillis)
        assertTrue(engine.state.value.playing)
        assertNull(playing.detail)
        assertFalse(playing.loading)
        detail.complete(Unit)
        val np = awaitNowPlaying { it.detail != null }
        assertEquals(listOf("One"), np.chapters.map { it.title })
        assertEquals("https://e/a", np.streams?.streams?.single()?.url)
        assertEquals(1, engine.loaded.size)
        assertEquals(1, server.asked.count { it == "streams/a" })
    }

    @Test fun aDetailThatIsThereInTimeComesWithTheStart() = player {
        main.run { controller.play(item("a")) }
        assertEquals("about a", playing.detail?.description)
        assertEquals(setOf("detail/a", "streams/a"), server.asked.toSet())
        assertEquals(2, server.asked.size)
    }

    @Test fun aDetailThatFailsLateLeavesTheItemPlaying() = player {
        server.status["detail/a"] = 500
        val detail = server.gate("detail/a")
        main.run { controller.play(item("a")) }
        detail.complete(Unit)
        delay(300)
        assertNull(playing.detail)
        assertNull(playing.error)
        assertTrue(engine.state.value.playing)
        assertEquals(listOf("a"), loaded)
    }

    @Test fun aDetailThatNamesAnEntryLateMakesItOne() = player {
        val detail = server.gate("detail/ep")
        main.run { controller.play(item("ep")) }
        assertNull(playing.entryRef)
        detail.complete(Unit)
        val np = awaitNowPlaying { it.entryRef != null }
        assertEquals("s", np.entryRef?.seriesId)
        assertEquals("s", np.item.entry?.seriesId)
    }

    @Test fun aDetailThatNamesAWholeWorkLateMakesTheItemOne() = player {
        val detail = server.gate("detail/work")
        main.run { controller.play(item("work")) }
        assertEquals(ItemKind.MEDIA, playing.item.kind)
        detail.complete(Unit)
        assertEquals(ItemKind.WORK, awaitNowPlaying { it.detail != null }.item.kind)
    }

    @Test fun aDetailThatComesFirstNamesAWholeWorkToo() = player {
        graph.prefs.set(MusicAudioOnlyPref, true)
        waitsForItsDetail(item("work"))
        assertEquals(ItemKind.WORK, playing.item.kind)
    }

    @Test fun aWholeWorkStaysOneWhenItsDetailDoesNotSaySo() = player {
        main.run { controller.play(item("a").copy(kind = ItemKind.WORK)) }
        assertEquals(ItemKind.WORK, awaitNowPlaying { it.detail != null }.item.kind)
    }

    @Test fun partsThatOnlyALateDetailTellsOfStartAtTheFirst() = player {
        val detail = server.gate("detail/film")
        main.run { controller.play(item("film")) }
        assertEquals(listOf("film"), loaded)
        detail.complete(Unit)
        val np = awaitNowPlaying { it.partIndex != null }
        assertEquals("p1", np.playId)
        assertEquals(listOf("film", "p1"), loaded)
        assertTrue(engine.state.value.playing)
    }

    @Test fun aDetailThatIsSlowOnlyForTheDeviceIsWaitedFor() = player(bundle = BUSY_BUNDLE) {
        main.run { controller.play(item("film")) }
        assertEquals(listOf("p1"), loaded)
    }

    @Test fun aDetailThatHangsHoldsTheItemForTwoSecondsHoweverSlowTheDevice() = player(bundle = SLOW_BUNDLE) {
        server.gate("detail/a")
        main.run { controller.open(item("a")) }
        awaitAsked("streams/a")
        awaitAsked("detail/a")
        // why: a wait of four openings would take 6 s
        withTimeout(4_000) { while (engine.loaded.isEmpty()) delay(5) }
        assertNull(playing.detail)
    }

    @Test fun partsWhoseStreamsAreSlowDoNotLetTheItemStartAlone() = player {
        val part = server.gate("streams/p1")
        main.run { controller.open(item("film")) }
        awaitAsked("streams/p1")
        delay(700)
        assertEquals(emptyList(), engine.loaded)
        part.complete(Unit)
        awaitNowPlaying { !it.loading }
        assertEquals(listOf("p1"), loaded)
    }

    @Test fun anItemPlayedInPartsResumesItsPartAndNeverAsksForItsOwnStreams() = player {
        graph.history.recordPartProgress(item("film"), PartRef("p2", 2, 2, "parts"), 60_000, 600_000)
        waitsForItsDetail(item("film"))
        assertEquals(listOf("p2"), loaded)
        assertEquals(60_000, engine.loaded.single().startMillis)
        assertEquals(1, playing.partIndex)
        assertEquals(listOf("detail/film", "streams/p2"), server.asked.toList())
    }

    @Test fun aSourceThatHadPartsBeforeWaitsForTheDetail() = player {
        graph.history.recordPartProgress(item("other"), PartRef("x", 1, 2, "parts"), 1_000, 600_000)
        waitsForItsDetail(item("film"))
        assertEquals(listOf("p1"), loaded)
    }

    @Test fun aSourceWithoutHistoryStillKnowsThatItHadParts() = player {
        graph.prefs.set(historyRecordPref(EXT), false)
        main.run { controller.play(item("film")) }
        main.run { controller.close() }
        assertFalse(graph.history.playedParts(EXT))
        waitsForItsDetail(item("film"))
        assertEquals(listOf("p1", "p1"), loaded)
    }

    @Test fun aPartWhoseStreamsFailAfterALateDetailIsTheErrorShown() = player {
        server.status["streams/p1"] = 500
        val detail = server.gate("detail/film")
        main.run { controller.play(item("film")) }
        detail.complete(Unit)
        val np = awaitNowPlaying { it.error != null }
        assertTrue("500" in assertNotNull(np.error))
        server.status["streams/p1"] = 200
        main.run { controller.retry() }
        assertEquals("p1", awaitNowPlaying { !it.loading && it.error == null }.playId)
        assertEquals(listOf("film", "p1"), loaded)
    }

    @Test fun aPlayerThatClosesAsThePartsArriveStaysClosed() = player {
        val detail = server.gate("detail/film")
        main.run { controller.play(item("film")) }
        engine.state.update { it.copy(positionMillis = 120_000, durationMillis = 600_000) }
        val written = CompletableDeferred<Unit>()
        coroutineScope {
            // why: with the database held, the close stays in its save while the parts arrive
            val held = CompletableDeferred<Unit>()
            launch {
                graph.db.useWriterConnection { tx ->
                    tx.immediateTransaction {
                        held.complete(Unit)
                        written.await()
                    }
                }
            }
            held.await()
            launch { main.run { controller.close() } }
            delay(200)
            detail.complete(Unit)
            delay(500)
            written.complete(Unit)
        }
        delay(500)
        assertNull(controller.nowPlaying.value)
        assertEquals(listOf("film"), loaded)
    }

    @Test fun previousDoesNotWaitForADetailThatHangs() = player {
        val first = PlayItem(RSS_SOURCE, "p", ContentType.PODCAST, "P", "https://e/p")
        main.run { controller.play(first) }
        server.gate("detail/a")
        main.run { controller.play(item("a")) }
        withTimeout(5_000) { main.run { controller.previous() } }
        assertEquals("p", playing.item.itemId)
        assertEquals(listOf("p", "a", "p"), loaded)
    }

    @Test fun nextGoesOnWithTheQueueWhileTheDetailHangs() = player {
        server.gate("detail/a")
        graph.queueRepository.enqueue(item("b"))
        main.run { controller.play(item("a")) }
        withTimeout(5_000) { main.run { controller.next() } }
        assertEquals("b", playing.item.itemId)
    }

    @Test fun anAlbumWaitsForTheDetail() = player {
        waitsForItsDetail(item("film", ContentType.MUSIC))
        assertEquals(listOf("p1"), loaded)
    }

    @Test fun anEpisodeWaitsForTheDetail() = player {
        waitsForItsDetail(item("a", entry = EntryRef("s", "Show")))
        assertEquals(listOf("a"), loaded)
    }

    @Test fun anAudiobookAsksForNothingBeforeItsDetail() = player {
        waitsForItsDetail(item("film", ContentType.AUDIOBOOK))
        assertEquals(listOf("detail/film", "streams/p1"), server.asked.toList())
    }

    @Test fun withMusicForSoundOnlyTheDetailTellsWhatIsMusic() = player {
        graph.prefs.set(MusicAudioOnlyPref, true)
        waitsForItsDetail(item("song"))
        assertTrue(playing.audioOnly)
    }

    @Test fun aSeriesThatKeepsItsPicksWaitsForTheDetailThatNamesIt() = player {
        graph.prefs.set(seriesSpeedPref(SeriesKey(EXT, "s")), 1.5f)
        graph.prefs.prefRows.await { rows -> rows.orEmpty().keys.any { it.startsWith(seriesChoicesOf(EXT)) } }
        waitsForItsDetail(item("ep"))
        assertEquals("s", playing.entryRef?.seriesId)
        assertEquals(1.5f, engine.state.value.speed)
    }

    @Test fun streamsThatNeedWhatTheDetailStoredAreAskedForAgainAfterIt() = player {
        main.run { controller.play(item("keyed")) }
        assertNull(playing.error)
        assertEquals(listOf("keyed"), loaded)
        assertEquals("about keyed", playing.detail?.description)
    }

    @Test fun aSourceWithAWebViewIsAskedOneCallAtATime() = player(capabilities = setOf(Capability.DETAIL, Capability.STREAMS, Capability.WEBVIEW)) {
        waitsForItsDetail(item("a"))
        assertEquals(listOf("detail/a", "streams/a"), server.asked.toList())
    }

    @Test fun aDownloadAsksForTheDetailFirst() = player {
        val media = graph.streams.resolveMedia(item("film"), forDownload = true)
        assertEquals("https://e/film", media.streams.streams.single().url)
        assertEquals(2, media.detail?.parts?.size)
        assertEquals(listOf("detail/film", "streams/film"), server.asked.toList())
    }

    @Test fun aCallerThatTakesNoLateDetailGetsItWithTheStreams() = player {
        val detail = server.gate("detail/film")
        val r = coroutineScope {
            val media = async { graph.streams.resolveMedia(item("film")) }
            awaitAsked("streams/film")
            detail.complete(Unit)
            media.await()
        }
        assertEquals(0, r.partIndex)
        assertEquals("https://e/p1", r.streams.streams.single().url)
        assertNull(r.later)
    }

    @Test fun aLateDetailNeverReachesTheItemAfter() = player {
        val detail = server.gate("detail/film")
        main.run { controller.play(item("film")) }
        val next = PlayItem(RSS_SOURCE, "p", ContentType.PODCAST, "P", "https://e/p")
        main.run { controller.play(next) }
        detail.complete(Unit)
        delay(300)
        assertEquals("p", playing.item.itemId)
        assertNull(playing.detail)
        assertEquals(listOf("film", "p"), loaded)
        main.run { controller.close() }
        delay(100)
        assertNull(controller.nowPlaying.value)
    }

    @Test fun anotherItemOpenedAsThePartsArriveWins() = player {
        val detail = server.gate("detail/film")
        val streams = server.gate("streams/b")
        main.run { controller.play(item("film")) }
        main.run { controller.open(item("b")) }
        detail.complete(Unit)
        awaitAsked("streams/b")
        streams.complete(Unit)
        awaitNowPlaying { it.item.itemId == "b" && !it.loading }
        delay(300)
        assertEquals(listOf("film", "b"), loaded)
        assertEquals("b", playing.item.itemId)
    }

    @Test fun aBlockedSourceAsksForBothThroughThePeer() = FakePeers().let { peers ->
        player(peers) {
            server.status["detail/a"] = 403
            server.status["streams/a"] = 403
            main.run { controller.play(item("a")) }
            assertNull(playing.error)
            assertEquals("about a", playing.detail?.description)
            assertEquals("peer-1", playing.relay?.deviceId)
            assertEquals(listOf("https://example.org/detail/a", "https://example.org/streams/a"), peers.fetched.toList())
        }
    }

    @Test fun anItemWhosePartsAreBlockedAndWhoseDetailThePeerCannotGetIsAskedForAgain() = FakePeers(failing = setOf("https://example.org/detail/film")).let { peers ->
        player(peers) {
            // why: the parts end the ask for the item's own streams while it still runs, and through the peer nothing tells of parts
            server.gate("streams/film")
            server.status["streams/p1"] = 403
            withTimeout(5_000) { main.run { controller.play(item("film")) } }
            assertFalse(playing.loading)
            assertNull(playing.error)
            assertEquals(listOf("film"), loaded)
            assertEquals("peer-1", playing.relay?.deviceId)
            assertEquals(listOf("https://example.org/detail/film", "https://example.org/streams/film"), peers.fetched.toList())
        }
    }

    @Test fun aSourceThatGivesNoStreamsFailsTheItem() = player {
        server.status["streams/a"] = 500
        main.run { controller.play(item("a")) }
        assertTrue("500" in assertNotNull(playing.error))
        assertEquals(emptyList(), engine.loaded)
        assertFailsWith<Exception> { graph.streams.resolveMedia(item("a")) }
    }
}
