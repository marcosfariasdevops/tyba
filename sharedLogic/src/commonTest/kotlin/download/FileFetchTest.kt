package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.testing.FakeSystemDownloads
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.IOException
import okio.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val HALF = 50_000

class FileFetchTest {
    private val threads = TestThreads()
    private val data = ByteArray(2 * HALF) { (it * 31).toByte() }
    private val part = tempFile("handover", ".part")
    private val requests = mutableListOf<String?>()

    @AfterTest fun closeThreads() = threads.close()

    /** A server that stops halfway through the first answer until [goOn], and gives any later one whole. */
    private fun server(goOn: CompletableDeferred<Unit> = CompletableDeferred(), onRequest: () -> Unit = {}): HttpClient {
        val scope = threads.scope()
        return HttpClient(
            MockEngine { request ->
                val range = request.headers[HttpHeaders.Range]
                requests += range
                onRequest()
                val from = range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
                val body = scope.writer {
                    if (from == 0) {
                        channel.writeFully(data, 0, HALF)
                        channel.flush()
                        goOn.await()
                        channel.writeFully(data, HALF, data.size)
                    } else {
                        channel.writeFully(data, from, data.size)
                    }
                }.channel
                val length = HttpHeaders.ContentLength to listOf("${data.size - from}")
                if (from == 0) {
                    respond(body, HttpStatusCode.OK, headersOf(length))
                } else {
                    respond(body, HttpStatusCode.PartialContent, headersOf(length, HttpHeaders.ContentRange to listOf("bytes $from-${data.size - 1}/${data.size}")))
                }
            },
        )
    }

    private fun run(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(10_000) { threads.run(block) } }

    private suspend fun FileFetch.half(url: String = "https://x/a", headers: Map<String, String> = emptyMap(), then: suspend () -> Unit): Long = threads.run {
        val reached = CompletableDeferred<Unit>()
        val whole = async { to(part, url, headers) { done, _ -> if (done >= HALF) reached.complete(Unit) } }
        reached.await()
        then()
        whole.await()
    }

    private fun append(rest: RestOfFile): Boolean {
        rest.part.writeBytes(rest.part.readBytes() + data.copyOfRange(rest.part.size().toInt(), data.size))
        return true
    }

    @Test fun theSystemGetsTheRestOnceTheAppLeavesTheScreen() = run {
        val system = FakeSystemDownloads(::append)
        val headers = mapOf("Referer" to "r", "User-Agent" to "ua")
        assertEquals(data.size.toLong(), FileFetch(server(), system, unmeteredOnly = true).half(headers = headers) { system.wanted.value = HandOver.BEGUN })
        assertContentEquals(data, part.readBytes())
        val rest = system.asked.value.single()
        assertEquals("https://x/a", rest.url)
        assertEquals(headers, rest.headers)
        assertTrue(rest.unmeteredOnly)
        assertEquals(1, requests.size)
    }

    @Test fun onTheScreenTheAppFetchesByItself() = run {
        val system = FakeSystemDownloads()
        val goOn = CompletableDeferred<Unit>()
        FileFetch(server(goOn), system).half { goOn.complete(Unit) }
        assertContentEquals(data, part.readBytes())
        assertTrue(system.asked.value.isEmpty())
    }

    @Test fun theAppGoesOnFromTheSameByteWhenTheSystemMayNot() = run {
        lateinit var system: FakeSystemDownloads
        system = FakeSystemDownloads {
            system.wanted.value = HandOver.NOTHING
            false
        }
        FileFetch(server(), system).half { system.wanted.value = HandOver.BEGUN }
        assertContentEquals(data, part.readBytes())
        assertEquals(2, requests.size)
    }

    @Test fun whatBeginsOffTheScreenStaysWithTheAppUntilItsTimeIsOver() = run {
        val system = FakeSystemDownloads(::append)
        system.wanted.value = HandOver.BEGUN
        FileFetch(server(), system).half {
            delay(100)
            assertTrue(system.asked.value.isEmpty())
            system.wanted.value = HandOver.ALL
        }
        assertContentEquals(data, part.readBytes())
        assertEquals(1, requests.size)
    }

    @Test fun whatBeganOffTheScreenGoesTheNextTimeTheAppLeaves() = run {
        val system = FakeSystemDownloads(::append)
        system.wanted.value = HandOver.BEGUN
        FileFetch(server(), system).half {
            delay(100)
            system.wanted.value = HandOver.NOTHING
            delay(100)
            assertTrue(system.asked.value.isEmpty())
            system.wanted.value = HandOver.BEGUN
        }
        assertEquals(1, system.asked.value.size)
    }

    @Test fun aRelayChosenMeanwhileKeepsTheRestFromTheSystemAndFromTheOldRoute() = run {
        val system = FakeSystemDownloads(::append)
        var direct = true
        assertFailsWith<IOException> {
            FileFetch(server(), system, isDirect = { direct }).half {
                direct = false
                system.wanted.value = HandOver.BEGUN
            }
        }
        assertTrue(system.asked.value.isEmpty())
        assertEquals(1, requests.size)
    }

    @Test fun aRelayChosenWhileAnEarlierRunsTaskWasAwaitedOpensNoDirectRequest() = run {
        var direct = true
        val system = FakeSystemDownloads()
        system.earlier = {
            direct = false
            false
        }
        assertFailsWith<IOException> { FileFetch(server(), system, isDirect = { direct }).to(part, "https://x/a", emptyMap()) { _, _ -> } }
        assertTrue(requests.isEmpty())
    }

