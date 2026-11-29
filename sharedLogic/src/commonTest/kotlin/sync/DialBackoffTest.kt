package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DialBackoffTest {
    private var now = 0L
    private val backoff = DialBackoff({ now })

    @Test
    fun aNeverFailedMemberIsDue() {
        assertTrue(backoff.due("a"))
    }

    @Test
    fun aFirstFailureWaitsFifteenSeconds() {
        backoff.failed("a")
        now = 14_999
        assertFalse(backoff.due("a"))
        now = 15_000
        assertTrue(backoff.due("a"))
    }

    @Test
    fun eachFailureDoublesTheWaitUpToFifteenMinutes() {
        for (seconds in listOf(15L, 30, 60, 120, 240, 480, 900, 900)) {
            backoff.failed("a")
            now += seconds * 1000 - 1
            assertFalse(backoff.due("a"), "$seconds s")
            now += 1
            assertTrue(backoff.due("a"), "$seconds s")
        }
    }

    @Test
    fun successForgetsTheFailures() {
        backoff.failed("a")
        backoff.failed("a")
        backoff.succeeded("a")
        assertTrue(backoff.due("a"))
        backoff.failed("a")
        now = 15_000
        assertTrue(backoff.due("a"))
    }

    @Test
    fun resetAllMakesEveryMemberDue() {
        backoff.failed("a")
        backoff.failed("b")
        backoff.resetAll()
        assertTrue(backoff.due("a"))
        assertTrue(backoff.due("b"))
    }

    @Test
    fun nextDueInIsTheSoonestWait() {
        assertNull(backoff.nextDueIn(listOf("a", "b")))
        backoff.failed("a")
        backoff.failed("a")
        backoff.failed("b")
        assertEquals(15_000L, backoff.nextDueIn(listOf("a", "b")))
        now = 15_000
        assertEquals(0L, backoff.nextDueIn(listOf("a", "b")))
    }

    @Test
    fun aByeOrAnErrorRightAfterTheStartIsAFailedDial() {
        assertTrue(sessionFailed(endedWithBye = true, threw = false, lastedMillis = 1_000))
        assertTrue(sessionFailed(endedWithBye = false, threw = true, lastedMillis = 1_000))
    }

    @Test
    fun aLongSessionOrOneThatJustClosedIsNotAFailedDial() {
        assertFalse(sessionFailed(endedWithBye = true, threw = false, lastedMillis = 31_000))
        assertFalse(sessionFailed(endedWithBye = false, threw = false, lastedMillis = 1_000))
    }
}
