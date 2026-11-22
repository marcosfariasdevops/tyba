@file:OptIn(ExperimentalCoroutinesApi::class)

package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.core.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.core.extension.Keys
import io.gitlab.marcosfariasdev.tyba.core.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.core.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.core.extension.manifest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.serialization.encodeToString
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val START = 1_000_000L
private const val SOURCE = "test.ext"
private const val LIMITED_BUNDLE = """globalThis.extension = { async uploads(id) {
    const res = await http.get("https://example.org/u/" + id);
    if (res.status !== 200) throw new Error("refused " + res.status);
    return { items: [] }; } };"""

class RefreshTest {
    private val keys = Keys()

    private fun sourceLibrary(
        scope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined),
        clock: () -> Long = { START },
        pacers: Pacers = Pacers(),
        status: () -> Int,
    ): Library {
        val l = Library(testDatabase(), extensionHttp = HttpFetcher { HttpResponse(it.url, status(), mapOf("retry-after" to "120"), "") }, scope = scope, clock = clock, pacers = pacers)
        val mb = lenientJson.encodeToString(manifest())
        runBlocking {
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            l.db.extensions().upsertInstalled(
                InstalledExtension(SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, LIMITED_BUNDLE, keys.sign(mb.encodeToByteArray(), LIMITED_BUNDLE.encodeToByteArray())),
            )
        }
        return l
    }

    private suspend fun Library.sub(id: String): Subscription = db.subscriptions().list().first { it.creatorId == id }

    @Test fun sourceLimitStopsTheSourceWithoutFailing() = runBlocking<Unit> {
        val l = sourceLibrary { 429 }
        l.db.subscriptions().insertIgnore(listOf(Subscription(SOURCE, "ch1", "One", addedAtMillis = 1), Subscription(SOURCE, "ch2", "Two", addedAtMillis = 2)))
        val r = l.refresh()
        assertTrue(r.failed.isEmpty(), "a source limit is not a failure: ${r.failed}")
        val retryAt = assertNotNull(l.sub("ch1").sourceLimitRetryAt())
        assertTrue(retryAt in START + 60_000..START + 120_000, "retry at $retryAt")
        assertNull(l.sub("ch2").lastRefreshMillis)
        assertTrue(l.subscriptions.failed().first().isEmpty())
        assertEquals(retryAt, l.sourceStats(SOURCE).first().retryAtMillis)
        l.scope.cancel()
    }

    @Test fun aSourceLimitRetriesTheRoundAtItsTime() {
        val scheduler = TestCoroutineScheduler()
        val scope = CoroutineScope(StandardTestDispatcher(scheduler))
        val clock = { START + scheduler.currentTime }
        val calls = AtomicInteger()
        var limited = true
        val l = sourceLibrary(scope, clock, Pacers(clock)) { calls.incrementAndGet(); if (limited) 429 else 200 }
        runBlocking {
            l.db.subscriptions().insertIgnore(listOf(Subscription(SOURCE, "ch1", "One")))
            l.refresh()
            assertEquals(START + 120_000, l.sub("ch1").sourceLimitRetryAt())
        }
        limited = false
        scheduler.advanceTimeBy(119_999)
        scheduler.runCurrent()
        assertEquals(1, calls.get(), "no call before the retry time")
        scheduler.advanceTimeBy(1)
        scheduler.runUntil {
            runBlocking { l.sub("ch1").lastError == null && l.sourceStats(SOURCE).first().retryAtMillis == null } && !l.updates.value.running
        }
        assertEquals(2, calls.get())
        assertEquals(START + 120_000, runBlocking { l.sub("ch1").lastRefreshMillis })
        scope.cancel()
    }

    @Test fun aRetryRoundThatIsLimitedAgainStillFinishes() {
        val scheduler = TestCoroutineScheduler()
        val scope = CoroutineScope(StandardTestDispatcher(scheduler))
        val clock = { START + scheduler.currentTime }
        val l = sourceLibrary(scope, clock, Pacers(clock)) { 429 }
        runBlocking {
            l.db.subscriptions().insertIgnore(listOf(Subscription(SOURCE, "ch1", "One")))
            l.refresh()
            val day = 24 * 60 * 60 * 1000L
            l.db.feed().upsertAll((1..4).map { FeedItem(SOURCE, "i$it", "ch1", "One", ContentType.VIDEO, "T", "u", publishedAtMillis = it * day, fetchedAtMillis = START) })
            assertNull(l.sub("ch1").uploadGapMillis)
        }
        scheduler.advanceTimeBy(120_000)
        scheduler.runUntil { runBlocking { l.sub("ch1").uploadGapMillis != null } }
        scope.cancel()
    }

    // why: the round's database calls resume on the test dispatcher from Room's threads, so the test keeps running what they queue
    private fun TestCoroutineScheduler.runUntil(done: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!done()) {
            runCurrent()
            check(System.nanoTime() < end) { "timed out" }
            Thread.sleep(5)
        }
    }
}
