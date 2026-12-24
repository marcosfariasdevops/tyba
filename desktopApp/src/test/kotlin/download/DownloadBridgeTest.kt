package io.gitlab.marcosfariasdev.tyba.desktop.download

import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.GzipSink
import okio.Source
import okio.Timeout
import okio.buffer
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DownloadBridgeTest {
    private val asked = CopyOnWriteArrayList<Request>()
    private val served = mutableMapOf<String, Response.Builder.() -> Unit>()

    // why: the network of the app, which answers what a test serves and opens no socket
    private val network = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        asked += request
        val answer = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK").body("".toResponseBody())
        val serve = served[request.url.toString()] ?: throw IOException("nothing at ${request.url}")
        answer.apply(serve).build()
    }.build()
    private var headers: (String) -> Map<String, String> = { emptyMap() }
    private val bridge = DownloadBridge(network) { headers(it) }

    @AfterTest fun close() = bridge.close()

    private fun serve(url: String, body: String, type: String = "text/plain", more: Response.Builder.() -> Unit = {}) {
        served[url] = {
            body(body.toResponseBody(type.toMediaType()))
            more()
        }
    }

    /** What ffmpeg does with the bridge: an HTTP proxy that asks for its password. */
    private fun client(login: String = URI(bridge.address).userInfo) = OkHttpClient.Builder().followRedirects(false)
        .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", URI(bridge.address).port)))
        .proxyAuthenticator { _, response ->
            val (user, password) = login.split(":")
            response.request.newBuilder().header("Proxy-Authorization", Credentials.basic(user, password)).build().takeIf { response.request.header("Proxy-Authorization") == null }
        }.build()

    private fun <T> get(url: String, vararg headers: Pair<String, String>, read: (Response) -> T): T = client()
        .newCall(Request.Builder().url(url).apply { headers.forEach { (name, value) -> header(name, value) } }.build()).execute().use(read)

    private fun text(url: String) = get(url) { it.body.string() }

    @Test fun `an https address is handed out as http and opened as https`() {
        serve("https://cdn.example/a/b.ts?c=1", "segment")
        serve("https://cdn.example:8443/b.ts", "other port")
        serve("http://plain.example/b.ts", "plain")
        assertEquals("http://cdn.example:443/a/b.ts?c=1", bridge.url("https://cdn.example/a/b.ts?c=1"))
        assertEquals("http://plain.example/b.ts", bridge.url("http://plain.example/b.ts"))
        assertEquals("segment", text(bridge.url("https://cdn.example/a/b.ts?c=1")))
        assertEquals("other port", text(bridge.url("https://cdn.example:8443/b.ts")))
        assertEquals("plain", text("http://plain.example/b.ts"))
    }

    @Test fun `an HLS playlist keeps ffmpeg on http, at every depth`() {
        val playlist = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="https://keys.example/k?back=https://cdn.example/x"
            #EXT-X-MAP:URI="//maps.example/init.mp4"
            #EXT-X-MEDIA:TYPE=AUDIO,URI=https://audio.example/a.m3u8,NAME="x"
            #EXTINF:4,
            HTTPS://cdn.example:8443/1.ts
            relative/2.ts
            http://plain.example/3.ts
        """.trimIndent()
        val expected = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="http://keys.example:443/k?back=https://cdn.example/x"
            #EXT-X-MAP:URI="http://maps.example:443/init.mp4"
            #EXT-X-MEDIA:TYPE=AUDIO,URI=http://audio.example:443/a.m3u8,NAME="x"
            #EXTINF:4,
            http://cdn.example:8443/1.ts
            relative/2.ts
            http://plain.example/3.ts
        """.trimIndent()
        serve("https://cdn.example/master.m3u8", playlist)
        serve("https://cdn.example/relative/2.ts", "relative segment")
        serve("https://keys.example/k?back=https://cdn.example/x", "key")
        serve("https://maps.example/init.mp4", "map")
        assertEquals(expected, text(bridge.url("https://cdn.example/master.m3u8")))
        assertEquals("relative segment", text("http://cdn.example:443/relative/2.ts"))
        assertEquals("key", text("http://keys.example:443/k?back=https://cdn.example/x"))
        assertEquals("map", text("http://maps.example:443/init.mp4"))
    }

    @Test fun `a DASH manifest keeps its templates and inherited bases`() {
        val manifest = """<?xml version="1.0"?>
            <MPD><BaseURL>https://cdn.example/v/</BaseURL><Period><AdaptationSet>
            <SegmentTemplate media="https://seg.example/${'$'}RepresentationID${'$'}/${'$'}Number%05d${'$'}.m4s" initialization='i.mp4'/>
            <Representation id="v1"><BaseURL>hd/</BaseURL></Representation></AdaptationSet></Period></MPD>
        """.trimIndent()
        serve("https://cdn.example/m.mpd", manifest, "application/dash+xml")
        val expected = manifest.replace("https://cdn.example", "http://cdn.example:443").replace("https://seg.example", "http://seg.example:443")
        assertEquals(expected, text(bridge.url("https://cdn.example/m.mpd")))
    }

    @Test fun `a manifest longer than a megabyte and one sent as gzip are rewritten too`() {
        val long = "#EXTM3U\n" + "#EXTINF:4,\nhttps://cdn.example/segment.ts\n".repeat(60_000)
        serve("http://h.example/long.m3u8", long) { code(206).header("Content-Range", "bytes 0-${long.lastIndex}/${long.length}") }
        val zipped = Buffer().also { sink -> GzipSink(sink).buffer().use { it.writeUtf8("#EXTM3U\nhttps://cdn.example/1.ts\n") } }
        served["http://h.example/zipped.m3u8"] = { body(zipped.asResponseBody()).header("Content-Encoding", "gzip") }
        get("http://h.example/long.m3u8", "Range" to "bytes=0-") {
            assertEquals(200, it.code)
            assertNull(it.header("Content-Range"))
            assertEquals(long.replace("https://cdn.example", "http://cdn.example:443"), it.body.string())
        }
        assertEquals("#EXTM3U\nhttp://cdn.example:443/1.ts\n", text("http://h.example/zipped.m3u8"))
    }

    @Test fun `a redirect is handed back, and only to http and https`() {
        fun redirect(location: String): Response.Builder.() -> Unit = { code(302).header("Location", location) }
        served["https://a.example/1"] = redirect("https://b.example/2")
        served["https://a.example/2"] = redirect("/3")
        served["https://a.example/3"] = redirect("httpproxy://evil.example/")
        assertEquals("http://b.example:443/2", get(bridge.url("https://a.example/1")) { it.header("Location") })
        assertEquals("http://a.example:443/3", get(bridge.url("https://a.example/2")) { it.header("Location") })
        get(bridge.url("https://a.example/3")) {
            assertEquals(502, it.code)
            assertNull(it.header("Location"))
        }
    }

    @Test fun `media passes unchanged, with its range and cookies`() {
        val bytes = ByteArray(300_000) { (it * 7).toByte() }
        served["https://cdn.example/v.mp4"] = {
            code(206).body(bytes.toResponseBody()).header("Content-Range", "bytes 10-300009/900000").header("Accept-Ranges", "bytes")
                .header("Set-Cookie", "t=1; Path=/; Secure; HttpOnly")
        }
        get(bridge.url("https://cdn.example/v.mp4"), "Range" to "bytes=10-", "User-Agent" to "Lavf/62", "Cookie" to "c=1") {
            assertEquals(206, it.code)
            assertEquals("bytes 10-300009/900000", it.header("Content-Range"))
            assertEquals("bytes", it.header("Accept-Ranges"))
            // why: ffmpeg keeps a Secure cookie off an http address, which is what it has here
            assertEquals("t=1; Path=/; HttpOnly", it.header("Set-Cookie"))
            assertContentEquals(bytes, it.body.bytes())
        }
        val request = asked.single()
        assertEquals(listOf("bytes=10-", "Lavf/62", "c=1"), listOf("Range", "User-Agent", "Cookie").map(request::header))
        assertNull(request.header("Proxy-Authorization"))
    }

    @Test fun `the headers of the item are added per address and win`() {
        serve("https://a.example/x", "a")
        serve("https://b.example/x", "b")
        headers = { if (it.startsWith("https://a.example/")) mapOf("user-agent" to "Item/1", "Referer" to "r\r\nX: y", "Accept-Encoding" to "br", "" to "z") else emptyMap() }
        get(bridge.url("https://a.example/x"), "User-Agent" to "Lavf/62") { assertEquals("a", it.body.string()) }
        get(bridge.url("https://b.example/x"), "User-Agent" to "Lavf/62") { assertEquals("b", it.body.string()) }
        assertEquals(listOf("Item/1"), asked[0].headers("User-Agent"))
        assertEquals("rX: y", asked[0].header("Referer"))
        assertNull(asked[0].header("Accept-Encoding"))
        assertEquals("Lavf/62", asked[1].header("User-Agent"))
        assertNull(asked[1].header("Referer"))
    }

    @Test fun `it takes GET over http only, and only with its password`() {
        serve("http://h.example/x", "x")
        val refused = client(login = "tyba:wrong").newCall(Request.Builder().url("http://h.example/x").build()).execute().use { it.code }
        assertEquals(407, refused)
        assertFailsWith<IOException> { client().newCall(Request.Builder().url("https://h.example/x").build()).execute().close() }
        assertEquals(403, client().newCall(Request.Builder().url("http://h.example/x").head().build()).execute().use { it.code })
        assertTrue(asked.isEmpty())
        assertEquals("x", text("http://h.example/x"))
    }

    @Test fun `a body that breaks off does not look finished`() {
        val broken = object : Source {
            private var sent = false
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (sent) throw IOException("connection lost")
                sent = true
                sink.writeUtf8("part")
                return 4
            }
            override fun timeout() = Timeout.NONE
            override fun close() {}
        }
        served["http://h.example/live.ts"] = { body(broken.buffer().asResponseBody()) }
        assertEquals(502, get("http://h.example/missing") { it.code })
        assertFailsWith<IOException> { text("http://h.example/live.ts") }
    }

    @Test fun `closing it ends its server`() {
        serve("http://h.example/x", "x")
        assertEquals("x", text("http://h.example/x"))
        bridge.close()
        assertFailsWith<IOException> { text("http://h.example/x") }
    }
}
