package io.gitlab.marcosfariasdev.tyba.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HoverDwellTest {
    private val dwell = HoverDwell(dwellMillis = 800, graceMillis = 250)

    @Test
    fun opensOnlyAfterTheDwell() {
        assertFalse(dwell.update(card = true, preview = false, now = 0))
        assertEquals(800L, dwell.waitMillis(0))
        assertFalse(dwell.update(true, false, 799))
        assertTrue(dwell.update(true, false, 800))
    }

    @Test
    fun movingOnTheCardRestartsTheDwell() {
        dwell.update(true, false, 0)
        dwell.moved(500)
        assertFalse(dwell.update(true, false, 800))
        assertEquals(500L, dwell.waitMillis(800))
        assertFalse(dwell.update(true, false, 1_299))
        assertTrue(dwell.update(true, false, 1_300))
    }

    @Test
    fun movingOnAnOpenPreviewChangesNothing() {
        dwell.update(true, false, 0)
        dwell.update(true, false, 800)
        dwell.moved(900)
        assertTrue(dwell.update(true, false, 900))
    }

    @Test
    fun leavingBeforeTheDwellStartsOver() {
        dwell.update(true, false, 0)
        dwell.update(false, false, 500)
        assertNull(dwell.waitMillis(500))
        assertFalse(dwell.update(true, false, 600))
        assertFalse(dwell.update(true, false, 1_399))
        assertTrue(dwell.update(true, false, 1_400))
    }

    @Test
    fun movingOntoThePreviewKeepsItOpen() {
        dwell.update(true, false, 0)
        dwell.update(true, false, 800)
        assertTrue(dwell.update(false, true, 900))
        assertTrue(dwell.update(false, true, 5_000))
        assertNull(dwell.waitMillis(5_000))
    }

    @Test
    fun closesAfterTheGraceOffBoth() {
        dwell.update(true, false, 0)
        dwell.update(true, false, 800)
        assertTrue(dwell.update(false, false, 1_000))
        assertEquals(250L, dwell.waitMillis(1_000))
        assertTrue(dwell.update(false, false, 1_249))
        assertFalse(dwell.update(false, false, 1_250))
    }

    @Test
    fun returningWithinTheGraceCancelsTheClose() {
        dwell.update(true, false, 0)
        dwell.update(true, false, 800)
        dwell.update(false, false, 1_000)
        assertTrue(dwell.update(false, true, 1_100))
        assertTrue(dwell.update(false, true, 2_000))
    }

    @Test
    fun dismissedStaysClosedUntilThePointerLeaves() {
        dwell.update(true, false, 0)
        dwell.update(true, false, 800)
        dwell.dismiss()
        assertFalse(dwell.update(true, false, 5_000))
        assertFalse(dwell.update(true, false, 9_000))
        dwell.update(false, false, 9_100)
        dwell.update(true, false, 9_200)
        assertTrue(dwell.update(true, false, 10_000))
    }
}
