package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RateLimitTest {
    private fun TestScope.http(limit: RateLimit, statuses: MutableList<Int>, starts: MutableList<Long>, headers: Map<String, String> = emptyMap()) = RateLimitedHttp(
        { req ->
            starts += currentTime
            HttpResponse(req.url, statuses.removeFirstOrNull() ?: 200, headers, "")
        },
        "ext",
        limit,
        Pacers { currentTime },
    )

    @Test fun parsesStoredText() {
        assertEquals(RateLimit.Auto, RateLimit.parse(null))
        assertEquals(RateLimit.Off, RateLimit.parse("off"))
        assertEquals(RateLimit.Fixed(30), RateLimit.parse("30"))
        assertEquals(RateLimit.Auto, RateLimit.parse("-1"))
    }

    @Test fun fixedSpacesCallsToOneHost() = runTest {
        val starts = mutableListOf<Long>()
        val h = http(RateLimit.Fixed(60), mutableListOf(), starts)
        repeat(3) { launch { h.fetchWithoutRedirects(HttpRequest("https://a.example/")) } }
        testScheduler.advanceUntilIdle()
        assertEquals(listOf(0L, 1000L, 2000L), starts)
    }

    @Test fun autoRetriesAfterRetryAfterThenKeepsTheSlowerPace() = runTest {
        val starts = mutableListOf<Long>()
        val h = http(RateLimit.Auto, mutableListOf(429), starts, mapOf("retry-after" to "2"))
        assertEquals(200, h.fetchWithoutRedirects(HttpRequest("https://a.example/")).status)
        h.fetchWithoutRedirects(HttpRequest("https://a.example/"))
        assertEquals(listOf(0L, 2000L, 4000L), starts)
    }

    @Test fun autoSpeedsBackUpAfterSuccesses() = runTest {
        val starts = mutableListOf<Long>()
        val h = http(RateLimit.Auto, mutableListOf(503), starts)
        repeat(12) { h.fetchWithoutRedirects(HttpRequest("https://a.example/")) }
        val gaps = starts.zipWithNext { a, b -> b - a }
        assertEquals(500L, gaps.first())
        assertEquals(375L, gaps.last())
    }

    @Test fun autoRetriesAGatewayErrorAndKeepsThePace() = runTest {
        val starts = mutableListOf<Long>()
        val h = http(RateLimit.Auto, mutableListOf(502, 504), starts)
        assertEquals(200, h.fetchWithoutRedirects(HttpRequest("https://a.example/")).status)
        h.fetchWithoutRedirects(HttpRequest("https://a.example/"))
        assertEquals(listOf(0L, 1000L, 3000L, 3000L), starts)
    }

    @Test fun autoGivesAGatewayErrorBackAfterTwoRetries() = runTest {
        val starts = mutableListOf<Long>()
        val h = http(RateLimit.Auto, mutableListOf(502, 502, 502), starts)
        assertEquals(502, h.fetchWithoutRedirects(HttpRequest("https://a.example/")).status)
        assertEquals(3, starts.size)
    }

    // why: every try runs inside the one call timeout, so a gateway that is slow to fail goes back to the script at once
    @Test fun aSlowGatewayErrorIsGivenBackAtOnce() = runTest {
        var calls = 0
        val slow = HttpFetcher {
            calls++
            delay(8_000)
            HttpResponse(it.url, 504, emptyMap(), "")
        }
        val h = RateLimitedHttp(slow, "ext", RateLimit.Auto, Pacers { testScheduler.currentTime })
        assertEquals(504, h.fetchWithoutRedirects(HttpRequest("https://a.example/")).status)
        assertEquals(1, calls)
        assertEquals(8_000, testScheduler.currentTime)
    }

    @Test fun aGatewayErrorIsNotRetriedForAPostOrAFixedPace() = runTest {
        val starts = mutableListOf<Long>()
        assertEquals(502, http(RateLimit.Auto, mutableListOf(502), starts).fetchWithoutRedirects(HttpRequest("https://a.example/", method = "POST")).status)
        assertEquals(504, http(RateLimit.Fixed(60), mutableListOf(504), starts).fetchWithoutRedirects(HttpRequest("https://a.example/")).status)
        assertEquals(2, starts.size)
    }

    @Test fun autoDoesNotRetryAPost() = runTest {
        val starts = mutableListOf<Long>()
        val h = http(RateLimit.Auto, mutableListOf(429), starts, mapOf("retry-after" to "2"))
        assertEquals(429, h.fetchWithoutRedirects(HttpRequest("https://a.example/", method = "POST")).status)
        assertEquals(1, starts.size)
        h.fetchWithoutRedirects(HttpRequest("https://a.example/"))
        assertEquals(2000L, starts.last())
    }

    @Test fun autoGivesUpOnLongWaits() = runTest {
        val starts = mutableListOf<Long>()
        val h = http(RateLimit.Auto, mutableListOf(429), starts, mapOf("retry-after" to "120"))
        assertEquals(429, h.fetchWithoutRedirects(HttpRequest("https://a.example/")).status)
        assertEquals(1, starts.size)
    }

    @Test fun offNeverWaits() = runTest {
        val starts = mutableListOf<Long>()
        val h = http(RateLimit.Off, mutableListOf(429, 429), starts)
        repeat(3) { h.fetchWithoutRedirects(HttpRequest("https://a.example/")) }
        assertEquals(listOf(0L, 0L, 0L), starts)
    }

    @Test fun longRetryAfterFailsFast() = runTest {
        val starts = mutableListOf<Long>()
        val h = http(RateLimit.Auto, mutableListOf(429), starts, mapOf("retry-after" to "3600"))
        assertEquals(429, h.fetchWithoutRedirects(HttpRequest("https://a.example/")).status)
        val e = assertFailsWith<ExtensionRejected> { h.fetchWithoutRedirects(HttpRequest("https://a.example/")) }
        assertTrue("a.example" in e.message.orEmpty() && "60 min" in e.message.orEmpty())
        assertEquals(1, starts.size)
        assertEquals(0L, currentTime)
    }

    @Test fun hugeRetryAfterDoesNotOverflowIntoNoWait() = runTest {
        val starts = mutableListOf<Long>()
        val h = http(RateLimit.Auto, mutableListOf(429), starts, mapOf("retry-after" to "9223372036854775807"))
        assertEquals(429, h.fetchWithoutRedirects(HttpRequest("https://a.example/")).status)
        assertFailsWith<ExtensionRejected> { h.fetchWithoutRedirects(HttpRequest("https://a.example/")) }
        assertEquals(1, starts.size)
    }

    @Test fun fixedRejectsACallThatWouldWaitPastTheTimeout() = runTest {
        val starts = mutableListOf<Long>()
        val h = http(RateLimit.Fixed(1), mutableListOf(), starts)
        h.fetchWithoutRedirects(HttpRequest("https://a.example/"))
        assertFailsWith<ExtensionRejected> { h.fetchWithoutRedirects(HttpRequest("https://a.example/")) }
        assertEquals(listOf(0L), starts)
    }

    @Test fun countsCallsAndRefusalsPerExtensionUntilDrained() = runTest {
        val pacers = Pacers { currentTime }
        val statuses = mutableListOf(429, 200, 503)
        val h = RateLimitedHttp({ req -> HttpResponse(req.url, statuses.removeFirstOrNull() ?: 200, emptyMap(), "") }, "ext", RateLimit.Off, pacers)
        repeat(4) { h.fetchWithoutRedirects(HttpRequest("https://a.example/")) }
        assertEquals(CallCount(4, 2), pacers.drain("ext").copy(addresses = emptyMap()))
        assertEquals(CallCount(), pacers.drain("ext"))
        assertEquals(CallCount(), pacers.drain("other"))
    }

    @Test fun aRelayedRouteKeepsItsOwnPace() = runTest {
        val pacers = Pacers { currentTime }
        var peer: String? = null
        val starts = mutableListOf<Long>()
        val h = RateLimitedHttp({ req ->
            starts += currentTime
            HttpResponse(req.url, if (peer == null) 429 else 200, mapOf("retry-after" to "120"), "")
        }, "ext", RateLimit.Auto, pacers) { peer }
        h.fetchWithoutRedirects(HttpRequest("https://a.example/"))
        peer = "desktop"
        assertEquals(200, h.fetchWithoutRedirects(HttpRequest("https://a.example/")).status)
        assertEquals(listOf(0L, 0L), starts)
        assertEquals(0L, pacers.of("ext", "a.example", "desktop").blockedFor())
    }

    @Test fun blockedForReportsALongServerWait() = runTest {
        val pacers = Pacers { currentTime }
        val h = RateLimitedHttp({ req -> HttpResponse(req.url, 429, mapOf("retry-after" to "120"), "") }, "ext", RateLimit.Auto, pacers)
        assertEquals(0L, pacers.blockedFor("ext"))
        h.fetchWithoutRedirects(HttpRequest("https://a.example/"))
        assertEquals(120_000L, pacers.blockedFor("ext"))
        assertEquals(0L, pacers.blockedFor("other"))
        assertEquals(60_000L, pacers.autoGap("ext"))
    }
}
