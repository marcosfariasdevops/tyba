package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Answers "frame@<millis>", or null for the times in [missing]; with [gated], each grab waits until [release] is called. */
private class ScriptedGrabber(private val gated: Boolean = false, private val missing: Set<Long> = emptySet()) : FrameGrabber<String> {
    val asked = mutableListOf<Long>()
    private var gate = CompletableDeferred<Unit>()

    override suspend fun grab(millis: Long): String? {
        asked += millis
        if (gated) {
            gate.await()
            gate = CompletableDeferred()
        }
        return if (millis in missing) null else "frame@$millis"
    }

    fun release() {
        gate.complete(Unit)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SeekPreviewTest {
    private fun TestScope.started(preview: SeekPreview<String>) = preview.also {
        backgroundScope.launch { it.run() }
        runCurrent()
    }

    @Test fun bufferedMeansBetweenTheSeekableStartAndTheBufferedEnd() {
        assertTrue(bufferedAt(5_000, 0, 5_000))
        assertTrue(bufferedAt(0, 0, 5_000))
        assertFalse(bufferedAt(5_001, 0, 5_000))
        assertFalse(bufferedAt(999, 1_000, 5_000))
    }

    @Test fun aBufferedTimeShowsItsFrameRoundedToTheStep() = runTest {
        val grabber = ScriptedGrabber()
        val preview = started(SeekPreview(grabber))
        preview.show(12_345, 0, 60_000)
        runCurrent()
        assertEquals("frame@12000", preview.frame.value)
        assertEquals(listOf(12_000L), grabber.asked)
    }

    @Test fun anUnbufferedTimeShowsNoFrameAndAsksForNone() = runTest {
        val grabber = ScriptedGrabber()
        val preview = started(SeekPreview(grabber))
        preview.show(10_000, 0, 60_000)
        runCurrent()
        preview.show(90_000, 0, 60_000)
        runCurrent()
        assertNull(preview.frame.value)
        assertEquals(listOf(10_000L), grabber.asked)
    }

    @Test fun aFrameSeenBeforeComesFromMemory() = runTest {
        val grabber = ScriptedGrabber()
        val preview = started(SeekPreview(grabber))
        preview.show(10_000, 0, 60_000)
        advanceTimeBy(1_000)
        preview.show(20_000, 0, 60_000)
        advanceTimeBy(1_000)
        preview.show(10_500, 0, 60_000)
        assertEquals("frame@10000", preview.frame.value)
        advanceTimeBy(1_000)
        assertEquals(listOf(10_000L, 20_000L), grabber.asked)
    }

    @Test fun onlyTheMostRecentFramesAreKept() {
        val recent = RecentFrames<String>(2)
        recent[1] = "a"
        recent[2] = "b"
        recent[1]
        recent[3] = "c"
        assertEquals(listOf(1L, 3L), recent.keys)
        assertNull(recent[2])
    }

    @Test fun aDragDuringAGrabAsksOnlyForWhereItStopped() = runTest {
        val grabber = ScriptedGrabber(gated = true)
        val preview = started(SeekPreview(grabber))
        preview.show(1_000, 0, 600_000)
        runCurrent()
        for (ms in 2_000L..60_000L step 1_000) preview.show(ms, 0, 600_000)
        grabber.release()
        runCurrent()
        assertEquals("frame@1000", preview.frame.value, "the last frame stays while the next one loads")
        advanceTimeBy(100)
        grabber.release()
        runCurrent()
        assertEquals(listOf(1_000L, 60_000L), grabber.asked)
        assertEquals("frame@60000", preview.frame.value)
    }

    @Test fun grabsAreSpacedByTheGap() = runTest {
        val grabber = ScriptedGrabber()
        val preview = started(SeekPreview(grabber, gapMillis = 100))
        preview.show(1_000, 0, 600_000)
        runCurrent()
        preview.show(2_000, 0, 600_000)
        advanceTimeBy(50)
        assertEquals(listOf(1_000L), grabber.asked)
        advanceTimeBy(60)
        assertEquals(listOf(1_000L, 2_000L), grabber.asked)
    }

    @Test fun hidingDropsTheFrameAndALateGrabDoesNotBringItBack() = runTest {
        val grabber = ScriptedGrabber(gated = true)
        val preview = started(SeekPreview(grabber))
        preview.show(5_000, 0, 60_000)
        runCurrent()
        preview.hide()
        grabber.release()
        runCurrent()
        assertNull(preview.frame.value)
    }

    @Test fun noFrameWhereTheEngineNoLongerHoldsTheData() = runTest {
        val grabber = ScriptedGrabber(missing = setOf(3_000))
        val preview = started(SeekPreview(grabber))
        preview.show(1_000, 0, 60_000)
        advanceTimeBy(1_000)
        preview.show(3_000, 0, 60_000)
        advanceTimeBy(1_000)
        assertNull(preview.frame.value)
    }
}
