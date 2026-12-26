package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Silent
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
import kotlinx.coroutines.test.testTimeSource
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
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
        val fetches = FeedFetches(StandardTestDispatcher(testScheduler), before, testTimeSource)
        var running = 0
        var most = 0
        feeds.map { sub ->
            launch {
                fetches.run(sub) {
                    most = maxOf(most, ++running)
                    delay(10)
                    running--
                    fetches.heard(sub, items)
                }
            }
        }.joinAll()
        return most to fetches.large
    }

    @Test fun feedsKnownToBeLargeOrNeverReadAreFetchedAFewAtOnce() = runTest {
        val feeds = List(60) { Subscription(RSS_SOURCE, "https://h$it/feed", "Feed $it", lastRefreshMillis = 1) }
        val codes = feeds.mapTo(HashSet()) { it.code }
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

    private fun sub(id: String, at: Long? = null) = Subscription("s", id, id, lastRefreshMillis = at)

    @Test fun onlyMissesInARowAreEnough() {
        val hearing = SourceHearing(null, emptyList())
        for (call in 1..2) hearing.missed(sub("h$call"), call)
        hearing.answered(sub("ok"))
        for (call in 4..5) hearing.missed(sub("h$call"), call)
        assertFalse(hearing.enough)
        hearing.refused()
        for (call in 7..9) {
            assertFalse(hearing.enough)
            hearing.missed(sub("h$call"), call)
        }
        assertTrue(hearing.enough)
        assertEquals(7, hearing.silentFrom)
        assertNull(hearing.silent(blamed = true), "it answered in this round")
    }

    @Test fun oneMissIsEnoughWhereTheSilenceIsKnown() {
        fun enoughAfterOne(before: Silent?, hanging: List<Int> = emptyList(), answer: Boolean = false, feeds: Boolean = false): Boolean {
            val hearing = SourceHearing(before, hanging, feeds)
            if (answer) hearing.answered(sub("ok"))
            hearing.missed(sub("h"), 1)
            return hearing.enough
        }
        assertTrue(enoughAfterOne(Silent.SOURCE))
        assertFalse(enoughAfterOne(Silent.SOURCE, answer = true), "a source that answers again gets its calls back")
        assertFalse(enoughAfterOne(Silent.UNSURE), "one slow answer after a lost connection costs no round")
        assertTrue(enoughAfterOne(null, listOf("h".hashCode())))
        assertFalse(enoughAfterOne(null, listOf("h".hashCode()), feeds = true), "feeds run side by side")
    }

    @Test fun channelsThatHangGoLastInTurnAndASilentSourceIsAskedInTurn() {
        val subs = listOf(sub("a", 5), sub("b", 9), sub("c", 7), sub("d"))
        fun order(before: Silent?, vararg hanging: String) = SourceHearing(before, hanging.map { it.hashCode() }).order(subs).joinToString("") { it.creatorId }
        assertEquals("abcd", order(null))
        assertEquals("bdca", order(null, "c", "a"))
        assertEquals("dacb", order(Silent.UNSURE))
        assertEquals("dcab", order(Silent.SOURCE, "a", "b"))
    }

    @Test fun onlyChannelsThatMissWhileOthersAnswerHang() {
        fun after(hanging: List<String>, missed: List<String>, answered: List<String>): List<Int> = SourceHearing(null, hanging.map { it.hashCode() }).run {
            missed.forEach { missed(sub(it), 1) }
            answered.forEach { answered(sub(it)) }
            hanging()
        }
        fun codes(vararg ids: String) = ids.map { it.hashCode() }
        assertEquals(codes("a", "b"), after(listOf("a", "b"), listOf("x"), emptyList()), "with no answer at all it says nothing of x")
        assertEquals(codes("x", "b", "a"), after(listOf("a", "b"), listOf("a", "x"), listOf("y")), "a new one first, one asked in vain last")
        assertEquals(codes("b"), after(listOf("a", "b"), emptyList(), listOf("a")))
    }

    private enum class Answer { OK, ERROR, NONE }

    /** Rounds of one source as a round runs them, over [channels] of which each gives what [answer] says; the clock is the number of the round. */
    private class Rounds(private val channels: Int) {
        private var subs = List(channels) { Subscription("s", "c$it", "c$it") }
        private var silent: Silent? = null
        private var hanging = emptyList<Int>()
        private var round = 0L

        /** Runs one round and returns the channels it refreshed. */
        fun run(blamed: Boolean, answer: (Int) -> Answer): Set<Int> {
            round++
            val hearing = SourceHearing(silent, hanging)
            val refreshed = HashSet<Int>()
            val asked = HashSet<String>()
            for ((call, sub) in hearing.order(subs).withIndex()) {
                asked += sub.creatorId
                val i = sub.creatorId.drop(1).toInt()
                when (answer(i)) {
                    Answer.OK -> hearing.answered(sub).also { refreshed += i }
                    Answer.ERROR -> hearing.refused()
                    Answer.NONE -> hearing.missed(sub, call)
                }
                if (hearing.enough) break
            }
            silent = hearing.silent(blamed && hearing.enough)
            hanging = hearing.hanging()
            subs = subs.map { if (it.creatorId in asked) it.copy(lastRefreshMillis = round) else it }
            return refreshed
        }
    }

    @Test fun aSourceThatAnswersRefreshesEveryHealthyChannelWithinABoundedNumberOfRounds() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            val channels = random.nextInt(1, 25)
            val hanging = (0 until channels).filter { random.nextInt(4) == 0 }.toSet()
            val healthy = (0 until channels).toSet() - hanging
            val rounds = Rounds(channels)
            // why: any past: rounds that answer, that hang here and there, that fail, and a source or a connection that is gone
            repeat(random.nextInt(30)) {
                val kind = random.nextInt(5)
                rounds.run(blamed = random.nextBoolean()) {
                    when {
                        kind == 0 || it in hanging || (kind == 1 && random.nextInt(3) == 0) -> Answer.NONE
                        kind == 2 -> Answer.ERROR
                        kind == 3 -> Answer.entries.random(random)
                        else -> Answer.OK
                    }
                }
            }
            val refreshed = HashSet<Int>()
            var n = 0
            while (!refreshed.containsAll(healthy)) {
                refreshed += rounds.run(blamed = true) { if (it in hanging) Answer.NONE else Answer.OK }
                n++
                assertTrue(n <= 2 * hanging.size + 1, "seed $seed: ${healthy - refreshed} not refreshed after $n rounds with ${hanging.size} that hang")
            }
            repeat(hanging.size) { rounds.run(blamed = true) { if (it in hanging) Answer.NONE else Answer.OK } }
            // why: once each that hangs was found out, none costs a healthy channel a round
            repeat(3) { assertEquals(healthy, rounds.run(blamed = true) { if (it in hanging) Answer.NONE else Answer.OK }, "seed $seed") }
        }
    }
}
