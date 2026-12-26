package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Silent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SourceSilence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class RefreshLimitsTest {
    /** Fetches that run until the test ends them, the oldest first. */
    private class Fetches(private val scope: TestScope, private val limit: FetchLimit) {
        val running = ArrayDeque<CompletableDeferred<Unit>>()
        var large = false

        fun start(n: Int): List<Job> = List(n) {
            scope.launch {
                limit.run(large = { large }) {
                    val end = CompletableDeferred<Unit>()
                    running += end
                    end.await()
                }
            }
        }.also { scope.runCurrent() }

        fun end(n: Int) {
            repeat(n) { running.removeFirst().complete(Unit) }
            scope.runCurrent()
        }

        fun endAll() {
            while (running.isNotEmpty()) end(1)
        }
    }

    @Test fun quickFetchesLetMoreRunAtOnceUpToTheMost() = runTest {
        val limit = FetchLimit(least = 4, most = 16, TestTimeSource())
        val fetches = Fetches(this, limit)
        fetches.start(100)
        assertEquals(4, fetches.running.size)
        fetches.end(1)
        assertEquals(7, fetches.running.size)
        fetches.end(4)
        assertEquals(16, fetches.running.size)
        fetches.endAll()
        assertEquals(16, limit.allowed)
    }

    @Test fun aFetchOfSomeSecondsLetsOneMoreRun() = runTest {
        val time = TestTimeSource()
        val limit = FetchLimit(least = 4, most = 16, time)
        val fetches = Fetches(this, limit)
        fetches.start(100)
        time += 3.seconds
        fetches.end(4)
        assertEquals(8, fetches.running.size)
        fetches.endAll()
    }

    @Test fun aSlowFetchHalvesTheLimitButNeverUnderTheLeast() = runTest {
        val time = TestTimeSource()
        val limit = FetchLimit(least = 4, most = 16, time)
        val fetches = Fetches(this, limit)
        fetches.start(200)
        fetches.end(4)
        assertEquals(16, fetches.running.size)
        time += 6.seconds
        fetches.end(1)
        assertEquals(8, limit.allowed)
        assertEquals(15, fetches.running.size, "the limit takes no running fetch away")
        fetches.end(8)
        assertEquals(4, limit.allowed)
        assertEquals(7, fetches.running.size)
        fetches.end(7)
        assertEquals(4, fetches.running.size)
        fetches.end(1)
        assertEquals(7, fetches.running.size, "quick again, it grows back")
        fetches.endAll()
    }

    @Test fun largeFeedsStayFewAtOnce() = runTest {
        val fetches = Fetches(this, FetchLimit(least = 4, most = 16, TestTimeSource()))
        fetches.large = true
        fetches.start(20)
        repeat(2) {
            fetches.end(4)
            assertEquals(4, fetches.running.size)
        }
        fetches.endAll()
    }

    /** How many of [feeds] are at most fetched at once, each with [items], and what is known to be large after. */
    private suspend fun TestScope.most(before: Set<Int>?, feeds: List<Subscription>, items: Int): Pair<Int, Set<Int>> {
        val fetches = FeedFetches(StandardTestDispatcher(testScheduler), before)
        var running = 0
        var most = 0
        feeds.map { sub ->
            launch {
                fetches.run(sub) {
                    most = maxOf(most, ++running)
                    delay(10)
                    running--
                    fetches.heard(sub.creatorId, items)
                }
            }
        }.joinAll()
        return most to fetches.large
    }

    @Test fun feedsKnownToBeLargeOrNeverReadAreFetchedAFewAtOnce() = runTest {
        val feeds = List(60) { Subscription(RSS_SOURCE, "https://h$it/feed", "Feed $it", lastRefreshMillis = 1) }
        val codes = feeds.mapTo(HashSet()) { it.creatorId.hashCode() }
        assertEquals(FEEDS_MOST to emptySet(), most(emptySet(), feeds, items = 5))
        assertEquals(UNREAD_AT_ONCE to emptySet(), most(null, feeds, items = 5))
        assertEquals(UNREAD_AT_ONCE to emptySet(), most(emptySet(), feeds.map { it.copy(lastRefreshMillis = null) }, items = 5))
        assertEquals(LARGE_AT_ONCE to codes, most(codes, feeds, items = LARGE_FEED))
        assertEquals(LARGE_AT_ONCE to emptySet(), most(codes, feeds, items = 5))
        assertEquals(LARGE_AT_ONCE to codes, most(codes, feeds, items = 0), "no entries say nothing of the size")
    }

    @Test fun aFetchThatFailsOrIsCancelledGivesItsPlaceBack() = runTest {
        val limit = FetchLimit(least = 1, most = 1, TestTimeSource())
        assertFailsWith<IllegalStateException> { limit.run { error("broken") } }
        val fetches = Fetches(this, limit)
        val (running, waiting) = fetches.start(2)
        waiting.cancel()
        running.cancel()
        runCurrent()
        fetches.running.clear()
        fetches.start(1)
        assertEquals(1, fetches.running.size)
        fetches.end(1)
    }

    @Test fun aSilenceIsTheSourcesWhenACallStartedLaterWasAnswered() {
        val echo = RoundEcho()
        val dead = echo.ask()
        echo.silent("dead", dead)
        assertFalse(echo.onlySilent("dead", dead), "nothing else was asked")
        echo.answered(echo.ask())
        assertTrue(echo.onlySilent("dead", dead))
    }

    @Test fun aSilenceOfTheWholeDeviceIsNoSources() {
        val echo = RoundEcho()
        echo.answered(echo.ask())
        val a = echo.ask()
        val quick = echo.ask()
        val b = echo.ask()
        echo.answered(quick)
        echo.silent("b", b)
        echo.silent("a", a)
        assertFalse(echo.onlySilent("a", a), "b fell silent after the last answer, so the connection may be gone")
        assertFalse(echo.onlySilent("b", b))
        echo.answered(echo.ask())
        assertTrue(echo.onlySilent("a", a))
        assertTrue(echo.onlySilent("b", b))
    }

    @Test fun onlyMissesInARowAreEnough() {
        val hearing = SourceHearing(null)
        assertFalse(hearing.missed(1, again = false))
        assertFalse(hearing.missed(2, again = false))
        hearing.heard()
        assertFalse(hearing.missed(4, again = false))
        assertFalse(hearing.missed(5, again = false))
        assertTrue(hearing.missed(6, again = false))
        assertEquals(4, hearing.silentFrom)
        assertEquals(Silent.CHANNELS, hearing.silent)
    }

    @Test fun oneMissIsEnoughOnlyWhereTheSilenceIsKnown() {
        assertTrue(SourceHearing(Silent.SOURCE).missed(1, again = false))
        assertFalse(SourceHearing(Silent.CHANNELS).missed(1, again = false))
        assertTrue(SourceHearing(Silent.CHANNELS).missed(1, again = true))
        assertFalse(SourceHearing(Silent.UNSURE).missed(1, again = true), "after a lost connection every channel is one that did not answer")
        val back = SourceHearing(Silent.SOURCE)
        back.heard()
        assertFalse(back.missed(2, again = false), "a source that answers again gets its calls back")
        assertTrue(back.missed(3, again = true))
        assertEquals(Silent.SOURCE, SourceHearing(Silent.SOURCE).silent)
        assertEquals(Silent.UNSURE, SourceHearing(null).silent)
    }

    @Test fun silentChannelsGoLastWithTheLongestUnaskedFirst() {
        fun sub(id: String, at: Long?, error: String?) = Subscription("s", id, id, lastRefreshMillis = at, lastError = error)
        val subs = listOf(sub("a", 120, "timeout"), sub("b", 50, null), sub("c", 110, "timeout"), sub("d", null, "timeout"), sub("e", 130, null))
        val order = subs.unansweredLast(mapOf("s" to SourceSilence(100, Silent.CHANNELS)))
        assertEquals(listOf("b", "d", "e", "c", "a"), order.map { it.creatorId })
        assertEquals(subs, subs.unansweredLast(emptyMap()))
    }
}
