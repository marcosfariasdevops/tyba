package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingUnlessCancelled
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** A request the server holds until the test answers it. [atOnce] is how many were open as it came, itself included. */
private class Asked(val page: String, val atOnce: Int) {
    val answer = CompletableDeferred<Pair<HttpStatusCode, String?>>()

    fun ok() = answer.complete(HttpStatusCode.OK to null)

    fun refuse(status: HttpStatusCode, retryAfter: String? = null) = answer.complete(status to retryAfter)
}

/** A server that answers nothing by itself, so the test sets the order of what happens. */
private class PageServer {
    private val open = MutableStateFlow(0)
    private val incoming = Channel<Asked>(Channel.UNLIMITED)
    val asked = MutableStateFlow(emptyList<Asked>())

    val http = HttpClient(
        MockEngine { req ->
            val request = Asked(req.url.encodedPath.removePrefix("/"), open.updateAndGet { it + 1 })
            asked.update { it + request }
            incoming.send(request)
            val (status, retryAfter) = try {
                request.answer.await()
            } finally {
                open.update { it - 1 }
            }
            val headers = if (retryAfter == null) headersOf() else headersOf(HttpHeaders.RetryAfter, retryAfter)
            respond(request.page, status, headers)
        },
    )

    fun pages() = asked.value.map { it.page }

    suspend fun next(): Asked = withTimeout(WAIT_MILLIS) { incoming.receive() }

    /** The next [n] requests, in page order. */
    suspend fun next(n: Int): List<Asked> = List(n) { next() }.sortedBy { it.page }

    /** Answers with [answer], by itself, every request no one took with [next]. */
    fun serve(scope: CoroutineScope, answer: (Asked) -> Unit = { it.ok() }) = scope.launch { for (request in incoming) answer(request) }
}

private const val WAIT_MILLIS = 10_000L

private const val TEST_MILLIS = 30_000L

// why: a gate that stops letting pages go fails the test instead of hanging the job
private fun bounded(test: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(TEST_MILLIS) { test() } }

private fun pages(n: Int, chapter: String = "c") = Pages(List(n) { PageImage("http://img/$chapter${it + 1}") })

private suspend fun fetch(server: PageServer, pages: Pages, dir: Path, gate: PageGate?, done: MutableList<Int> = mutableListOf()) = fetchChapter(server.http, pages, dir, { null }, gate) { done += it }

class ChapterPagesTest {
    private fun folder() = tempDirectory("pages")

    private fun contents(dir: Path, n: Int) = (1..n).map { (dir / "${it.toString().padStart(3, '0')}.img").readText() }

    @Test fun fourPagesAreFetchedAtOnceAndNamedInOrder() = bounded {
        val server = PageServer()
        val gate = PageGate()
        val dir = folder()
        val done = mutableListOf<Int>()
        val names = async { fetch(server, pages(10), dir, gate, done) }
        val first = server.next(4)
        assertEquals(listOf("c1", "c2", "c3", "c4"), first.map { it.page })
        assertEquals(0, gate.places.availablePermits)
        first.reversed().forEach { it.ok() }
        val rest = server.serve(this)
        assertEquals((1..10).map { "${it.toString().padStart(3, '0')}.img" }, names.await())
        rest.cancel()
        assertEquals((1..10).map { "c$it" }, contents(dir, 10))
        assertEquals((1..10).toList(), done)
        assertEquals(4, server.asked.value.maxOf { it.atOnce })
    }

    @Test fun twoChaptersOfOneSourceShareTheFour() = bounded {
        val server = PageServer()
        val gate = PageGate()
        val both = async { coroutineScope { listOf("a", "b").map { async { fetch(server, pages(8, it), folder(), gate) } }.awaitAll() } }
        val first = server.next(4)
        assertEquals(0, gate.places.availablePermits)
        first.forEach { it.ok() }
        val rest = server.serve(this)
        both.await()
        rest.cancel()
        assertEquals(16, server.asked.value.size)
        assertEquals(4, server.asked.value.maxOf { it.atOnce })
    }

    @Test fun withoutAGateOnePageIsFetchedAtATime() = bounded {
        val server = PageServer()
        val rest = server.serve(this)
        fetch(server, pages(4), folder(), null)
        rest.cancel()
        assertEquals(listOf(1, 1, 1, 1), server.asked.value.map { it.atOnce })
    }

