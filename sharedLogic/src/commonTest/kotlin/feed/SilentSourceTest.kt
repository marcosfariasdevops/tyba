package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Silent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SourceStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.concurrent.atomics.update
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val A = "@a"
private const val B = "@b"

private fun timeout() = HttpRequestTimeoutException("https://source.test/uploads", 10_000)

/** A refresh round over sources and hosts that do not answer: what it asks, what it stores and what the next round does. */
class SilentSourceTest {
    private var now = 1_000_000L
    private val a = FakeBuiltInSources(A)
    private val b = FakeBuiltInSources(B)

    private suspend fun graph(channelsOfA: Int, channelsOfB: Int): TestGraph = testGraph(clock = { now }, builtInSources = listOf(a, b)).also { l ->
        l.db.subscriptions().insertIgnore(channels(A, channelsOfA) + channels(B, channelsOfB))
    }

    private fun channels(source: String, n: Int) = List(n) { Subscription(source, "c$it", "Channel $it", addedAtMillis = it.toLong()) }

    private suspend fun TestGraph.sub(source: String, i: Int): Subscription = assertNotNull(db.subscriptions().get(source, "c$i"))

    private suspend fun TestGraph.stats(source: String): SourceStats = sourceCalls.sourceStats(source).first()

    private suspend fun TestGraph.nextRound(mode: RefreshMode = RefreshMode.ALL): RefreshResult {
        now += 60_000
        a.uploadsAsked.clear()
        b.uploadsAsked.clear()
        return feed.refresh(mode)
    }

    /** [a] answers nothing, each call for as long as [b], which starts after it, still has channels to answer for. */
    private fun silenceA(channelsOfB: Int) {
        val started = CompletableDeferred<Unit>()
        val rest = CompletableDeferred<Unit>()
        val asked = AtomicInt(0)
        b.onUploads = {
            started.await()
            if (asked.incrementAndFetch() == channelsOfB) rest.complete(Unit)
        }
        a.onUploads = {
            started.complete(Unit)
            rest.await()
            throw timeout()
        }
    }

    @Test fun aSourceThatDoesNotAnswerIsGivenUpForTheRound() = runBlocking<Unit> {
        val l = graph(10, 5)
        silenceA(5)
        val steps = ArrayList<RefreshProgress>()
        val r = l.feed.refresh(RefreshMode.ALL) { steps += it }
        assertEquals(listOf("c0", "c1", "c2"), a.uploadsAsked)
        assertEquals(5, r.refreshed)
        assertEquals(10, r.failed.size)
        assertEquals(RefreshProgress(15, 15), steps.last())
        assertTrue("timeout" in l.sub(A, 0).lastError.orEmpty(), l.sub(A, 0).lastError)
        for (i in 3..9) {
            assertEquals(SOURCE_SILENT, l.sub(A, i).lastError)
            assertNull(l.sub(A, i).lastRefreshMillis, "it was not asked, so it is due as before")
        }
        assertEquals(Silent.SOURCE, l.stats(A).silence?.silent)
        assertNull(l.stats(A).lastFullRefreshMillis)
        assertNull(l.stats(B).silence)
    }

    @Test fun theNextRoundAsksASilentSourceOnceAndAnotherChannelEachTime() = runBlocking<Unit> {
        val l = graph(6, 3)
        silenceA(3)
        l.feed.refresh(RefreshMode.ALL)
        for (channel in listOf("c3", "c4")) {
            silenceA(3)
            assertEquals(6, l.nextRound().failed.size)
            assertEquals(listOf(channel), a.uploadsAsked)
        }
        // why: only the silent source is due in a Smart round now, so nothing tells whether the connection works
        a.onUploads = { throw timeout() }
        assertEquals(1, l.nextRound(RefreshMode.SMART).failed.size)
        assertEquals(listOf("c5"), a.uploadsAsked)
        assertEquals(Silent.SOURCE, l.stats(A).silence?.silent)
        a.onUploads = {}
        val back = l.nextRound(RefreshMode.SMART)
        assertEquals(6, back.refreshed)
        assertEquals(6, a.uploadsAsked.size)
        assertTrue(l.db.subscriptions().list().all { it.lastError == null })
        assertNull(l.stats(A).silence)
        assertNotNull(l.stats(A).lastFullRefreshMillis)
    }

    @Test fun slowAnswersBetweenOthersDoNotStopASource() = runBlocking<Unit> {
        val l = graph(8, 0)
        a.onUploads = { if (it in setOf("c0", "c1", "c3", "c4")) throw timeout() }
        assertEquals(4, l.feed.refresh(RefreshMode.ALL).refreshed)
        assertEquals(8, a.uploadsAsked.size)
        assertEquals(Silent.CHANNELS, l.stats(A).silence?.silent)
    }

