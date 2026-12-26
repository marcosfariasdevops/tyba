package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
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

    @AfterTest
    fun closeThreads() = threads.close()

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

    private fun player(block: suspend Fixture.() -> Unit) = runTest {
        val graph = testGraph()
        val engine = FakeEngine()
        val scope = CoroutineScope(threads.dispatcher + Job())
        try {
            threads.run { Fixture(graph, engine, PlayerController(graph, engine, scope)).block() }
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

    @Test fun oneClosedBeforeItIsOpenNeverPlays() = player {
        controller.clip(video("a"))
        controller.closeClip()
        // why: the load answers on real time, and nothing says that it will not come
        val came = withTimeoutOrNull(1_000) { controller.nowPlaying.first { it?.loading == false } }
        assertNull(came)
        assertNull(item)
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
