package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramRefusal
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ThumbnailLoadTest {
    private val two = ThumbnailAttempt(listOf("a", "b"))

    @Test fun classifiesHttpCodes() {
        for (c in listOf(404, 410, 400, 403)) assertEquals(LoadFailure.PERMANENT, classify(c, false), "$c")
        for (c in listOf(429, 503)) assertEquals(LoadFailure.REFUSED, classify(c, false), "$c")
        for (c in listOf(500, 502)) assertEquals(LoadFailure.TRANSIENT, classify(c, false), "$c")
        assertEquals(LoadFailure.TRANSIENT, classify(null, false))
        assertEquals(LoadFailure.PERMANENT, classify(null, true))
        assertEquals(LoadFailure.TRANSIENT, classify(null as Throwable?))
        assertEquals(LoadFailure.PERMANENT, classify(IllegalStateException("empty")))
        assertEquals(LoadFailure.TRANSIENT, classify(IOException("offline")))
        assertEquals(LoadFailure.REFUSED, classify(TelegramException(TelegramRefusal.TooMany(null))))
    }

    @Test fun permanentFailureMovesToNextCandidateAndResetsRetries() {
        val next = two.failed(LoadFailure.TRANSIENT).failed(LoadFailure.PERMANENT)
        assertEquals("b", next.url)
        assertEquals(0, next.retries)
        assertNull(next.retryDelay())
        assertFalse(next.exhausted)
        assertTrue(next.failed(LoadFailure.PERMANENT).exhausted)
    }

    @Test fun threeTransientsRetryThenStop() {
        var a = two
        val delays = mutableListOf<Long?>()
        repeat(4) {
            a = a.failed(LoadFailure.TRANSIENT)
            delays += a.retryDelay()
        }
        assertEquals(listOf(2000L, 8000L, 30000L, null), delays)
        assertTrue(a.autoStopped)
        assertEquals("a", a.url)
    }

    @Test fun refusedStopsAtOnce() {
        val a = two.failed(LoadFailure.REFUSED)
        assertNull(a.retryDelay())
        assertTrue(a.autoStopped)
        assertEquals("a", a.url)
    }

    @Test fun tapRestartsExhaustedAndReenablesRetries() {
        val dead = two.failed(LoadFailure.PERMANENT).failed(LoadFailure.PERMANENT)
        assertEquals(two, dead.tapped())
        val stopped = two.failed(LoadFailure.REFUSED).tapped()
        assertFalse(stopped.autoStopped)
        assertEquals("a", stopped.url)
    }
}
