package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SHORT = 24_000L
private const val LONG = 600_000L

/** docs/player.md, "Clips in place": an item that a viewer plays between two pictures. */
class ClipTest {
    private val threads = TestThreads()

    // why: the app's player runs on one thread, the main one
    private val main = TestThreads(threads = 1)

    @AfterTest
    fun closeThreads() {
        threads.close()
        main.close()
    }

    private class Fixture(val graph: TestGraph, val engine: FakeEngine, val controller: PlayerController) {
        val item get() = controller.nowPlaying.value?.item?.itemId

        suspend fun clip(id: String, millis: Long = SHORT) {
            controller.clip(video(id))
            ready(id)
            engine.state.update { it.copy(durationMillis = millis, positionMillis = millis / 2) }
        }

        // why: the settings and History answer on real time, outside the test scheduler; the timeout only guards a hang
        suspend fun ready(id: String) = withTimeout(10_000) { controller.nowPlaying.first { it?.item?.itemId == id && !it.loading } }
        suspend fun gone() = withTimeout(10_000) { controller.nowPlaying.first { it == null } }
        suspend fun end() {
            engine.state.update { it.copy(ended = true, playing = false, positionMillis = it.durationMillis ?: 0) }
            controller.onEvent(EngineEvent.Ended)
        }
        suspend fun kept(id: String) = graph.db.history().get(RSS_SOURCE, id)
    }

    private fun player(on: TestThreads = threads, block: suspend Fixture.() -> Unit) = runTest {
        val graph = testGraph()
        val engine = FakeEngine()
        val scope = CoroutineScope(on.dispatcher + Job())
        try {
            on.run { Fixture(graph, engine, PlayerController(graph, engine, scope)).block() }
        } finally {
            scope.cancel()
        }
    }

    @Test fun aShortClipLeavesNothingInHistory() = player {
        clip("a")
        end()
        clip("b")
        controller.closeClip()
        gone()
        assertNull(kept("a"))
        assertNull(kept("b"))
    }

    @Test fun aSecondCloseWhileTheFirstOneSavesKeepsTheWatchTime() = runTest {
        var now = 1_000_000L
        val graph = testGraph(clock = { now })
        val scope = CoroutineScope(main.dispatcher + Job())
        try {
            threads.run {
                val engine = FakeEngine()
                val controller = main.run { PlayerController(graph, engine, scope) }
                val player = Fixture(graph, engine, controller)
                main.run { player.clip("film", LONG) }
                main.run {
                    repeat(28) {
                        controller.onState(engine.state.value)
                        now += 1_000
                    }
                }
                val release = CompletableDeferred<Unit>()
                coroutineScope {
                    // why: with the database held, the first close stays in its save until the second one ends it
                    val held = CompletableDeferred<Unit>()
                    launch {
                        graph.db.useWriterConnection { tx ->
                            tx.immediateTransaction {
                                held.complete(Unit)
                                release.await()
                            }
                        }
                    }
                    held.await()
                    main.run { controller.closeClip() }
                    delay(200)
                    main.run { controller.closeClip() }
                    delay(200)
                    release.complete(Unit)
                }
                player.gone()
                assertEquals(27_000, graph.db.watchSessions().list().single().watchedMillis)
                assertEquals(LONG / 2, player.kept("film")?.positionMillis)
            }
        } finally {
            scope.cancel()
        }
    }

    @Test fun aLongOneKeepsItsPlace() = player {
        clip("film", LONG)
        controller.closeClip()
        gone()
        assertEquals(LONG / 2, kept("film")?.positionMillis)
    }

    @Test fun oneKeptOnGoesOnWhereItIsAndEntersHistory() = player {
        clip("a")
        controller.keepClip()
        assertEquals(false, controller.nowPlaying.value?.clip)
        assertEquals(1, engine.loaded.size)
        assertTrue(engine.state.value.playing)
        controller.close()
        assertEquals(SHORT / 2, kept("a")?.positionMillis)
    }

    @Test fun nothingFollowsAClip() = player {
        graph.queueRepository.enqueue(video("queued"))
        clip("a")
        assertEquals(false to false, engine.navigation)
        end()
        controller.onEvent(EngineEvent.NextRequested)
        assertEquals("a", item)
        assertFalse(engine.state.value.playing)
    }

    @Test fun aLoopLeavesAClipAtItsEnd() = player {
        controller.setLoop(true)
        clip("a")
        end()
        assertFalse(engine.state.value.playing)
    }

    @Test fun closingAClipLeavesWhatElsePlays() = player {
        controller.play(video("a"))
        controller.closeClip()
        assertNotNull(controller.nowPlaying.value)
        assertTrue(engine.state.value.playing)
    }

    // why: on several threads the clip can be open before the close comes, and is then rightly seen
    @Test fun oneClosedBeforeItIsOpenNeverPlays() = player(main) {
        controller.clip(video("a"))
        controller.closeClip()
        neverPlays()
    }

    @Test fun oneClosedWhileItOpensNeverPlays() = player(main) {
        whileItOpens { controller.closeClip() }
        neverPlays()
    }

    @Test fun oneClosedWhileItOpensStaysClosedWhenNextLeadsNowhere() = player(main) {
        whileItOpens {
            controller.closeClip()
            // why: undispatched, it cancels the close before that has run, as a press in the same instant does; its end is waited for with the block's
            launch(start = CoroutineStart.UNDISPATCHED) { controller.next() }
        }
        assertEquals(emptyList(), engine.loaded)
        assertNull(controller.nowPlaying.value)
    }

    /** Runs [act] while a clip is in the middle of its load, and lets the load go on after it. */
    private suspend fun Fixture.whileItOpens(act: CoroutineScope.() -> Unit) {
        coroutineScope {
            // why: with the database held, the clip stays in its load until it is closed
            val held = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            launch {
                graph.db.useWriterConnection { tx ->
                    tx.immediateTransaction {
                        held.complete(Unit)
                        release.await()
                    }
                }
            }
            held.await()
            controller.clip(video("a"))
            withTimeout(10_000) { controller.nowPlaying.first { it?.loading == true } }
            act()
            release.complete(Unit)
        }
    }

    private suspend fun Fixture.neverPlays() {
        // why: the load answers on real time, and nothing says that it will not come
        val came = withTimeoutOrNull(1_000) { controller.nowPlaying.first { it?.loading == false } }
        assertNull(came)
        assertNull(item)
        assertEquals(emptyList(), engine.loaded)
    }

    @Test fun aClipHasItsPictureWhateverThePlayerIsSetTo() = player {
        graph.prefs.set(AudioOnlyPref, true)
        clip("a")
        assertEquals(false, controller.nowPlaying.value?.audioOnly)
    }

    @Test fun previousAfterClipsGoesToWhatPlayedBeforeThem() = player {
        controller.play(video("film"))
        clip("a")
        clip("b")
        controller.play(video("next"))
        controller.previous()
        assertEquals("film", item)
    }
}

private fun video(id: String) = PlayItem(RSS_SOURCE, id, ContentType.VIDEO, "T$id", "https://x/$id.mp4")