    @Test fun aBusyServerIsAskedForOnePageAtATimeFromThenOn() = bounded {
        for (status in listOf(HttpStatusCode.TooManyRequests, HttpStatusCode.ServiceUnavailable)) {
            val server = PageServer()
            val gate = PageGate()
            val dir = folder()
            val done = mutableListOf<Int>()
            val job = launch { fetch(server, pages(12), dir, gate, done) }
            val (c1, c2, c3, c4) = server.next(4)
            c2.refuse(status, "0")
            listOf(c1, c3, c4).forEach { it.ok() }
            val rest = server.serve(this)
            job.join()
            rest.cancelAndJoin()
            assertEquals((1..12).toList(), done)
            assertEquals("c2", (dir / "002.img").readText())
            val later = launch { fetch(server, pages(3, "d"), folder(), gate) }
            repeat(3) { server.next().also { assertEquals(1, it.atOnce) }.ok() }
            later.join()
        }
    }

    @Test fun aServerThatStaysBusyFailsTheChapter() = bounded {
        val server = PageServer()
        val result = async { runCatchingExceptions { fetch(server, pages(12), folder(), PageGate()) } }
        val (c1, c2, c3, c4) = server.next(4)
        c2.refuse(HttpStatusCode.TooManyRequests, "0")
        listOf(c1, c3, c4).forEach { it.ok() }
        val rest = server.serve(this) { if (it.page == "c2") it.refuse(HttpStatusCode.TooManyRequests, "0") else it.ok() }
        val error = result.await().exceptionOrNull()
        rest.cancel()
        assertContains(error?.message.orEmpty(), "HTTP 429 for http://img/c2")
        assertEquals(2, server.pages().count { it == "c2" })
        assertTrue("c12" !in server.pages())
    }

    @Test fun aLongRetryAfterFailsAtOnce() = bounded {
        val server = PageServer()
        val result = async { runCatchingExceptions { fetch(server, pages(12), folder(), PageGate()) } }
        val (c1, c2, c3, c4) = server.next(4)
        c1.refuse(HttpStatusCode.TooManyRequests, "3600")
        listOf(c2, c3, c4).forEach { it.ok() }
        val rest = server.serve(this)
        assertTrue(result.await().isFailure)
        rest.cancel()
        assertEquals(1, server.pages().count { it == "c1" })
    }

    @Test fun theFirstFailingPageIsReportedAndThePagesAskedForAreKept() = bounded {
        val server = PageServer()
        val dir = folder()
        val result = async { runCatchingExceptions { fetch(server, pages(12), dir, PageGate()) } }
        val (c1, c2, c3, c4) = server.next(4)
        c4.refuse(HttpStatusCode.NotFound)
        c3.refuse(HttpStatusCode.NotFound)
        c1.ok()
        c2.ok()
        val rest = server.serve(this)
        assertContains(result.await().exceptionOrNull()?.message.orEmpty(), "HTTP 404 for http://img/c3")
        rest.cancel()
        // why: a page that is not there is not asked for again
        assertEquals(1, server.pages().count { it == "c3" })
        assertTrue("c12" !in server.pages())
        assertEquals(listOf("c1", "c2"), contents(dir, 2))
    }

    // why: a server that takes one request at a time refuses the others while the first page is still on its way; PageGateTest holds the order of
    // the requests
    @Test fun aRefusedPageIsAskedAgainAndTheChapterCompletes() = bounded {
        for (status in listOf(HttpStatusCode.TooManyRequests, HttpStatusCode.Forbidden)) {
            val server = PageServer()
            val dir = folder()
            val done = mutableListOf<Int>()
            val job = launch { fetch(server, pages(10), dir, PageGate(), done) }
            val first = server.next(4)
            first.drop(1).forEach { it.refuse(status, "0") }
            first[0].ok()
            val rest = server.serve(this)
            job.join()
            rest.cancel()
            assertEquals((1..10).toList(), done)
            assertEquals((1..10).map { "c$it" }, contents(dir, 10))
            // why: the first four together, then each of the three refused once more, and the rest
            assertEquals(13, server.asked.value.size)
        }
    }

