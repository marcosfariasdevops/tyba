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

    /** How many of [feeds] are at most fetched at once, each with [bytes], and what is known to be large after. */
    private suspend fun TestScope.most(before: Set<Int>?, feeds: List<Subscription>, bytes: Int): Pair<Int, Set<Int>> {
        val fetches = FeedFetches(StandardTestDispatcher(testScheduler), before, testTimeSource)
        var running = 0
        var most = 0
        feeds.map { sub ->
            launch {
                fetches.run(sub) {
                    most = maxOf(most, ++running)
                    delay(10)
                    running--
                    fetches.read(sub, bytes)
                }
            }
        }.joinAll()
        return most to fetches.large
    }

    @Test fun feedsKnownToBeLargeOrNeverReadAreFetchedAFewAtOnce() = runTest {
        val feeds = List(60) { Subscription(RSS_SOURCE, "https://h$it/feed", "Feed $it", lastRefreshMillis = 1) }
        val codes = feeds.mapTo(HashSet()) { it.code }
        assertEquals(FEEDS_MOST to emptySet(), most(emptySet(), feeds, bytes = 5))
        assertEquals(UNREAD_AT_ONCE to emptySet(), most(null, feeds, bytes = 5))
        assertEquals(UNREAD_AT_ONCE to emptySet(), most(emptySet(), feeds.map { it.copy(lastRefreshMillis = null) }, bytes = 5))
        assertEquals(LARGE_AT_ONCE to codes, most(codes, feeds, bytes = LARGE_FEED))
        assertEquals(LARGE_AT_ONCE to emptySet(), most(codes, feeds, bytes = 5))
        assertEquals(LARGE_AT_ONCE to codes, most(codes, feeds, bytes = 0), "it says nothing of the size")
        val mixed = feeds.mapIndexed { i, sub -> if (i % 3 == 0) sub.code else 0 }.toSet()
        assertEquals(FEEDS_MOST, most(mixed, feeds, bytes = 0).first, "large feeds that did not change slow no other down")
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
        val hearing = SourceHearing(null, emptySet())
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
        fun enoughAfterOne(before: Silent?, hanging: Set<Int> = emptySet(), answer: Boolean = false, feeds: Boolean = false): Boolean {
            val hearing = SourceHearing(before, hanging, feeds)
            if (answer) hearing.answered(sub("ok"))
            hearing.missed(sub("h"), 1)
            return hearing.enough
        }
        assertTrue(enoughAfterOne(Silent.SOURCE))
        assertFalse(enoughAfterOne(Silent.SOURCE, answer = true), "a source that answers again gets its calls back")
        assertFalse(enoughAfterOne(Silent.UNSURE), "one slow answer after a lost connection costs no round")
        assertTrue(enoughAfterOne(null, setOf("h".hashCode())))
        assertFalse(enoughAfterOne(null, setOf("h".hashCode()), feeds = true), "feeds run side by side")
    }

    @Test fun theOrderGivenHoldsButForThoseThatHang() {
        val subs = listOf(sub("a", 5), sub("b", 9), sub("c", 7), sub("d"), sub("e", 99))
        fun order(before: Silent?, vararg hanging: String) = SourceHearing(before, hanging.mapTo(HashSet()) { it.hashCode() }).order(subs, now = 10).joinToString("") { it.creatorId }
        for (before in listOf(null, Silent.UNSURE, Silent.SOURCE)) {
            assertEquals("abcde", order(before), "$before")
            assertEquals("bdeac", order(before, "c", "a"), "$before: e was asked by a clock that ran ahead")
        }
    }

    @Test fun aChannelHangsFromAMissUntilItAnswers() {
        fun after(missed: List<String>, answered: List<String>): Set<Int> = SourceHearing(null, codes("a", "b")).run {
            missed.forEach { missed(sub(it), 1) }
            answered.forEach { answered(sub(it)) }
            hanging()
        }
        assertEquals(codes("a", "b", "x"), after(listOf("x"), emptyList()))
        assertEquals(codes("a", "b", "x"), after(listOf("a", "x"), listOf("y")))
        assertEquals(codes("b"), after(emptyList(), listOf("a")))
    }

    private fun codes(vararg ids: String): Set<Int> = ids.mapTo(HashSet()) { it.hashCode() }

    private enum class Answer { OK, ERROR, NONE }

    /** What one source has stored between two rounds, by the number of each channel; [ages]: the higher, the later it was asked. */
    private data class Past(val silent: Silent?, val hanging: Set<Int>, val ages: List<Int>)

    private val channels = List(30) { sub("c$it") }
    private val numbers = channels.withIndex().associate { (i, sub) -> sub.code to i }

    /**
     * Runs one round of a source as a round of the app does, with what each channel answers in [answers], null for one that is not due; returns the state after it and who was
     * asked. The channels of one round get ages in the order they were asked, or all the same with [sameTime]; [given] is the order the plan has them in.
     */
    private fun round(past: Past, answers: List<Answer?>, blamed: Boolean, sameTime: Boolean, given: List<Int> = answers.indices.toList()): Pair<Past, List<Int>> {
        val hearing = SourceHearing(past.silent, past.hanging.mapTo(HashSet()) { channels[it].code })
        val asked = ArrayList<Int>()
        val due = given.filter { answers[it] != null }.map { channels[it].copy(lastRefreshMillis = past.ages[it].toLong()) }
        for (sub in hearing.order(due, now = Long.MAX_VALUE)) {
            val i = numbers.getValue(sub.code)
            asked += i
            when (checkNotNull(answers[i])) {
                Answer.OK -> hearing.answered(sub)
                Answer.ERROR -> hearing.refused()
                Answer.NONE -> hearing.missed(sub, 1)
            }
            if (hearing.enough) break
        }
        val ages = past.ages.mapIndexed { i, age -> asked.indexOf(i).let { at -> if (at < 0) age else 100 + if (sameTime) 0 else at } }
        val ranks = ages.distinct().sorted()
        return Past(hearing.silent(blamed && hearing.enough), hearing.hanging().mapTo(HashSet()) { numbers.getValue(it) }, ages.map { ranks.indexOf(it) }) to asked
    }

    private fun <T> choices(of: List<T>, n: Int): List<List<T>> = if (n == 0) listOf(emptyList()) else choices(of, n - 1).flatMap { head -> of.map { head + it } }

    /**
     * The most rounds in a row in which channel [healthy] of [n], which always answers, can go unasked, from any past, with each of the others giving
     * any of [others] in each round and the plan having them in any of [orders].
     */
    private fun mostRoundsUnasked(n: Int, healthy: Int, sameTime: Boolean, others: List<Answer?>, orders: List<List<Int>>): Int {
        val answers = choices(others, n - 1).map { it.take(healthy) + Answer.OK + it.drop(healthy) }
        val rounds = HashMap<Past, Int>()
        fun most(past: Past): Int {
            rounds[past]?.let { known ->
                check(known >= 0) { "channel $healthy of $n is never asked from $past on" }
                return known
            }
            rounds[past] = -1
            return answers.flatMap { a -> orders.flatMap { listOf(round(past, a, blamed = false, sameTime, it), round(past, a, blamed = true, sameTime, it)) } }.distinct()
                .maxOf { (next, asked) -> if (healthy in asked) 0 else 1 + most(next) }
                .also { rounds[past] = it }
        }
        val ages = choices((0 until n).toList(), n).filter { it.toSet().size == if (sameTime) it.max() + 1 else n }
        return choices(listOf(false, true), n).maxOf { hang ->
            val hanging = (0 until n).filterTo(HashSet()) { hang[it] }
            ages.maxOf { age -> listOf(null, Silent.UNSURE, Silent.SOURCE).maxOf { most(Past(it, hanging, age)) } }
        }
    }

    @Test fun aChannelThatAnswersIsAskedWithinAsManyRoundsAsItsSourceHasChannels() {
        for (n in 1..3) {
            // why: what is watched most changes, and so does the order of the plan
            val orders = choices((0 until n).toList(), n).filter { it.toSet().size == n }
            for (sameTime in listOf(false, true)) assertEquals(n - 1, mostRoundsUnasked(n, healthy = 0, sameTime, Answer.entries + null, orders), "of $n channels")
        }
        // why: every pattern of four and five takes a minute, so these keep the order of the plan, and five is only as many as it takes for a round
        // that one channel answers to end before the last
        val given = listOf(0, 1, 2, 3, 4)
        assertEquals(3, (0 until 4).maxOf { mostRoundsUnasked(4, it, sameTime = false, Answer.entries, listOf(given.take(4))) }, "of 4 channels")
        assertEquals(4, mostRoundsUnasked(5, healthy = 4, sameTime = false, listOf(Answer.OK, Answer.NONE), listOf(given)), "of 5 channels")
    }

    @Test fun aRoundAsksInTheOrderOfThePlanAlsoWhenItIsCutShort() {
        val plan = listOf(3, 0, 4, 1, 2)
        val past = Past(null, setOf(0), listOf(4, 3, 2, 1, 0))
        fun asked(vararg hang: Int): List<Int> = round(past, List(5) { if (it in hang) Answer.NONE else Answer.OK }, blamed = false, sameTime = false, plan).second
        assertEquals(listOf(3, 4, 1, 2, 0), asked())
        assertEquals(listOf(3, 4, 1), asked(3, 4, 1))
    }

    @Test fun aRoundWhoseOnlyChannelDueTimedOutLeavesTheOrderOfThePlan() {
        val plan = listOf(3, 0, 4, 1, 2)
        for (blamed in listOf(false, true)) {
            val (past, first) = round(Past(null, emptySet(), listOf(4, 3, 2, 1, 0)), List(5) { if (it == 3) Answer.NONE else null }, blamed, sameTime = false, plan)
            assertEquals(listOf(3), first)
            assertEquals(listOf(0, 4, 1, 2, 3), round(past, List(5) { Answer.OK }, blamed, sameTime = false, plan).second)
        }
    }

    @Test fun aSourceThatAnswersRefreshesEveryHealthyChannelWithinABoundedNumberOfRounds() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            val n = random.nextInt(1, channels.size)
            var past = Past(null, emptySet(), List(n) { 0 })
            fun someThatHang() = (0 until n).filterTo(HashSet()) { random.nextInt(4) == 0 }
            // why: any past, with other channels that hang than later: rounds that answer, that fail, and a source or a connection that is gone
            repeat(random.nextInt(8)) {
                val hanging = someThatHang()
                repeat(random.nextInt(5)) {
                    val kind = random.nextInt(4)
                    val answers = List(n) {
                        when {
                            kind == 0 || it in hanging -> Answer.NONE
                            kind == 1 -> Answer.ERROR
                            kind == 2 -> Answer.entries.random(random)
                            else -> Answer.OK
                        }
                    }
                    past = round(past, answers, random.nextBoolean(), random.nextBoolean()).first
                }
            }
            val hanging = someThatHang()
            val answers = List(n) { if (it in hanging) Answer.NONE else Answer.OK }
            val waiting = (0 until n).toMutableSet().apply { removeAll(hanging) }
            val healthy = waiting.toSet()
            var rounds = 0
            while (waiting.isNotEmpty()) {
                val (next, asked) = round(past, answers, blamed = true, sameTime = false)
                past = next
                waiting -= asked.toSet()
                rounds++
                assertTrue(rounds <= hanging.size + 1, "seed $seed: $waiting not asked after $rounds rounds with ${hanging.size} that hang")
            }
            repeat(2) { past = round(past, answers, blamed = true, sameTime = false).first }
            // why: from then on none that hangs costs a healthy channel a round
            repeat(3) {
                val (next, asked) = round(past, answers, blamed = true, sameTime = false)
                past = next
                assertTrue(asked.containsAll(healthy), "seed $seed")
            }
        }
    }
}
