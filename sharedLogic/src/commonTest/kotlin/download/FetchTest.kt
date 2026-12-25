package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.testing.brokenBodyEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import okio.IOException
import okio.Path
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class FetchTest {
    private val data = ByteArray(100_000) { (it * 31).toByte() }
    private fun part() = tempFile("fetch", ".part")
    private fun total(f: Path) = totalFile(f)
    private fun len(n: Int) = headersOf(HttpHeaders.ContentLength, n.toString())

    @Test fun fullDownload() = runTest {
        var seen: Map<String, String?> = emptyMap()
        val http = HttpClient(
            MockEngine { req ->
                seen = mapOf("Referer" to req.headers["Referer"], "User-Agent" to req.headers["User-Agent"])
                respond(data, HttpStatusCode.OK, len(data.size))
            },
        )
        val f = part()
        var last: Pair<Long, Long?>? = null
        assertEquals(100_000, fetchTo(http, "http://x/a", mapOf("Referer" to "r", "User-Agent" to "ua"), f) { d, t -> last = d to t })
        assertContentEquals(data, f.readBytes())
        assertEquals(100_000L to 100_000L, last)
        assertEquals("100000", total(f).readText())
        assertEquals(mapOf("Referer" to "r", "User-Agent" to "ua"), seen)
    }

    @Test fun shortRangedBodyIsNotComplete() = runTest {
        val http = HttpClient(
            MockEngine {
                respond(
                    data.copyOfRange(10, 60),
                    HttpStatusCode.PartialContent,
                    headersOf(HttpHeaders.ContentLength to listOf("50"), HttpHeaders.ContentRange to listOf("bytes 10-99999/100000")),
                )
            },
        )
        val f = part().also {
            it.writeBytes(data.copyOfRange(0, 10))
            total(it).writeText("100000")
        }
        assertFailsWith<IOException> { fetchTo(http, "http://x/a", emptyMap(), f) }
        assertEquals(60, f.length())
        assertEquals("100000", total(f).readText())
    }

    @Test fun resumes() = runTest {
        var range: String? = null
        val http = HttpClient(
            MockEngine { req ->
                range = req.headers[HttpHeaders.Range]
                respond(
                    data.copyOfRange(10, data.size),
                    HttpStatusCode.PartialContent,
                    headersOf(HttpHeaders.ContentLength to listOf("${data.size - 10}"), HttpHeaders.ContentRange to listOf("bytes 10-99999/100000")),
                )
            },
        )
        val f = part().also {
            it.writeBytes(data.copyOfRange(0, 10))
            total(it).writeText("100000")
        }
        assertEquals(100_000, fetchTo(http, "http://x/a", emptyMap(), f))
        assertContentEquals(data, f.readBytes())
        assertEquals("bytes=10-", range)
    }

    @Test fun serverIgnoresRange() = runTest {
        val http = HttpClient(MockEngine { respond(data, HttpStatusCode.OK, len(data.size)) })
        val f = part().also { it.writeBytes(data.copyOfRange(0, 10)) }
        assertEquals(100_000, fetchTo(http, "http://x/a", emptyMap(), f))
        assertContentEquals(data, f.readBytes())
    }

    @Test fun theStartOfAnotherFileNeverStaysBesideTheNewSize() = runTest {
        val http = HttpClient(MockEngine { respond(data, HttpStatusCode.OK, len(data.size)) })
        val f = part().also {
            it.writeBytes(ByteArray(10) { 7 })
            total(it).writeText("500")
        }
        assertFailsWith<IOException> { fetchTo(http, "http://x/a", emptyMap(), f, onAnswer = { _, _ -> throw IOException("stopped here") }) }
        assertFalse(f.exists())
    }

    @Test fun rangeNotSatisfiableMeansComplete() = runTest {
        var calls = 0
        val http = HttpClient(
            MockEngine {
                calls++
                respond("", HttpStatusCode.RequestedRangeNotSatisfiable)
            },
        )
        val f = part().also {
            it.writeBytes(data)
            total(it).writeText("100000")
        }
        assertEquals(100_000, fetchTo(http, "http://x/a", emptyMap(), f))
        assertEquals(1, calls)
        assertContentEquals(data, f.readBytes())
    }

    @Test fun aBodyOfUnknownLengthThatBrokeOffIsNotComplete() = runTest {
        assertFailsWith<IOException> { fetchTo(HttpClient(brokenBodyEngine()), "http://x/a", emptyMap(), part()) }
    }

    @Test fun httpErrorThrows() = runTest {
        val http = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) })
        assertFailsWith<IOException> { fetchTo(http, "http://x/a", emptyMap(), part()) }
    }

    @Test fun resumeOfADifferentFileRestarts() = runTest {
        val other = ByteArray(50_000) { (it * 7).toByte() }
        val http = HttpClient(
            MockEngine { req ->
                if (req.headers[HttpHeaders.Range] != null) {
                    respond(
                        other.copyOfRange(10, other.size),
                        HttpStatusCode.PartialContent,
                        headersOf(HttpHeaders.ContentRange to listOf("bytes 10-49999/50000")),
                    )
                } else {
                    respond(other, HttpStatusCode.OK, len(other.size))
                }
            },
        )
        val f = part().also {
            it.writeBytes(data.copyOfRange(0, 10))
            total(it).writeText("100000")
        }
        assertEquals(50_000, fetchTo(http, "http://x/a", emptyMap(), f))
        assertContentEquals(other, f.readBytes())
    }

    @Test fun rangeNotSatisfiableWithWrongSizeRestarts() = runTest {
        val http = HttpClient(
            MockEngine { req ->
                if (req.headers[HttpHeaders.Range] != null) {
                    respond("", HttpStatusCode.RequestedRangeNotSatisfiable)
                } else {
                    respond(data, HttpStatusCode.OK, len(data.size))
                }
            },
        )
        val f = part().also {
            it.writeBytes(data.copyOfRange(0, 10))
            total(it).writeText("5")
        }
        assertEquals(100_000, fetchTo(http, "http://x/a", emptyMap(), f))
        assertContentEquals(data, f.readBytes())
    }

    @Test fun partWithoutKnownTotalRestarts() = runTest {
        var range: String? = "unset"
        val http = HttpClient(
            MockEngine { req ->
                range = req.headers[HttpHeaders.Range]
                respond(data, HttpStatusCode.OK, len(data.size))
            },
        )
        val f = part().also {
            it.writeBytes(data.copyOfRange(0, 10))
            total(it).delete()
        }
        assertEquals(100_000, fetchTo(http, "http://x/a", emptyMap(), f))
        assertEquals(null, range)
        assertContentEquals(data, f.readBytes())
    }
}
