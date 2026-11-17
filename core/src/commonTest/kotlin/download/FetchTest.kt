package io.gitlab.marcosfariasdev.tyba.core.download

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FetchTest {
    private val data = ByteArray(100_000) { (it * 31).toByte() }
    private fun part() = File.createTempFile("fetch", ".part").also { it.deleteOnExit() }
    private fun len(n: Int) = headersOf(HttpHeaders.ContentLength, n.toString())

    @Test fun fullDownload() = runTest {
        var seen: Map<String, String?> = emptyMap()
        val http = HttpClient(MockEngine { req ->
            seen = mapOf("Referer" to req.headers["Referer"], "User-Agent" to req.headers["User-Agent"])
            respond(data, HttpStatusCode.OK, len(data.size))
        })
        val f = part(); var last: Pair<Long, Long?>? = null
        assertEquals(100_000, fetchTo(http, "http://x/a", mapOf("Referer" to "r", "User-Agent" to "ua"), f) { d, t -> last = d to t })
        assertContentEquals(data, f.readBytes())
        assertEquals(100_000L to 100_000L, last)
        assertEquals(mapOf("Referer" to "r", "User-Agent" to "ua"), seen)
    }

    @Test fun resumes() = runTest {
        var range: String? = null
        val http = HttpClient(MockEngine { req ->
            range = req.headers[HttpHeaders.Range]
            respond(data.copyOfRange(10, data.size), HttpStatusCode.PartialContent, len(data.size - 10))
        })
        val f = part().also { it.writeBytes(data.copyOfRange(0, 10)) }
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

    @Test fun rangeNotSatisfiableMeansComplete() = runTest {
        val http = HttpClient(MockEngine { respond("", HttpStatusCode.RequestedRangeNotSatisfiable) })
        val f = part().also { it.writeBytes(data) }
        assertEquals(100_000, fetchTo(http, "http://x/a", emptyMap(), f))
        assertContentEquals(data, f.readBytes())
    }

    @Test fun httpErrorThrows() = runTest {
        val http = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) })
        assertFailsWith<java.io.IOException> { fetchTo(http, "http://x/a", emptyMap(), part()) }
    }
}
