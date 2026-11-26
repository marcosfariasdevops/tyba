package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SleepTimerTest {
    private fun TestScope.setup(): Pair<FakeEngine, SleepTimer> {
        val e = FakeEngine()
        e.load(MediaSource("u", io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind.PROGRESSIVE, title = "t"))
        e.play()
        return e to SleepTimer(e, backgroundScope, { currentTime })
    }

    private suspend fun TestScope.advance(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test fun countsDownAndShowsRemaining() = runTest {
        val (_, t) = setup()
        t.start(5)
        runCurrent()
        assertEquals(SleepState.Counting(300_000), t.state.value)
        advance(60_000)
        assertEquals(SleepState.Counting(240_000), t.state.value)
    }

    @Test fun fadesThenPausesAndRestoresVolume() = runTest {
        val (e, t) = setup()
        e.setVolume(0.8f)
        t.start(5)
        advance(300_000)
        assertEquals(SleepState.Fading, t.state.value)
        advance(5_000)
        assertTrue(e.state.value.playing)
        assertTrue(e.state.value.volume in 0.3f..0.5f, "half way: ${e.state.value.volume}")
        advance(5_000)
        assertFalse(e.state.value.playing)
        assertEquals(0.8f, e.state.value.volume)
        assertEquals(SleepState.Off, t.state.value)
    }

    @Test fun pickingAgainRestartsAndExtendAdds() = runTest {
        val (e, t) = setup()
        t.start(5)
        advance(120_000)
        t.extend(10)
        runCurrent()
        assertEquals(SleepState.Counting(780_000), t.state.value)
        t.start(15)
        runCurrent()
        assertEquals(SleepState.Counting(900_000), t.state.value)
        advance(900_000)
        assertEquals(SleepState.Fading, t.state.value)
        assertTrue(e.state.value.playing)
    }

    @Test fun cancelStopsIt() = runTest {
        val (e, t) = setup()
        t.start(5)
        advance(100_000)
        t.cancel()
        advance(600_000)
        assertEquals(SleepState.Off, t.state.value)
        assertTrue(e.state.value.playing)
    }

    @Test fun cancelInTheFadeBringsTheVolumeBack() = runTest {
        val (e, t) = setup()
        t.start(5)
        advance(305_000)
        assertTrue(e.state.value.volume < 1f)
        t.cancel()
        assertEquals(1f, e.state.value.volume)
        advance(60_000)
        assertTrue(e.state.value.playing)
    }

    @Test fun mutedOrPausedSkipsTheFade() = runTest {
        val (e, t) = setup()
        e.setMuted(true)
        t.start(5)
        advance(300_000)
        assertFalse(e.state.value.playing)
        assertEquals(SleepState.Off, t.state.value)
    }

    @Test fun endOfItemPausesWhenItEnds() = runTest {
        val (e, t) = setup()
        t.endOfItem()
        advance(3_600_000)
        assertEquals(SleepState.EndOfItem, t.state.value)
        assertTrue(t.itemEnded())
        assertFalse(e.state.value.playing)
        assertEquals(SleepState.Off, t.state.value)
        assertFalse(t.itemEnded())
    }

    @Test fun endOfItemReplacesACountdown() = runTest {
        val (e, t) = setup()
        t.start(5)
        t.endOfItem()
        advance(600_000)
        assertTrue(e.state.value.playing)
        assertEquals(SleepState.EndOfItem, t.state.value)
    }
}
