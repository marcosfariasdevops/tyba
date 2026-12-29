package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** docs/player.md, "Start failures and recovery": a playback that waits for data for too long ends in an error. */
class StalledPlaybackTest {
    private val threads = TestThreads()

    // why: the player has one thread, as in the app. On several, a test reads the error it was just told before the line that stops the engine has run, and
    // retries while that line can still stop the retry
    private val player = threads.dispatcher.limitedParallelism(1)

    @AfterTest
    fun closeThreads() = threads.close()

    private fun stalled(block: suspend (PlayerController, FakeEngine) -> Unit) = runTest {
        val engine = FakeEngine()
        val scope = CoroutineScope(player + Job())
        try {
            val graph = testGraph()
            withContext(player) {
                val controller = PlayerController(graph, engine, scope)
                controller.patience.floor = 400
                controller.patience.ceiling = 2_000
                controller.play(PlayItem(RSS_SOURCE, "a", ContentType.PODCAST, "Ta", "https://x/a"))
                block(controller, engine)
            }
        } finally {
            scope.cancel()
        }
    }

    @Test fun aWaitForDataThatGoesNowhereIsAnErrorThatCanBeRetried() = stalled { controller, engine ->
        engine.state.update { it.copy(playing = true, buffering = true, positionMillis = 5_000, durationMillis = 600_000) }
        withTimeout(10_000) { controller.nowPlaying.first { it?.error != null } }
        assertEquals(false, engine.state.value.loaded)
        controller.retry()
        withTimeout(10_000) { controller.nowPlaying.first { it?.error == null && it?.loading == false } }
        assertEquals(listOf(0L, 5_000L), engine.loaded.map { it.startMillis })
    }

    private suspend fun PlayerController.failed() = withTimeout(10_000) { nowPlaying.first { it?.error != null } }

    private fun FakeEngine.waits() = state.update { it.copy(started = false, playing = true, buffering = true) }

    private fun FakeEngine.plays() = state.update { it.copy(started = true, playing = true, buffering = false, positionMillis = it.positionMillis + 1) }

    @Test fun theRetryOfAStallWaitsForAsLongAsAnySourceMay() = stalled { controller, engine ->
        engine.waits()
        controller.failed()
        controller.retry()
        withTimeout(10_000) { controller.nowPlaying.first { it?.error == null && it?.loading == false } }
        engine.waits()
        delay(900)
        assertNull(controller.nowPlaying.value?.error)
    }

    @Test fun aSourceThatWasSlowAndWorkedGetsLongerNextTime() = stalled { controller, engine ->
        engine.waits()
        controller.failed()
        controller.retry()
        withTimeout(10_000) { controller.nowPlaying.first { it?.error == null && it?.loading == false } }
        engine.waits()
        delay(900)
        engine.plays()
        delay(100)
        controller.play(PlayItem(RSS_SOURCE, "b", ContentType.PODCAST, "Tb", "https://x/b"))
        engine.waits()
        delay(900)
        assertNull(controller.nowPlaying.value?.error)
    }

    @Test fun aWaitThatEndsInAnEnginesErrorDoesNotBuyASourceMoreTime() = stalled { controller, engine ->
        engine.state.update { it.copy(playing = true, buffering = true) }
        delay(350)
        engine.state.update { it.copy(buffering = false, playing = false, error = "broke") }
        controller.failed()
        controller.play(PlayItem(RSS_SOURCE, "b", ContentType.PODCAST, "Tb", "https://x/b"))
        engine.waits()
        delay(550)
        assertNotNull(controller.nowPlaying.value?.error)
    }

    @Test fun aWaitInWhichDataArrivesGoesOn() = stalled { controller, engine ->
        repeat(10) { n ->
            engine.state.update { it.copy(playing = true, buffering = true, bufferedMillis = n * 1_000L) }
            delay(100)
        }
        assertNull(controller.nowPlaying.value?.error)
    }

    @Test fun aPausedPlaybackWaitsForAsLongAsItIsPaused() = stalled { controller, engine ->
        engine.state.update { it.copy(playing = false, buffering = true) }
        delay(900)
        assertNull(controller.nowPlaying.value?.error)
    }
}