    @Test fun aCutConnectionBesideOthersIsTriedAgainAlone() = bounded {
        val server = PageServer()
        val done = mutableListOf<Int>()
        val job = launch { fetch(server, pages(10), folder(), PageGate(), done) }
        val (c1, c2, c3, c4) = server.next(4)
        c2.answer.completeExceptionally(okio.IOException("cut"))
        listOf(c1, c3, c4).forEach { it.ok() }
        val rest = server.serve(this)
        job.join()
        rest.cancel()
        assertEquals((1..10).toList(), done)
        assertEquals(2, server.pages().count { it == "c2" })
    }

    // why: with two chapters in the queue a page is always on its way, so the source is never asked for nothing before both are done
    @Test fun twoChaptersGoBackToFourAtOnceAfterACutConnection() = bounded {
        val server = PageServer()
        val gate = PageGate()
        val dirs = listOf("a", "b").associateWith { folder() }
        val both = async { coroutineScope { dirs.map { (chapter, dir) -> async { fetch(server, pages(12, chapter), dir, gate) } }.awaitAll() } }
        server.next(4).forEach { it.answer.completeExceptionally(okio.IOException("cut")) }
        repeat(4) { server.next().also { assertEquals(1, it.atOnce) }.ok() }
        val together = server.next(4)
        assertEquals(4, together.maxOf { it.atOnce })
        together.forEach { it.ok() }
        val rest = server.serve(this)
        both.await()
        rest.cancel()
        dirs.forEach { (chapter, dir) -> assertEquals((1..12).map { "$chapter$it" }, contents(dir, 12)) }
        // why: each page once, and the four that were cut once more
        assertEquals(28, server.asked.value.size)
    }

    @Test fun aPageWithNothingBesideItFailsAtOnce() = bounded {
        val server = PageServer()
        val rest = server.serve(this) { it.refuse(HttpStatusCode.Forbidden) }
        assertFailsWith<okio.IOException> { fetch(server, pages(1), folder(), PageGate()) }
        rest.cancel()
        assertEquals(1, server.asked.value.size)
    }

    // why: a folder where the part file goes stands for a disk that takes no more
    @Test fun aPageThatCannotBeWrittenIsNotAskedForAgain() = bounded {
        val server = PageServer()
        val dir = folder()
        (dir / "002.img.part").mkdirs()
        (dir / "002.img.part" / "x").writeText("x")
        val rest = server.serve(this)
        assertFailsWith<okio.IOException> { fetch(server, pages(8), dir, PageGate()) }
        rest.cancel()
        assertEquals(1, server.pages().count { it == "c2" })
    }

    @Test fun aChapterWithAPageMissingIsNotDone() = bounded {
        val server = PageServer()
        val rest = server.serve(this) { if (it.page == "c2") it.answer.completeExceptionally(CancellationException("not the chapter's own")) else it.ok() }
        val result = runCatchingUnlessCancelled { fetch(server, pages(8), folder(), PageGate()) }
        rest.cancel()
        assertTrue(result.isFailure)
    }

    @Test fun aFolderWithAGapGetsOnlyTheMissingPages() = bounded {
        val server = PageServer()
        val dir = folder()
        listOf(1, 2, 4).forEach { (dir / "00$it.img").writeText("kept$it") }
        val done = mutableListOf<Int>()
        val rest = server.serve(this)
        val names = fetch(server, pages(6), dir, PageGate(), done)
        rest.cancel()
        assertEquals(setOf("c3", "c5", "c6"), server.pages().toSet())
        assertEquals((1..6).toList(), done)
        assertEquals(listOf("kept1", "kept2", "c3", "kept4", "c5", "c6"), names.map { (dir / it).readText() })
    }

    @Test fun aCancelledChapterGivesItsPlacesBack() = bounded {
        val server = PageServer()
        val gate = PageGate()
        repeat(3) {
            val job = launch { fetch(server, pages(12), folder(), gate) }
            server.next(4)
            job.cancelAndJoin()
            assertEquals(4, gate.places.availablePermits)
        }
        // why: four go together again, so stopping a chapter did not slow the source down
        val job = launch { fetch(server, pages(8), folder(), gate) }
        server.next(4).forEach { it.ok() }
        val rest = server.serve(this)
        job.join()
        rest.cancel()
    }
}
