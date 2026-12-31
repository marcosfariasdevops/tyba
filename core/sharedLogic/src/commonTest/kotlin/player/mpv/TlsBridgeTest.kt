package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.Arrivals
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ConnectionUpstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.writeHead
import io.gitlab.marcosfariasdev.tyba.testing.breakBodiesOff
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readBuffer
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.test.runTest
import kotlinx.io.readByteArray
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val RANGE = "Range: bytes=0-99"

class TlsBridgeTest {
    private val asked = mutableListOf<HttpRequestData>()

    private class Answer(val head: List<String>, val body: ByteArray) {
        val text get() = body.decodeToString()

        fun header(name: String) = head.filter { it.startsWith("$name: ", ignoreCase = true) }.map { it.substringAfter(": ") }
    }

    private fun client(answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) = HttpClient(
        MockEngine {
            asked += it
            answer(it)
        },
    ) { followRedirects = false }

    private fun bridge(answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) = TlsBridge(client(answer))

    private fun breakingBridge(body: ByteArray) = TlsBridge(client { respond(body) }.config { breakBodiesOff() })

    /** What [this] answers mpv's proxy, which hands over a request in origin form. */
    private suspend fun TlsBridge.ask(vararg headers: String, path: String = "/v", host: String = "h", port: Int = 443, method: String = "GET"): Answer {
        val connection = (dial(host, port) as ConnectionUpstream).connection
        connection.output.writeHead("$method $path HTTP/1.1\r\nHost: $host:$port\r\n${headers.joinToString("") { "$it\r\n" }}Connection: close\r\n\r\n")
        val bytes = connection.use { it.input.readBuffer().readByteArray() }
        val text = bytes.decodeToString()
        val end = text.indexOf("\r\n\r\n")
        return Answer(text.take(end).split("\r\n"), bytes.copyOfRange(end + 4, bytes.size))
    }

    private fun part(from: Int, last: Int, size: Int) = headersOf(HttpHeaders.ContentRange to listOf("bytes $from-$last/$size"), HttpHeaders.ContentLength to listOf("${last - from + 1}"))

    @Test fun aRequestLeavesOverTlsWithThePlayersHeaders() = runTest {
        val answer = bridge { respond("media", HttpStatusCode.PartialContent, headersOf(HttpHeaders.ContentRange to listOf("bytes 0-4/9"), HttpHeaders.ContentLength to listOf("5"), "X-A" to listOf("b"), "Keep-Alive" to listOf("x"))) }
            .ask(RANGE, "User-Agent: UA", "Cookie: a=b", "Accept-Encoding: gzip", path = "/v%7C1?sig=a%2Bb+c==&x&y=", port = 8443)
        val request = asked.single()
        assertEquals("https://h:8443/v%7C1?sig=a%2Bb+c==&x&y=", request.url.toString())
        assertEquals(listOf("bytes=0-99", "UA", "a=b", "identity"), listOf(HttpHeaders.Range, HttpHeaders.UserAgent, HttpHeaders.Cookie, HttpHeaders.AcceptEncoding).map { request.headers[it] })
        assertNull(request.headers[HttpHeaders.Host])
        assertEquals("HTTP/1.1 206 Partial Content", answer.head.first())
        assertEquals(listOf("bytes 0-4/9", "5", "b", "close"), listOf("Content-Range", "Content-Length", "X-A", "Keep-Alive", "Connection").flatMap(answer::header))
        assertEquals("media", answer.text)
    }

    @Test fun anIpv6HostKeepsItsBrackets() = runTest {
        bridge { respond("") }.ask(host = "2001:db8::1")
        assertEquals("https://[2001:db8::1]/v", asked.single().url.toString())
    }

    @Test fun nothingLeavesInTheClearOrToChangeSomething() = runTest {
        val bridge = bridge { respond("") }
        assertEquals("HTTP/1.1 403 Forbidden", bridge.ask(port = 80).head.first())
        assertEquals("HTTP/1.1 403 Forbidden", bridge.ask(method = "POST").head.first())
        assertEquals(0, asked.size)
    }

