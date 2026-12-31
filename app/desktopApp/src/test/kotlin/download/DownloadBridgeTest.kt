package io.gitlab.marcosfariasdev.tyba.desktop.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyAuthException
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
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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
    private fun client(login: String = URI(bridge.address).userInfo, port: Int = URI(bridge.address).port) = OkHttpClient.Builder().followRedirects(false)
        .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port)))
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
            http://plain.example/3.ts?redirect_uri=https://back.example/a
            https://cdn.example/4.ts?uri=https://back.example/a&URI=https://back.example/b&to='https://back.example/c'&s=1
            relative/5.ts?uri=https://back.example/a
        """.trimIndent()
        val expected = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="http://keys.example:443/k?back=https://cdn.example/x"
            #EXT-X-MAP:URI="http://maps.example:443/init.mp4"
            #EXT-X-MEDIA:TYPE=AUDIO,URI=http://audio.example:443/a.m3u8,NAME="x"
            #EXTINF:4,
            http://cdn.example:8443/1.ts
            relative/2.ts
            http://plain.example/3.ts?redirect_uri=https://back.example/a
            http://cdn.example:443/4.ts?uri=https://back.example/a&URI=https://back.example/b&to='https://back.example/c'&s=1
            relative/5.ts?uri=https://back.example/a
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

    // why: ffmpeg takes such a timeline for one segment, or for the wrong number of them
    @Test fun `a DASH timeline without an end gets one`() {
        val manifest = "<MPD mediaPresentationDuration=\"PT40S\"><Period><AdaptationSet><SegmentTemplate media=\"${'$'}Number${'$'}.m4s\"><SegmentTimeline><S d=\"4\" r=\"-1\"/></SegmentTimeline></SegmentTemplate><Representation id=\"1\"/></AdaptationSet></Period></MPD>"
        serve("https://cdn.example/m.mpd", manifest)
        assertEquals(manifest.replace("-1", "9"), text(bridge.url("https://cdn.example/m.mpd")))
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

    // why: #1668, an encrypted segment starts with any byte, and one taken for a manifest loses its place in the file
    @Test fun `a part of a file and a body that only looks like a manifest pass as they were sent`() {
        val parts = listOf("<\u0001\u0002https://cdn.example/a", "#EXTM3U\nhttps://cdn.example/a", "<?xml https://cdn.example/a")
        for (part in parts) {
            served["http://h.example/s.ts"] = { code(206).header("Content-Range", "bytes 100-${99 + part.length}/9000").body(part.toResponseBody()) }
            get("http://h.example/s.ts", "Range" to "bytes=100-${99 + part.length}") {
                assertEquals(206, it.code)
                assertEquals("bytes 100-${99 + part.length}/9000", it.header("Content-Range"))
                assertEquals(part, it.body.string())
            }
        }
        served["http://h.example/start.ts"] = { code(206).header("Content-Range", "bytes 0-${parts[1].lastIndex}/9000").body(parts[1].toResponseBody()) }
        assertEquals(206 to parts[1], get("http://h.example/start.ts") { it.code to it.body.string() })
        serve("http://h.example/whole.ts", parts[0])
        assertEquals(parts[0], text("http://h.example/whole.ts"))
        served["http://h.example/zipped.ts"] = { body(parts[0].toResponseBody()).header("Content-Encoding", "gzip") }
        assertEquals("gzip" to parts[0].length.toLong(), get("http://h.example/zipped.ts", "Accept-Encoding" to "identity") { it.header("Content-Encoding") to it.body.contentLength() })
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

    @Test fun `media passes unchanged, with its range`() {
        val bytes = ByteArray(300_000) { (it * 7).toByte() }
        served["https://cdn.example/v.mp4"] = {
            code(206).body(bytes.toResponseBody()).header("Content-Range", "bytes 10-300009/900000").header("Accept-Ranges", "bytes")
        }
        get(bridge.url("https://cdn.example/v.mp4"), "Range" to "bytes=10-", "User-Agent" to "Lavf/62") {
            assertEquals(206, it.code)
            assertEquals("bytes 10-300009/900000", it.header("Content-Range"))
            assertEquals("bytes", it.header("Accept-Ranges"))
            assertContentEquals(bytes, it.body.bytes())
        }
        val request = asked.single()
        assertEquals(listOf("bytes=10-", "Lavf/62"), listOf("Range", "User-Agent").map(request::header))
        assertNull(request.header("Proxy-Authorization"))
    }

    // why: ffmpeg sees http where the address is https, so it cannot tell which of them may have a Secure cookie
    @Test fun `cookies stay in the bridge and go only where they belong`() {
        served["https://a.example/login"] = {
            addHeader("Set-Cookie", "host=1; Path=/; Secure; HttpOnly").addHeader("Set-Cookie", "all=1; Domain=a.example; Path=/; Secure")
                .addHeader("Set-Cookie", "plain=1; Path=/").addHeader("Set-Cookie", "old=1; Path=/; Max-Age=0").addHeader("Set-Cookie", "foreign=1; Domain=b.example")
        }
        served["http://a.example/login"] = { addHeader("Set-Cookie", "host=2; Path=/").addHeader("Set-Cookie", "plain=2; Path=/") }
        val asks = listOf("https://a.example/x", "http://a.example/x", "https://sub.a.example/x", "http://sub.a.example/x", "https://b.example/x")
        asks.forEach { serve(it, "x") }
        assertNull(get(bridge.url("https://a.example/login")) { it.header("Set-Cookie") })
        fun sent(url: String): String? {
            get(bridge.url(url), "Cookie" to "ffmpeg=1") { it.body.string() }
            return asked.last().header("Cookie")
        }
        assertEquals(listOf("host=1; all=1; plain=1", "plain=1", "all=1", null, null), asks.map(::sent))
        text("http://a.example/login")
        assertEquals("host=1; all=1; plain=2", sent("https://a.example/x"))
        headers = { mapOf("Cookie" to "session=1") }
        assertEquals("session=1", sent("https://a.example/x"))
    }

    @Test fun `an item that is not on the web is not handed out`() {
        listOf("tcp://127.0.0.1:9/x", "rtsp://h.example/x", "file:///etc/hosts", "crypto:http://h.example/x", "/etc/hosts").forEach { url ->
            assertFailsWith<IOException>(url) { bridge.url(url) }
        }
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
        // why: ffmpeg starts again with the password only at the offset the 407 names
        val ranged = OkHttpClient.Builder().proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", URI(bridge.address).port))).build()
            .newCall(Request.Builder().url("http://h.example/x").header("Range", "bytes=500-999").build())
        assertEquals(407 to "bytes 500-500", ranged.execute().use { it.code to it.header("Content-Range") })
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
        assertEquals(502 to "Bad Gateway", get("http://h.example/missing") { it.code to it.message })
        served["http://h.example/login"] = { throw ProxyAuthException("SOCKS authentication failed") }
        assertEquals(502 to "Proxy Authentication Failed", get("http://h.example/login") { it.code to it.message })
        assertNull(bridge.lost)
        bridge.startSaving()
        assertFailsWith<IOException> { text("http://h.example/live.ts") }
        assertTrue("h.example" in assertNotNull(bridge.lost).message.orEmpty())
    }

    // why: #1668, ffmpeg skips a segment it cannot open and ends well, so the file would be saved with a hole
    @Test fun `a segment that does not arrive is known, and one that comes on a second try is not lost`() {
        var tries = 0
        served["https://cdn.example/busy.ts"] = { if (++tries == 1) code(503) else body("segment".toResponseBody()) }
        listOf("", "?token=secret").forEach { served["https://cdn.example/gone.ts$it"] = { code(404) } }
        serve("https://cdn.example/next.ts", "next")
        assertEquals(404, get(bridge.url("https://cdn.example/gone.ts")) { it.code })
        bridge.startSaving()
        assertEquals("segment", text(bridge.url("https://cdn.example/busy.ts")))
        assertNull(bridge.lost)
        assertEquals(404, get(bridge.url("https://cdn.example/gone.ts?token=secret")) { it.code })
        val lost = assertNotNull(bridge.lost).message.orEmpty()
        assertTrue("cdn.example" in lost && "404" in lost && "secret" !in lost, lost)
        // why: the file is no good any more, so the rest is not worth the traffic
        assertEquals(502, get(bridge.url("https://cdn.example/next.ts")) { it.code })
    }

    @Test fun `a variant that was missing when the streams were chosen stays missing, and one that goes missing is a loss`() {
        serve("https://h.example/master.m3u8", "#EXTM3U\n#EXT-X-MEDIA:TYPE=VIDEO,GROUP-ID=\"v\",NAME=\"v\",URI=\"\"\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"a\",NAME=\"a\",URI=\"audio.m3u8\"\n#EXT-X-STREAM-INF:BANDWIDTH=9\nhigh.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=1\nlow.m3u8\n")
        served["https://h.example/high.m3u8"] = { code(302).header("Location", "https://cdn.example/high.m3u8") }
        served["https://cdn.example/high.m3u8"] = { code(404) }
        serve("https://h.example/low.m3u8", "#EXTM3U\n")
        serve("https://h.example/audio.m3u8", "#EXTM3U\n")
        val all = listOf("https://h.example/master.m3u8", "https://h.example/high.m3u8", "https://cdn.example/high.m3u8", "https://h.example/low.m3u8", "https://h.example/audio.m3u8").map(bridge::url)
        fun codes() = all.map { url -> get(url) { it.code } }
        assertEquals(listOf(200, 302, 404, 200, 200), codes())
        bridge.startSaving()
        serve("https://cdn.example/high.m3u8", "#EXTM3U\n")
        assertEquals(listOf(200, 302, 404, 200, 200), codes())
        assertNull(bridge.lost)
        served["https://h.example/audio.m3u8"] = { code(404) }
        codes()
        assertNotNull(bridge.lost)
    }

    // why: ffmpeg counts one segment too many when a DASH template gives a duration, and a track may end a little before the others
    @Test fun `the segments past the end of a DASH template are no loss, one missing in the middle is`() {
        fun lost(manifest: String, vararg missing: Int): Boolean = DownloadBridge(network) { emptyMap() }.use { bridge ->
            fun get(url: String) = client(URI(bridge.address).userInfo, URI(bridge.address).port).newCall(Request.Builder().url(bridge.url(url)).build()).execute().close()
            serve("https://h.example/m.mpd", manifest)
            get("https://h.example/m.mpd")
            bridge.startSaving()
            for (n in 1..6) {
                for (track in listOf("v0", "a1")) {
                    served["https://h.example/$track-$n.m4s"] = { code(if (track == "v0" && n in missing) 404 else 200) }
                    get("https://h.example/$track-$n.m4s")
                }
            }
            bridge.lost != null
        }
        val counted = "<?xml version=\"1.0\"?><MPD><SegmentTemplate timescale=\"1\" duration=\"4\" media=\"v\"/></MPD>"
        assertEquals(listOf(false, false, false, true, true), listOf(lost(counted), lost(counted, 6), lost(counted, 5, 6), lost(counted, 4, 5, 6), lost(counted, 3)))
        assertTrue(lost("<MPD><SegmentTemplate media=\"v\"><SegmentTimeline><S d=\"4\" r=\"5\"/></SegmentTimeline></SegmentTemplate></MPD>", 6))
    }

    // why: #1671, ffprobe asks for every segment of a playlist, and three tries for each of a thousand take a quarter of an hour
    @Test fun `a server that keeps failing is not asked again, until it answers`() {
        fun triesFor(name: String): Int {
            val before = asked.size
            get(bridge.url("https://cdn.example/$name")) { it.code }
            return asked.size - before
        }
        for (n in 1..6) served["https://cdn.example/$n.ts"] = { if (n % 2 == 0) code(503) else throw IOException("refused") }
        assertEquals(listOf(3, 3, 3, 1, 1, 1), (1..6).map { triesFor("$it.ts") })
        served["https://cdn.example/none.ts"] = { code(404) }
        served["https://other.example/1.ts"] = { code(500) }
        assertEquals(502, get(bridge.url("https://other.example/2.ts")) { it.code })
        assertEquals(listOf(1, 3), listOf(triesFor("none.ts"), triesFor("1.ts")))
    }

    @Test fun `a server that is busy is asked again when it says`() {
        val tries = mutableMapOf<String, Int>()
        fun busy(code: Int, after: String?): Response.Builder.() -> Unit = {
            val url = asked.last().url.toString()
            if (tries.merge(url, 1, Int::plus) == 1) code(code).apply { after?.let { header("Retry-After", it) } } else body("segment".toResponseBody())
        }
        served["https://cdn.example/1.ts"] = busy(429, "1")
        served["https://cdn.example/2.ts"] = busy(408, null)
        served["https://cdn.example/3.ts"] = busy(503, "Wed, 21 Oct 2015 07:28:00 GMT")
        served["https://cdn.example/4.ts"] = busy(429, "3600")
        bridge.startSaving()
        val began = System.nanoTime()
        assertEquals("segment", text(bridge.url("https://cdn.example/1.ts")))
        assertTrue(System.nanoTime() - began >= 1_000_000_000)
        assertEquals(listOf("segment", "segment"), listOf(2, 3).map { text(bridge.url("https://cdn.example/$it.ts")) })
        assertNull(bridge.lost)
        // why: longer than ffmpeg waits, so the attempt ends and the queue comes back later
        assertEquals(429, get(bridge.url("https://cdn.example/4.ts")) { it.code })
        assertEquals(1, tries["https://cdn.example/4.ts"])
        assertTrue("429" in assertNotNull(bridge.lost).message.orEmpty())
    }

    @Test fun `closing it ends a wait for a busy server`() {
        served["https://cdn.example/1.ts"] = { code(429).header("Retry-After", "40") }
        val wait = thread { val _ = runCatching { text(bridge.url("https://cdn.example/1.ts")) } }
        while (asked.isEmpty()) Thread.sleep(10)
        bridge.close()
        wait.join(10_000)
        assertFalse(wait.isAlive)
        assertEquals(1, asked.size)
    }

    // why: ffmpeg opens every variant and rendition to see what is in it, and reads on only what it saves
    @Test fun `a variant that is not saved may lack its first segment`() {
        serve("https://h.example/master.m3u8", "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=9\nhigh.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=1\nlow.m3u8\n")
        for (name in listOf("high", "low")) {
            serve("https://h.example/$name.m3u8", "#EXTM3U\n" + (1..4).joinToString("") { "#EXTINF:4,\n$name$it.ts\n" } + "#EXT-X-ENDLIST\n")
            for (n in 1..4) serve("https://h.example/$name$n.ts", "$name$n")
        }
        served["https://h.example/high1.ts"] = { code(404) }
        fun codes(vararg names: String) = names.map { name -> get(bridge.url("https://h.example/$name")) { it.code } }
        bridge.startSaving()
        codes("master.m3u8", "high.m3u8", "low.m3u8")
        assertEquals(listOf(404, 200, 200, 200), codes("high1.ts", "high2.ts", "low1.ts", "low2.ts"))
        bridge.streamsChosen()
        assertEquals(listOf(200, 200), codes("low3.ts", "low4.ts"))
        assertNull(bridge.finish())
        codes("high3.ts")
        assertNotNull(bridge.finish())
    }

    @Test fun `a part of a file is cut out when the server sends all of it`() {
        val file = ByteArray(300_000) { (it * 7).toByte() }
        served["https://cdn.example/v.mp4"] = { body(file.toResponseBody()).header("Accept-Ranges", "none") }
        fun part(range: String, url: String = "https://cdn.example/v.mp4") = get(bridge.url(url), "Range" to range) { Triple(it.code, it.header("Content-Range"), it.body.bytes()) }
        bridge.startSaving()
        val (code, range, bytes) = part("bytes=100000-199999")
        assertEquals(206 to "bytes 100000-199999/300000", code to range)
        assertContentEquals(file.copyOfRange(100_000, 200_000), bytes)
        assertContentEquals(file.copyOfRange(250_000, 300_000), part("bytes=250000-").third)
        assertContentEquals(file.copyOfRange(299_000, 300_000), part("bytes=299000-400000").third)
        assertEquals(200, part("bytes=0-99").first)
        // why: a body of no known length
        served["https://cdn.example/w.mp4"] = { body(Buffer().write(file).asResponseBody()) }
        assertContentEquals(file.copyOfRange(1000, 1100), part("bytes=1000-1099", "https://cdn.example/w.mp4").third)
        assertContentEquals(file.copyOfRange(299_000, 300_000), part("bytes=299000-", "https://cdn.example/w.mp4").third)
        assertNull(bridge.lost)
    }

    // why: ffmpeg skips a segment it does not get in full, so what cannot be cut out has to count
    @Test fun `a part that cannot be cut out is a loss`() {
        val zeros = object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long = byteCount.also { sink.write(ByteArray(it.toInt())) }
            override fun timeout() = Timeout.NONE
            override fun close() {}
        }
        val cases = mapOf<String, Response.Builder.() -> Unit>(
            "bytes=300000000-300000009" to { body(zeros.buffer().asResponseBody(contentLength = 400_000_000)) },
            "bytes=10-19" to { body("short".toResponseBody()) },
            "bytes=3-9" to { body(Buffer().writeUtf8("short").asResponseBody()) },
            "bytes=2-3" to { body("short".toResponseBody()).header("Content-Encoding", "br") },
            "bytes=1-2" to { code(206).header("Content-Range", "bytes 0-1/5").body("sh".toResponseBody()) },
        )
        for ((range, answer) in cases) {
            served["https://cdn.example/v.mp4"] = answer
            DownloadBridge(network) { emptyMap() }.use { bridge ->
                bridge.startSaving()
                val client = client(URI(bridge.address).userInfo, URI(bridge.address).port)
                val _ = runCatching { client.newCall(Request.Builder().url(bridge.url("https://cdn.example/v.mp4")).header("Range", range).build()).execute().use { it.body.bytes() } }
                assertNotNull(bridge.lost, range)
            }
        }
    }

    // why: okio throws a NullPointerException, not an IOException, on a gzip header with a checksum over an empty extra field
    @Test fun `damaged gzip is a loss`() {
        val header = byteArrayOf(0x1f, 0x8b.toByte(), 8, 6, 0, 0, 0, 0, 0, 0, 0, 0)
        served["https://cdn.example/1.ts"] = { body(header.toResponseBody()).header("Content-Encoding", "gzip") }
        bridge.startSaving()
        assertContentEquals(header, get(bridge.url("https://cdn.example/1.ts"), "Accept-Encoding" to "identity") { it.body.bytes() })
        assertTrue("or damaged gzip" in assertNotNull(bridge.lost).message.orEmpty())
    }

    @Test fun `a body whose reader fails in any way is a loss`() {
        val broken = object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long = throw NullPointerException("head")
            override fun timeout() = Timeout.NONE
            override fun close() {}
        }
        served["https://cdn.example/1.ts"] = { body(broken.buffer().asResponseBody()) }
        bridge.startSaving()
        assertFailsWith<IOException> { text(bridge.url("https://cdn.example/1.ts")) }
        assertNotNull(bridge.lost)
    }

    @Test fun `closing it ends its server`() {
        serve("http://h.example/x", "x")
        assertEquals("x", text("http://h.example/x"))
        bridge.close()
        assertFailsWith<IOException> { text("http://h.example/x") }
    }
}