    @Test fun channelsThatNeverAnswerAreAskedLastAndOneARound() = runBlocking<Unit> {
        val l = graph(6, 0)
        val dead = setOf("c0", "c1", "c2")
        a.onUploads = { if (it in dead) throw timeout() }
        assertEquals(0, l.feed.refresh(RefreshMode.ALL).refreshed)
        assertNull(l.sub(A, 3).lastError, "with one source alone the connection may be what is gone, so nothing is said of the rest")

        val second = l.nextRound()
        assertEquals(3, second.refreshed, "the channels that answer come first")
        assertEquals(listOf("c3", "c4", "c5", "c0"), a.uploadsAsked)
        assertTrue("timeout" in l.sub(A, 1).lastError.orEmpty(), "the ones not asked keep their own error")

        l.nextRound()
        assertEquals(listOf("c3", "c4", "c5", "c1"), a.uploadsAsked)
        l.nextRound(RefreshMode.SMART)
        assertEquals("c2", a.uploadsAsked.last(), "each gets its turn")
        assertEquals(1, a.uploadsAsked.count { it in dead })
    }

    @Test fun aLostConnectionMarksNoSource() = runBlocking<Unit> {
        val l = graph(8, 8)
        val bothAsked = CompletableDeferred<Unit>()
        val waiting = AtomicInt(0)
        val lose: suspend (String) -> Unit = {
            if (it !in setOf("c0", "c1")) {
                if (waiting.incrementAndFetch() == 2) bothAsked.complete(Unit)
                bothAsked.await()
                throw timeout()
            }
        }
        a.onUploads = lose
        b.onUploads = lose
        val r = l.feed.refresh(RefreshMode.ALL)
        assertEquals(4, r.refreshed)
        assertEquals(6, r.failed.size)
        for (source in listOf(A, B)) {
            for (i in 5..7) assertNull(l.sub(source, i).lastError)
            assertTrue(l.stats(source).silence?.silent != Silent.SOURCE)
        }

        // why: back online, one slow answer at the start must not cost a source its round
        a.onUploads = { if (it == a.uploadsAsked.first()) throw timeout() }
        b.onUploads = {}
        assertEquals(15, l.nextRound().refreshed)
    }

    /** Feeds on hosts of their own ([hosts]) or all on one, whose answers [answer] holds up; [most] is how many ran at once. */
    private class Feeds(answer: suspend () -> Unit) {
        val running = AtomicInt(0)
        val asked = AtomicInt(0)
        val most = AtomicInt(0)
        val http = HttpClient(
            MockEngine {
                asked.incrementAndFetch()
                val n = running.incrementAndFetch()
                most.update { m -> maxOf(m, n) }
                try {
                    answer()
                } finally {
                    running.update { r -> r - 1 }
                }
                respond("<rss><channel><title>T</title></channel></rss>")
            },
        ) { expectSuccess = true }

        fun subs(n: Int, oneHost: Boolean) = List(n) { Subscription(RSS_SOURCE, if (oneHost) "https://h/$it" else "https://h$it/feed", "Feed $it") }
    }

    private suspend fun Feeds.graph(n: Int, oneHost: Boolean): TestGraph = testGraph(http, clock = { now }).also { it.db.subscriptions().insertIgnore(subs(n, oneHost)) }

    @Test fun feedsOfManyHostsRunSideBySideAndThoseOfOneHostStayFew() = runBlocking<Unit> {
        val many = Feeds { delay(10) }
        val l = many.graph(60, oneHost = false)
        assertEquals(60, l.feed.refresh(RefreshMode.ALL).refreshed)
        assertTrue(many.most.load() in FEEDS_LEAST + 1..UNREAD_AT_ONCE, "at once in the first round: ${many.most.load()}")
        assertEquals(60, l.nextRound().refreshed)
        assertTrue(many.most.load() in UNREAD_AT_ONCE + 1..FEEDS_MOST, "at once in the next: ${many.most.load()}")
        val one = Feeds { delay(10) }
        assertEquals(30, one.graph(30, oneHost = true).feed.refresh(RefreshMode.ALL).refreshed)
        assertEquals(FEEDS_PER_HOST, one.most.load())
    }

    @Test fun feedsThatTakeLongAreFetchedAFewAtATime() = runBlocking<Unit> {
        val go = CompletableDeferred<Unit>()
        val feeds = Feeds { go.await() }
        val l = feeds.graph(20, oneHost = false)
        val round = async { l.feed.refresh(RefreshMode.ALL) }
        while (feeds.running.load() < FEEDS_LEAST) delay(5)
        delay(100)
        assertEquals(FEEDS_LEAST, feeds.running.load())
        go.complete(Unit)
        assertEquals(20, round.await().refreshed)
    }

    @Test fun feedsThatAllStaySilentEndTheRoundEarly() = runBlocking<Unit> {
        val feeds = Feeds { throw timeout() }
        val l = feeds.graph(80, oneHost = false)
        val r = l.feed.refresh(RefreshMode.ALL)
        assertTrue(feeds.asked.load() in SILENT_FEEDS..SILENT_FEEDS + FEEDS_MOST, "asked ${feeds.asked.load()}")
        assertEquals(feeds.asked.load(), r.failed.size)
        val subs = l.db.subscriptions().list()
        assertEquals(80 - r.failed.size, subs.count { it.lastError == null && it.lastRefreshMillis == null }, "the rest is as it was")
        assertEquals(Silent.UNSURE, l.stats(RSS_SOURCE).silence?.silent)
        assertNull(l.stats(RSS_SOURCE).lastFullRefreshMillis)
    }
}
