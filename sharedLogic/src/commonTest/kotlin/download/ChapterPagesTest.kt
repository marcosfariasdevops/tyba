package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import okio.Path
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** A server that takes a moment over each page and remembers how many it was asked for at once. */
private class PageServer(private val answer: (page: String, time: Int) -> Pair<HttpStatusCode, String?> = { _, _ -> HttpStatusCode.OK to null }) {
    private val lock = Mutex()
    private var open = 0
    val asked = mutableListOf<String>()

    /** How many were open as each request came, itself included. */
    val atOnce = mutableListOf<Int>()

    val http = HttpClient(
        MockEngine { req ->
            val page = req.url.encodedPath.removePrefix("/")
            val time = lock.withLock {
                asked += page
                atOnce += ++open
                asked.count { it == page }
            }
            val (status, retryAfter) = answer(page, time)
            // why: a refusal comes back at once, and a page asked again takes longer than the ones still on their way
            if (status == HttpStatusCode.OK) delay(if (time == 1) PAGE_MILLIS else PAGE_MILLIS * 3)
            lock.withLock { open-- }
            val headers = if (retryAfter == null) headersOf() else headersOf(HttpHeaders.RetryAfter, retryAfter)
            respond(page, status, headers)
        },
    )
}

private const val PAGE_MILLIS = 40L

private fun pages(n: Int, chapter: String = "c") = Pages(List(n) { PageImage("http://img/$chapter${it + 1}") })

private suspend fun fetch(server: PageServer, pages: Pages, dir: Path, gate: PageGate?, done: MutableList<Int> = mutableListOf()) = fetchChapter(server.http, pages, dir, { null }, gate) { done += it }

class ChapterPagesTest {
    private fun folder() = tempDirectory("pages")

    @Test fun fourPagesAreFetchedAtOnceAndNamedInOrder() = runBlocking {
        val server = PageServer()
        val dir = folder()
        val done = mutableListOf<Int>()
        val names = fetch(server, pages(10), dir, PageGate(), done)
        assertEquals((1..10).map { "${it.toString().padStart(3, '0')}.img" }, names)
        assertEquals((1..10).map { "c$it" }, names.map { (dir / it).readText() })
        assertEquals((1..10).toList(), done)
        assertEquals(4, server.atOnce.max())
    }

    @Test fun twoChaptersOfOneSourceShareTheFour() = runBlocking {
        val server = PageServer()
        val gate = PageGate()
        coroutineScope {
            listOf("a", "b").map { async { fetch(server, pages(8, it), folder(), gate) } }.awaitAll()
        }
        assertEquals(16, server.asked.size)
        assertEquals(4, server.atOnce.max())
    }

    @Test fun withoutAGateOnePageIsFetchedAtATime() = runBlocking {
        val server = PageServer()
        fetch(server, pages(4), folder(), null)
        assertEquals(1, server.atOnce.max())
    }

    @Test fun aBusyServerIsAskedForOnePageAtATimeFromThenOn() = runBlocking {
        for (status in listOf(HttpStatusCode.TooManyRequests, HttpStatusCode.ServiceUnavailable)) {
            val server = PageServer { page, time -> if (page == "c2" && time == 1) status to "0" else HttpStatusCode.OK to null }
            val gate = PageGate()
            val dir = folder()
            val done = mutableListOf<Int>()
            fetch(server, pages(12), dir, gate, done)
            assertEquals((1..12).toList(), done)
            assertEquals("c2", (dir / "002.img").readText())
            // why: the first four were asked together, and the refused one again while they were on their way; all after that came one by one
            assertEquals(List(server.asked.size - 5) { 1 }, server.atOnce.drop(5))
            val before = server.asked.size
            fetch(server, pages(3, "d"), folder(), gate)
            assertEquals(listOf(1, 1, 1), server.atOnce.drop(before))
        }
    }

    @Test fun aServerThatStaysBusyFailsTheChapter() = runBlocking {
        val server = PageServer { page, _ -> if (page == "c2") HttpStatusCode.TooManyRequests to "0" else HttpStatusCode.OK to null }
        val error = assertFailsWith<okio.IOException> { fetch(server, pages(12), folder(), PageGate()) }
        assertContains(error.message.orEmpty(), "HTTP 429 for http://img/c2")
        assertEquals(2, server.asked.count { it == "c2" })
        assertTrue("c12" !in server.asked)
    }

    @Test fun aLongRetryAfterFailsAtOnce() = runBlocking {
        val server = PageServer { page, _ -> if (page == "c1") HttpStatusCode.TooManyRequests to "3600" else HttpStatusCode.OK to null }
        assertFailsWith<okio.IOException> { fetch(server, pages(12), folder(), PageGate()) }
        assertEquals(1, server.asked.count { it == "c1" })
    }

    @Test fun theFirstFailingPageIsReportedAndThePagesAskedForAreKept() = runBlocking {
        val server = PageServer { page, _ -> if (page == "c3" || page == "c4") HttpStatusCode.NotFound to null else HttpStatusCode.OK to null }
        val dir = folder()
        val error = assertFailsWith<okio.IOException> { fetch(server, pages(12), dir, PageGate()) }
        assertContains(error.message.orEmpty(), "HTTP 404 for http://img/c3")
        assertEquals(listOf("c1", "c2"), listOf("001.img", "002.img").map { (dir / it).readText() })
        assertTrue(server.asked.size < 12)
    }

    @Test fun aCancelledChapterGivesItsPlacesBack() = runBlocking {
        val gate = PageGate()
        val server = PageServer()
        repeat(3) {
            val job = launch { fetch(server, pages(12), folder(), gate) }
            delay(PAGE_MILLIS / 2)
            job.cancelAndJoin()
        }
        val after = PageServer()
        withTimeout(10_000) { fetch(after, pages(8), folder(), gate) }
        assertEquals(4, after.atOnce.max())
    }
}
