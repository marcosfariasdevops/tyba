package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.Handoff
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlin.concurrent.Volatile
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val LENGTH = 600_000L

private const val BUNDLE = """globalThis.extension = { async streams(id) {
  await http.get("https://example.org/" + id);
  return { streams: [{ url: "https://e/" + id, kind: "progressive" }] }; } };"""

/** Play and Pause while the engine still holds the item before the one on screen: during its load and after it failed (docs/player.md, "Start failures and recovery"). */
class PlayWhileLoadingTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private class Fixture(val graph: TestGraph, val engine: FakeEngine, val controller: PlayerController, val server: Server) {
        /** Item "a" plays, and its engine state stays in [engine] while "b" loads. */
        suspend fun playA(ended: Boolean) {
            controller.play(PlayItem(RSS_SOURCE, "a", ContentType.PODCAST, "Ta", "https://x/a"))
            if (ended) engine.state.update { it.copy(ended = true, playing = false, positionMillis = LENGTH, durationMillis = LENGTH) }
        }

        fun assertTheEngineWasLeftAlone() {
            assertEquals(emptyList(), engine.seeks)
            assertFalse(engine.state.value.playing)
            assertEquals(listOf("https://x/a"), engine.loaded.map { it.url })
        }
    }

    /** Answers the streams of "b" once [gate] opens, or fails them while [down]. */
    private class Server {
        val asked = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()

        @Volatile var down = false
    }

    private fun player(block: suspend Fixture.() -> Unit) = runTest {
        val server = Server()
        val graph = testGraph(
            extensionHttp = HttpFetcher { req ->
                server.asked.complete(Unit)
                if (server.down) error("down")
                server.gate.await()
                HttpResponse(req.url, 200, emptyMap(), "")
            },
        )
        val engine = FakeEngine()
        val scope = CoroutineScope(threads.dispatcher + Job())
        try {
            val keys = Keys()
            graph.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            val info = lenientJson.encodeToString(manifest().copy(id = "slow.ext", capabilities = setOf(Capability.STREAMS)))
            graph.db.extensions().upsertInstalled(InstalledExtension("slow.ext", "https://repo.test/index.json", "S", "1.0.0", info, BUNDLE, keys.sign(info.encodeToByteArray(), BUNDLE.encodeToByteArray())))
            threads.run { Fixture(graph, engine, PlayerController(graph, engine, scope), server).block() }
        } finally {
            scope.cancel()
        }
    }

    // why: Room flows and the extension calls run on real time, outside the test scheduler; the timeout only guards a hang
    private suspend fun <T> Flow<T>.await(p: (T) -> Boolean): T = withTimeout(10_000) { first(p) }

    private val b = PlayItem("slow.ext", "b", ContentType.VIDEO, "Tb", "https://e/b")

    private suspend fun Fixture.loadB(open: () -> Unit = { controller.open(b) }) {
        open()
        withTimeout(10_000) { server.asked.await() }
        assertEquals(true, controller.nowPlaying.value?.loading)
    }

    private suspend fun Fixture.finishLoad() {
        server.gate.complete(Unit)
        controller.nowPlaying.await { it?.item?.itemId == "b" && !it.loading && it.error == null }
        assertEquals("https://e/b", engine.loaded.last().url)
    }

    @Test fun playDuringALoadLeavesTheItemBeforeItAloneEndedOrPaused() = listOf(true, false).forEach { ended ->
        player {
            playA(ended)
            loadB()
            controller.togglePlay()
            assertTheEngineWasLeftAlone()
            controller.setPlaying(true)
            assertTheEngineWasLeftAlone()
            finishLoad()
            assertTrue(engine.state.value.playing)
        }
    }

    @Test fun aPauseAskedForDuringTheLoadHoldsOnceTheItemIsReady() = player {
        playA(ended = false)
        loadB()
        controller.setPlaying(false)
        finishLoad()
        assertFalse(engine.state.value.playing)
        controller.togglePlay()
        assertTrue(engine.state.value.playing)
    }

    @Test fun theLastOneAskedForDuringTheLoadHolds() = player {
        playA(ended = false)
        loadB()
        controller.setPlaying(false)
        controller.togglePlay()
        finishLoad()
        assertTrue(engine.state.value.playing)
    }

    @Test fun playDuringTheLoadOfAnItemTakenUpPausedStartsIt() = player {
        loadB { controller.prepare(b) }
        controller.togglePlay()
        finishLoad()
        assertTrue(engine.state.value.playing)
    }

    @Test fun theSleepTimerThatRunsOutDuringTheLoadHolds() = player {
        playA(ended = false)
        loadB()
        controller.sleepTimer.start(0)
        controller.sleepTimer.state.await { it == SleepState.Off }
        finishLoad()
        assertFalse(engine.state.value.playing)
    }

    // why: unconfined, so the request is carried out before its assignment returns; a parameter with the default, because detekt's InjectDispatcher flags Dispatchers.Unconfined used in a body
    private fun atOnce(dispatcher: CoroutineDispatcher = Dispatchers.Unconfined) = CoroutineScope(dispatcher)

    @Test fun anotherDeviceThatStartsPlayingDuringTheLoadPausesIt() = player {
        playA(ended = false)
        loadB()
        val requests = MutableStateFlow(0L)
        val handoff = atOnce().launch { Handoff(graph.deviceSync, graph.watchTogether, graph.prefs, graph.clock, controller, emptyFlow(), requests).run { } }
        requests.subscriptionCount.await { it > 0 }
        requests.value = 1
        finishLoad()
        handoff.cancelAndJoin()
        assertFalse(engine.state.value.playing)
    }

    @Test fun aVideoWhoseWindowGoesDuringItsLoadIsReadyPaused() = player {
        playA(ended = false)
        loadB()
        controller.pauseUnseen()
        finishLoad()
        assertFalse(engine.state.value.playing)
        controller.togglePlay()
        controller.pauseUnseen()
        assertFalse(engine.state.value.playing)
    }

    @Test fun whatOnlySoundsGoesOnWithoutItsWindow() = player {
        playA(ended = false)
        controller.pauseUnseen()
        assertTrue(engine.state.value.playing)
        graph.prefs.set(AudioOnlyPref, true)
        loadB()
        controller.pauseUnseen()
        finishLoad()
        assertTrue(engine.state.value.playing)
    }

    @Test fun aPauseDuringOneLoadDoesNotReachTheNextItem() = player {
        playA(ended = false)
        loadB()
        controller.setPlaying(false)
        controller.play(PlayItem(RSS_SOURCE, "c", ContentType.PODCAST, "Tc", "https://x/c"))
        assertEquals("https://x/c", engine.loaded.last().url)
        assertTrue(engine.state.value.playing)
    }

    @Test fun playOnAFailedItemTriesItAgainAndNotTheItemBeforeIt() = listOf(true, false).forEach { ended ->
        player {
            playA(ended)
            server.down = true
            controller.play(b, startMillis = 5_000)
            assertNotNull(controller.nowPlaying.value?.error)
            controller.setPlaying(false)
            assertTheEngineWasLeftAlone()
            server.down = false
            controller.togglePlay()
            controller.togglePlay()
            finishLoad()
            assertEquals(5_000, engine.loaded.last().startMillis)
            assertEquals(2, engine.loaded.size)
            assertEquals(emptyList(), engine.seeks)
            assertTrue(engine.state.value.playing)
        }
    }

    @Test fun playOnAQueuedItemThatFailsToStartLeavesTheEndedOneAlone() = player {
        server.down = true
        graph.queueRepository.enqueue(b)
        playA(ended = true)
        controller.onEvent(EngineEvent.Ended)
        assertEquals("b", controller.nowPlaying.value?.item?.itemId)
        assertNotNull(controller.nowPlaying.value?.error)
        controller.togglePlay()
        assertTheEngineWasLeftAlone()
    }

    @Test fun playOnAnItemTakenUpPausedThatFailedPlaysIt() = player {
        server.down = true
        controller.prepare(b)
        controller.nowPlaying.await { it?.error != null }
        server.down = false
        controller.togglePlay()
        finishLoad()
        assertTrue(engine.state.value.playing)
    }

    @Test fun playAfterTheStreamStoppedBeforeTheEndOpensTheItemWhereItStopped() = player {
        playA(ended = false)
        engine.state.update { it.copy(ended = true, playing = false, positionMillis = 200_000, durationMillis = LENGTH) }
        controller.onEvent(EngineEvent.Ended)
        assertNotNull(controller.nowPlaying.value?.error)
        controller.togglePlay()
        engine.loadCount.await { it == 2 }
        controller.nowPlaying.await { it?.loading == false && it.error == null }
        assertEquals(emptyList(), engine.seeks)
        assertEquals("https://x/a", engine.loaded.last().url)
        assertEquals(200_000, engine.loaded.last().startMillis)
        assertTrue(engine.state.value.playing)
        assertNull(controller.nowPlaying.value?.error)
    }
}