    // why: iOS wakes the app while the queue is still held, and only then the app says that it has time again
    @Test fun whatBeginsAsTheAppIsWokenStaysWithTheApp() = run {
        val system = FakeSystemDownloads(::append)
        system.wanted.value = HandOver.ALL
        val goOn = CompletableDeferred<Unit>()
        val http = server(goOn) { system.wanted.value = HandOver.BEGUN }
        FileFetch(http, system).half {
            delay(100)
            goOn.complete(Unit)
        }
        assertContentEquals(data, part.readBytes())
        assertTrue(system.asked.value.isEmpty())
    }

    @Test fun aRelayChosenWhileTheSystemFetchesEndsTheDirectRoute() = run {
        var direct = true
        val system = FakeSystemDownloads {
            direct = false
            false
        }
        assertFailsWith<IOException> { FileFetch(server(), system, isDirect = { direct }).half { system.wanted.value = HandOver.BEGUN } }
        assertEquals(1, requests.size)
    }

    @Test fun aFailureOfTheSystemIsOneOfTheDownload() = run {
        val system = FakeSystemDownloads { throw IOException("gone") }
        assertFailsWith<IOException> { FileFetch(server(), system).half { system.wanted.value = HandOver.BEGUN } }
        assertEquals(HALF.toLong(), part.size())
    }

    @Test fun whatTheSystemFinishedWhileTheAppWasGoneIsNotFetchedAgain() = run {
        val system = FakeSystemDownloads()
        system.earlier = { file ->
            file.writeBytes(data)
            true
        }
        assertEquals(data.size.toLong(), FileFetch(server(), system).to(part, "https://x/a", emptyMap()) { _, _ -> })
        assertTrue(requests.isEmpty())
    }

    private fun staysWithTheApp(relayed: Boolean = false, url: String = "https://x/a", headers: Map<String, String> = emptyMap()) = run {
        val system = FakeSystemDownloads { awaitCancellation() }
        val goOn = CompletableDeferred<Unit>()
        FileFetch(server(goOn), system, relayed).half(url, headers) {
            system.wanted.value = HandOver.BEGUN
            goOn.complete(Unit)
        }
        assertContentEquals(data, part.readBytes())
        assertTrue(system.asked.value.isEmpty())
        assertEquals(if (relayed) listOf(part) else emptyList(), system.stopped)
    }

    @Test fun aFileThroughARelayStaysWithTheApp() = staysWithTheApp(relayed = true)

    @Test fun aFileWithoutTlsStaysWithTheApp() = staysWithTheApp(url = "http://x/a")

    @Test fun aHeaderThatTellsWhoAsksStaysWithTheApp() = staysWithTheApp(headers = mapOf("Cookie" to "session=1"))
}

class PutRestTest {
    private val data = ByteArray(1000) { it.toByte() }
    private val part = tempFile("rest", ".part").also {
        it.writeBytes(data.copyOfRange(0, 400))
        totalFile(it).writeText("1000")
    }

    private fun fetched(bytes: ByteArray): Path = tempFile("fetched", ".tmp").also { it.writeBytes(bytes) }
    private val rest get() = fetched(data.copyOfRange(400, 1000))

    private fun refused(fetched: Path, answer: RestAnswer) {
        assertFalse(putRest(part, fetched, answer))
        assertContentEquals(data.copyOfRange(0, 400), part.readBytes())
    }

    @Test fun theRestGoesBehindTheStart() {
        assertTrue(putRest(part, rest, RestAnswer(400, 206, "bytes 400-999/1000")))
        assertContentEquals(data, part.readBytes())
    }

    @Test fun aServerWithoutRangesSendsTheWholeFile() {
        val other = ByteArray(700) { 7 }
        assertTrue(putRest(part, fetched(other), RestAnswer(400, 200, null)))
        assertContentEquals(other, part.readBytes())
        assertEquals(700L, knownTotal(part))
    }

    @Test fun anotherRangeIsRefused() = refused(rest, RestAnswer(400, 206, "bytes 300-999/1000"))

    @Test fun anotherFileIsRefused() = refused(rest, RestAnswer(400, 206, "bytes 400-999/1001"))

    @Test fun aRangeWithNumbersThatAreNoneIsRefused() = refused(rest, RestAnswer(400, 206, "bytes 400-999/99999999999999999999"))

    @Test fun aRangeWithoutItsPlaceIsRefused() = refused(rest, RestAnswer(400, 206, null))

    @Test fun aRestThatIsTooShortIsRefused() = refused(fetched(data.copyOfRange(400, 900)), RestAnswer(400, 206, "bytes 400-999/1000"))

    @Test fun aStartThatChangedMeanwhileIsRefused() = refused(rest, RestAnswer(300, 206, "bytes 300-999/1000"))

    @Test fun anErrorPageIsRefused() = refused(rest, RestAnswer(400, 403, null))

    @Test fun aDeletedDownloadStaysDeleted() {
        part.deleteQuietly()
        totalFile(part).deleteQuietly()
        assertFalse(putRest(part, rest, RestAnswer(400, 200, null)))
        assertFalse(part.exists())
    }
}
