package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.runBlocking
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val DEAD = "@dead"
private const val LIVE = "@live"

private fun timeout() = HttpRequestTimeoutException("https://source.test/creator", 30_000)

/** The avatar sweep over a source that does not answer. */
class AvatarSweepTest {
    private val dead = FakeBuiltInSources(DEAD).apply { avatar = { "https://dead.test/$it" } }
    private val live = FakeBuiltInSources(LIVE).apply { avatar = { "https://live.test/$it" } }

    private suspend fun graph(ofDead: Int, ofLive: Int = 0): TestGraph = testGraph(builtInSources = listOf(dead, live)).also { l ->
        l.db.subscriptions().insertIgnore(channels(DEAD, ofDead) + channels(LIVE, ofLive))
    }

    private fun channels(source: String, n: Int) = List(n) { Subscription(source, "c$it", "Channel $it") }

    private suspend fun TestGraph.of(source: String) = db.subscriptions().list().filter { it.source == source }

    @Test fun aSourceThatDoesNotAnswerIsLeftAfterAFewCalls() = runBlocking<Unit> {
        val l = graph(ofDead = 12, ofLive = 6)
        dead.onCreator = { throw timeout() }
        assertEquals(6, l.feed.fetchMissingAvatars())
        val asked = dead.creatorsAsked.size
        // why: the calls already under way when the third one fails still end
        assertTrue(asked in SILENT_CALLS..<SILENT_CALLS + AVATAR_CONCURRENCY, "asked $asked")
        assertEquals(asked, l.of(DEAD).count { it.lastError != null }, "a channel not asked gets no error")
    }

    @Test fun timeoutsBetweenAnswersDoNotStopASource() = runBlocking<Unit> {
        val l = graph(ofDead = 12)
        val calls = AtomicInt(0)
        dead.onCreator = { if (calls.incrementAndFetch() % 2 == 0) throw timeout() }
        assertEquals(6, l.feed.fetchMissingAvatars())
        assertEquals(12, dead.creatorsAsked.size)
    }

    @Test fun otherFailuresDoNotStopASource() = runBlocking<Unit> {
        val l = graph(ofDead = 12)
        dead.onCreator = { error("500") }
        assertEquals(0, l.feed.fetchMissingAvatars())
        assertEquals(12, dead.creatorsAsked.size)
    }

    @Test fun channelsThatNeverAnswerDoNotKeepTheOthersWithoutAnAvatar() = runBlocking<Unit> {
        val l = graph(ofDead = 12)
        val hang = setOf("c0", "c1", "c2", "c3", "c4")
        dead.onCreator = { if (it in hang) throw timeout() }
        repeat(12) { l.feed.fetchMissingAvatars() }
        assertEquals(hang, l.of(DEAD).filter { it.avatar == null }.mapTo(HashSet()) { it.creatorId })
    }
}