    @Test fun aRedirectGoesBackToThePlayer() = runTest {
        for ((to, plain) in mapOf("https://g/x" to "http://g:443/x", "/x" to "/x", "http://g/x" to "http://g/x", "httpproxy://g/x" to "httpproxy://g/x")) {
            val answer = bridge { respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, to)) }.ask()
            assertEquals("HTTP/1.1 302 Found", answer.head.first())
            assertEquals(listOf(plain), answer.header("Location"))
        }
        assertEquals(4, asked.size)
    }

    @Test fun everyCookieReachesThePlayerWhichSeesNoTls() = runTest {
        val joined = "a=1; Expires=Wed, 21 Oct 2037 07:28:00 GMT; Secure; Path=/, b=2==; secure; HttpOnly"
        val answer = bridge { respond("", headers = headersOf(HttpHeaders.SetCookie, joined)) }.ask()
        assertEquals(listOf("a=1; Expires=Wed, 21 Oct 2037 07:28:00 GMT; Path=/", "b=2==; HttpOnly"), answer.header("Set-Cookie").map(String::trim))
    }

    @Test fun aManifestComesWholeWithItsAddressesChanged() = runTest {
        val playlist = "#EXTM3U\n#EXTINF:5,\u00E9\nhttps://h/1.ts\n"
        val answer = bridge { respond(playlist, HttpStatusCode.PartialContent, part(0, 41, 42)) }.ask(RANGE)
        assertEquals("HTTP/1.1 200 OK", answer.head.first())
        assertEquals("#EXTM3U\n#EXTINF:5,\u00E9\nhttp://h:443/1.ts\n", answer.text)
        assertEquals(listOf(answer.body.size.toString()), answer.header("Content-Length"))
        assertEquals(emptyList(), answer.header("Content-Range"))
        assertEquals(1, asked.size)
    }

    @Test fun aManifestThatCameInPartIsAskedForWhole() = runTest {
        val playlist = "#EXTM3U\nhttps://h/1.ts\n"
        val answer = bridge { if (it.headers[HttpHeaders.Range] == null) respond(playlist) else respond(playlist.take(12), HttpStatusCode.PartialContent, part(0, 11, playlist.length)) }.ask(RANGE)
        assertEquals("#EXTM3U\nhttp://h:443/1.ts\n", answer.text)
        assertEquals(listOf("bytes=0-99", null), asked.map { it.headers[HttpHeaders.Range] })
    }

    @Test fun mediaThatLooksLikeAPageKeepsItsRangeAndBytes() = runTest {
        // why: an encrypted segment read by byte range can begin with any byte
        val media = byteArrayOf('<'.code.toByte(), 0, -1, 13, 10)
        for (headers in listOf(part(0, 4, 9), part(100, 104, 900))) {
            val answer = bridge { respond(media, HttpStatusCode.PartialContent, headers) }.ask(RANGE)
            assertEquals("HTTP/1.1 206 Partial Content", answer.head.first())
            assertEquals(listOf(headers[HttpHeaders.ContentRange]), answer.header("Content-Range"))
            assertContentEquals(media, answer.body)
        }
    }

    @Test fun aBodyOfUnknownLengthComesInChunks() = runTest {
        val media = "x".repeat(5000)
        val answer = bridge { respond(ByteReadChannel(media)) }.ask()
        assertEquals(listOf("chunked"), answer.header("Transfer-Encoding"))
        assertEquals("1000\r\n${"x".repeat(4096)}\r\n388\r\n${"x".repeat(904)}\r\n0\r\n\r\n", answer.text)
    }

    @Test fun aBodyThatBreaksOffHasNoLastChunk() = runTest {
        val body = ByteChannel()
        val bridge = bridge { respond(body) }
        body.writeFully(ByteArray(4096))
        body.flush()
        val connection = (bridge.dial("h", 443) as ConnectionUpstream).connection
        connection.output.writeHead("GET /v HTTP/1.1\r\n\r\n")
        connection.input.awaitContent()
        body.cancel(IOException("gone"))
        val text = connection.use { it.input.readBuffer().readByteArray() }.decodeToString()
        assertTrue(text.startsWith("HTTP/1.1 200 OK\r\n"))
        assertTrue(!text.endsWith("0\r\n\r\n"))
    }

    @Test fun aBodyThatBrokeOffBetweenReadsHasNoLastChunk() = runTest {
        val answer = breakingBridge(ByteArray(5000)).ask()
        assertEquals("HTTP/1.1 200 OK", answer.head.first())
        assertTrue(!answer.text.endsWith("0\r\n\r\n"))
    }

    @Test fun aBodyThatBrokeOffAtItsStartIsABadGateway() = runTest {
        assertEquals("HTTP/1.1 502 Bad Gateway", breakingBridge(ByteArray(100)).ask().head.first())
    }

    @Test fun aManifestThatBrokeOffIsABadGateway() = runTest {
        for (lines in listOf(1, 1000)) {
            val playlist = "#EXTM3U\n" + "https://h/1.ts\n".repeat(lines)
            assertEquals("HTTP/1.1 502 Bad Gateway", breakingBridge(playlist.encodeToByteArray()).ask().head.first())
        }
    }

    @Test fun aServerThatCannotBeReachedIsABadGateway() = runTest {
        assertEquals("HTTP/1.1 502 Bad Gateway", bridge { throw IOException("no") }.ask().head.first())
    }

    @Test fun aWholeFilmAtOnceComesThrough() = runTest {
        val answer = bridge { respond(ByteReadChannel("x"), headers = headersOf(HttpHeaders.ContentLength, "300000000")) }.ask(RANGE)
        assertEquals("HTTP/1.1 200 OK", answer.head.first())
        assertEquals("x", answer.text)
    }

    @Test fun theHeadersOfTheItemWinPerAddress() = runTest {
        val bridge = TlsBridge(client { respond("") }, { mapOf("cookie" to "own=$it", "X-Item" to "1", "Host" to "other", "Accept-Encoding" to "gzip") })
        bridge.ask(RANGE, "Cookie: a=b", "User-Agent: UA", path = "/v?t=1")
        val sent = asked.single().headers
        assertEquals(listOf("own=https://h:443/v?t=1", "1", null, "identity", "UA", "bytes=0-99"), listOf("Cookie", "X-Item", "Host", "Accept-Encoding", "User-Agent", "Range").map { sent[it] })
        assertEquals(1, sent.getAll("Cookie")?.size)
    }

    @Test fun aDownloadKnowsWhatDidNotArrive() = runTest {
        fun lost(answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData, client: (HttpClient) -> HttpClient = { it }) = Arrivals(::resolved).also { it.startSaving() } to client(client(answer))
        val broken = lost({ respond(ByteArray(5000)) }) { it.config { breakBodiesOff() } }
        val gone = lost({ respond("", HttpStatusCode.NotFound) })
        val unreachable = lost({ throw IOException("no") })
        val whole = lost({ respond("media") })
        for ((case, why) in listOf(broken to "broke off", gone to "answered 404", unreachable to "could not be reached", whole to null)) {
            val (arrivals, http) = case
            TlsBridge(http, arrivals = arrivals).ask(path = "/1.ts?token=secret")
            assertEquals(why?.let { "a part of the media did not arrive: h $it" }, arrivals.lost?.message)
        }
    }

    @Test fun afterALossNothingMoreIsFetched() = runTest {
        val arrivals = Arrivals(::resolved).also { it.startSaving() }
        val bridge = TlsBridge(client { respond("", HttpStatusCode.NotFound) }, arrivals = arrivals)
        assertEquals("HTTP/1.1 404 Not Found", bridge.ask().head.first())
        assertEquals("HTTP/1.1 502 Bad Gateway", bridge.ask(path = "/2").head.first())
        assertEquals(1, asked.size)
    }

    @Test fun aVariantThatWasMissingAtFirstStaysMissing() = runTest {
        val arrivals = Arrivals(::resolved)
        var there = false
        val bridge = TlsBridge(
            client {
                when (it.url.encodedPath) {
                    "/a/master" -> respond("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=9\nhigh\n#EXT-X-STREAM-INF:BANDWIDTH=1\nlow\n")
                    "/a/high" -> respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://g/high"))
                    "/high" -> if (there) respond("#EXTM3U\n") else respond("", HttpStatusCode.NotFound)
                    else -> respond("#EXTM3U\n")
                }
            },
            arrivals = arrivals,
        )
        suspend fun heads() = listOf("/a/master", "/a/high", "/a/low").map { bridge.ask(path = it).head.first() } + bridge.ask(host = "g", path = "/high").head.first()
        val before = heads()
        arrivals.startSaving()
        there = true
        assertEquals(before, heads())
        assertEquals("HTTP/1.1 404 Not Found", before.last())
        assertNull(arrivals.lost)
    }
}
