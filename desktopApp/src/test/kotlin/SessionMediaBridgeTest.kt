package io.gitlab.marcosfariasdev.tyba.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.gitlab.marcosfariasdev.tyba.desktop.player.edlOf
import io.gitlab.marcosfariasdev.tyba.desktop.player.hlsOpenPath
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionMediaBridgeTest {
    @Test
    fun `rewrites complete ranged playlists and unquoted audio routes`() {
        val master = "#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=main,URI=https://example.org/audio.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=100,AUDIO=main\nvideo.m3u8"
        LocalServer { ex ->
            ex.respond(206, master, mapOf("Content-Range" to "bytes 0-${master.lastIndex}/${master.length}"))
        }.use { upstream ->
            SessionMediaBridge(OkHttpClient(), { emptyMap() }).use { bridge ->
                val url = bridge.url(upstream.url("/master.m3u8"))
                val request = Request.Builder().url(url).header("Range", "bytes=0-").build()
                OkHttpClient().newCall(request).execute().use { response ->
                    assertEquals(200, response.code)
                    assertNull(response.header("Content-Range"))
                    val playlist = response.body.string()
                    val audio = attribute(playlist, "URI")
                    val video = playlist.lines().last()
                    fun select(text: String) = hlsOpenPath(text, url, "max", null, false, bridge::owns)
                    assertTrue(bridge.owns(video))
                    assertTrue(bridge.owns(audio))
                    assertEquals(edlOf(video, audio), select(playlist))
                    val unknown = "${originOf(url)}/r/unregistered"
                    assertNull(select(playlist.replace(video, unknown)))
                    assertNull(select(playlist.replace(audio, unknown)))
                }
            }
        }
    }

    @Test
    fun `preserves HEAD length and routes unlabelled manifests`() {
        LocalServer { ex ->
            if (ex.requestMethod == "HEAD") {
                ex.responseHeaders.set("Content-Length", "1234")
                ex.sendResponseHeaders(200, -1)
            } else {
                ex.respond(200, "#EXTM3U\nhttps://example.org/video.ts", mapOf("Content-Type" to "text/plain"))
            }
        }.use { upstream ->
            SessionMediaBridge(OkHttpClient(), { emptyMap() }).use { bridge ->
                val url = bridge.url(upstream.url("/watch"))
                val head = Request.Builder().url(url).head().build()
                OkHttpClient().newCall(head).execute().use { assertEquals("1234", it.header("Content-Length")) }
                assertEquals(originOf(url), originOf(getText(url).substringAfter('\n')))
                OkHttpClient().newCall(Request.Builder().url(url).build()).execute().use { assertEquals("application/vnd.apple.mpegurl", it.header("Content-Type")) }
            }
        }
    }

    @Test
    fun `forwards Range and streams the 206 response`() {
        val payload = ByteArray(100) { it.toByte() }
        val upstream = LocalServer { ex ->
            when (ex.header("Range")) {
                "bytes=10-19" -> ex.respond(
                    206,
                    payload.copyOfRange(10, 20),
                    mapOf(
                        "Content-Type" to "video/mp4",
                        "Content-Range" to "bytes 10-19/100",
                        "Accept-Ranges" to "bytes",
                    ),
                )

                else -> ex.respond(400, "missing Range")
            }
        }
        upstream.use {
            SessionMediaBridge(OkHttpClient(), { emptyMap() }).use { bridge ->
                val url = bridge.url(upstream.url("/video.bin"))
                val response = OkHttpClient().newCall(
                    Request.Builder().url(url).header("Range", "bytes=10-19").build(),
                ).execute()
                response.use { r ->
                    assertEquals(206, r.code)
                    assertEquals("bytes 10-19/100", r.header("Content-Range"))
                    assertContentEquals(payload.copyOfRange(10, 20), r.body.bytes())
                }
                assertEquals("bytes=10-19", upstream.requests.single().header("Range"))
            }
        }
    }

    /** A file of [payload] whose server answers 403 to a range with no end, as googlevideo.com does; [cut] ends an answer from that byte on. */
    private fun boundedServer(payload: ByteArray, total: String = "${payload.size}", cut: Int = Int.MAX_VALUE) = LocalServer { ex ->
        val (from, to) = Regex("bytes=(\\d+)-(\\d*)").matchEntire(ex.header("Range").orEmpty())!!.destructured
        when {
            to.isEmpty() && total != "*" -> ex.respond(403, "no")

            from.toInt() >= cut -> ex.respond(404, "gone")

            else -> {
                val last = minOf(to.toIntOrNull() ?: payload.lastIndex, payload.lastIndex)
                ex.respond(206, payload.copyOfRange(from.toInt(), last + 1), mapOf("Content-Type" to "video/mp4", "Content-Range" to "bytes $from-$last/$total"))
            }
        }
    }

    private fun SessionMediaBridge.askFrom(url: String, from: Int) = OkHttpClient().newCall(Request.Builder().url(url(url)).header("Range", "bytes=$from-").build()).execute()

    @Test
    fun `asks for an open range in bounded parts and answers with the whole of it`() {
        val payload = ByteArray(25) { it.toByte() }
        boundedServer(payload).use { upstream ->
            SessionMediaBridge(OkHttpClient(), { emptyMap() }, partBytes = 10).use { bridge ->
                bridge.askFrom(upstream.url("/v.mp4"), 3).use { r ->
                    assertEquals(206, r.code)
                    assertEquals("bytes 3-24/25", r.header("Content-Range"))
                    assertEquals("22", r.header("Content-Length"))
                    assertContentEquals(payload.copyOfRange(3, 25), r.body.bytes())
                }
                assertEquals(listOf("bytes=3-12", "bytes=13-22", "bytes=23-24"), upstream.requests.map { it.header("Range") })
            }
        }
    }

    @Test
    fun `a part that does not come leaves the answer short`() {
        boundedServer(ByteArray(25), cut = 10).use { upstream ->
            SessionMediaBridge(OkHttpClient(), { emptyMap() }, partBytes = 10).use { bridge ->
                bridge.askFrom(upstream.url("/v.mp4"), 0).use { r -> assertFailsWith<IOException> { r.body.bytes() } }
            }
        }
    }

    @Test
    fun `a file of unknown size is asked for as mpv asked`() {
        val payload = ByteArray(25) { it.toByte() }
        boundedServer(payload, total = "*").use { upstream ->
            SessionMediaBridge(OkHttpClient(), { emptyMap() }, partBytes = 10).use { bridge ->
                bridge.askFrom(upstream.url("/v.mp4"), 0).use { r -> assertContentEquals(payload, r.body.bytes()) }
                assertEquals("bytes=0-", upstream.requests.last().header("Range"))
            }
        }
    }

    @Test
    fun `streams response chunks before the upstream finishes`() {
        val release = CountDownLatch(1)
        val timedOut = AtomicBoolean(false)
        val upstream = LocalServer { ex ->
            ex.responseHeaders.add("Content-Type", "application/octet-stream")
            ex.sendResponseHeaders(200, 0)
            val out = ex.responseBody
            try {
                out.write("first-".toByteArray())
                out.flush()
                if (!release.await(5, TimeUnit.SECONDS)) timedOut.set(true)
                out.write("second".toByteArray())
                out.flush()
            } finally {
                out.close()
            }
        }
        upstream.use {
            SessionMediaBridge(OkHttpClient(), { emptyMap() }).use { bridge ->
                val url = bridge.url(upstream.url("/stream.bin"))
                try {
                    OkHttpClient().newCall(Request.Builder().url(url).build()).execute().use { r ->
                        assertEquals(200, r.code)
                        val source = r.body.source()
                        val first = source.readByteArray(6)
                        release.countDown()
                        val rest = source.readUtf8()
                        assertContentEquals("first-".toByteArray(), first)
                        assertEquals("second", rest)
                    }
                } finally {
                    release.countDown()
                }
                assertTrue(!timedOut.get(), "bridge buffered the body until the upstream closed")
            }
        }
    }

    @Test
    fun `resolves headers on every redirect hop without carrying earlier secrets`() {
        lateinit var first: LocalServer
        lateinit var second: LocalServer
        first = LocalServer { ex ->
            when (ex.requestURI.path) {
                "/start" -> ex.redirect(second.url("/middle"))
                "/final" -> ex.respond(200, "done")
                else -> ex.respond(404, "not found")
            }
        }
        second = LocalServer { ex ->
            if (ex.requestURI.path == "/middle") ex.redirect(first.url("/final")) else ex.respond(404, "not found")
        }
        val startUrl = first.url("/start")
        val middleUrl = second.url("/middle")
        val finalUrl = first.url("/final")
        val resolved = CopyOnWriteArrayList<String>()
        val headersFor: (String) -> Map<String, String> = { url ->
            resolved += url
            when (URI(url).path) {
                "/start" -> mapOf("Cookie" to "first=secret", "Authorization" to "Bearer first", "X-Hop" to "one")
                "/middle" -> mapOf("Cookie" to "second=secret", "X-Hop" to "two")
                "/final" -> mapOf("X-Hop" to "three")
                else -> emptyMap()
            }
        }
        first.use {
            second.use {
                SessionMediaBridge(OkHttpClient(), headersFor).use { bridge ->
                    val url = bridge.url(startUrl)
                    OkHttpClient().newCall(Request.Builder().url(url).build()).execute().use { r ->
                        assertEquals(200, r.code)
                        assertEquals("done", r.body.string())
                    }
                }
            }
        }
        assertEquals(listOf(startUrl, middleUrl, finalUrl), resolved.toList())
        val start = first.requests.single { it.path == "/start" }
        assertEquals("first=secret", start.header("Cookie"))
        assertEquals("Bearer first", start.header("Authorization"))
        assertEquals("one", start.header("X-Hop"))
        val middle = second.requests.single { it.path == "/middle" }
        assertEquals("second=secret", middle.header("Cookie"))
        assertNull(middle.header("Authorization"))
        assertEquals("two", middle.header("X-Hop"))
        val final = first.requests.single { it.path == "/final" }
        assertNull(final.header("Cookie"))
        assertNull(final.header("Authorization"))
        assertEquals("three", final.header("X-Hop"))
    }

    @Test
    fun `rewrites HLS relative key and segment against the final URL`() {
        val manifest = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:4
            #EXT-X-KEY:METHOD=AES-128,URI="../keys/key.bin",IV=0x00000000000000000000000000000001
            #EXTINF:4.0,
            segments/000.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        lateinit var upstream: LocalServer
        upstream = LocalServer { ex ->
            when (ex.requestURI.path) {
                "/start/master.m3u8" -> ex.redirect(upstream.url("/final/path/index.m3u8"))
                "/final/path/index.m3u8" -> ex.respond(200, manifest, mapOf("Content-Type" to "application/vnd.apple.mpegurl"))
                "/final/keys/key.bin" -> ex.respond(200, "KEY")
                "/final/path/segments/000.ts" -> ex.respond(200, "SEGMENT")
                else -> ex.respond(404, "not found")
            }
        }
        val headersFor: (String) -> Map<String, String> = { url ->
            when {
                url.endsWith("/final/path/index.m3u8") -> mapOf("X-Content" to "manifest")
                url.endsWith("/final/keys/key.bin") -> mapOf("X-Content" to "key")
                url.endsWith("/final/path/segments/000.ts") -> mapOf("X-Content" to "segment")
                else -> emptyMap()
            }
        }
        upstream.use {
            SessionMediaBridge(OkHttpClient(), headersFor).use { bridge ->
                val manifestUrl = bridge.url(upstream.url("/start/master.m3u8"))
                val bridgeOrigin = originOf(manifestUrl)
                val rewritten = OkHttpClient().newCall(Request.Builder().url(manifestUrl).build()).execute().use { r ->
                    assertEquals(200, r.code)
                    r.body.string()
                }
                assertTrue(rewritten.contains("METHOD=AES-128"))
                val key = Regex("#EXT-X-KEY:[^\\r\\n]*URI=\"([^\"]+)\"").find(rewritten)?.groupValues?.get(1)
                    ?: error("manifest has no key URI: $rewritten")
                val segment = rewritten.lineSequence().map { it.trim() }.first { it.isNotEmpty() && !it.startsWith("#") }
                val keyUrl = URI(manifestUrl).resolve(key).toString()
                val segmentUrl = URI(manifestUrl).resolve(segment).toString()
                assertEquals(bridgeOrigin, originOf(keyUrl), "key URI must go through the bridge: $key")
                assertEquals(bridgeOrigin, originOf(segmentUrl), "segment URI must go through the bridge: $segment")
                assertEquals("KEY", getText(keyUrl))
                assertEquals("SEGMENT", getText(segmentUrl))
            }
        }
        assertEquals("manifest", upstream.requests.single { it.path == "/final/path/index.m3u8" }.header("X-Content"))
        assertEquals("key", upstream.requests.single { it.path == "/final/keys/key.bin" }.header("X-Content"))
        assertEquals("segment", upstream.requests.single { it.path == "/final/path/segments/000.ts" }.header("X-Content"))
    }

    @Test
    fun `rewrites HLS absolute and relative variants`() {
        val masterBody = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=1280000,RESOLUTION=1280x720
            MEDIA_URL
            #EXT-X-STREAM-INF:BANDWIDTH=640000,RESOLUTION=640x360
            low/index.m3u8
        """.trimIndent()
        val mediaPlaylist = "#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:4.0,\nsegment.ts\n#EXT-X-ENDLIST"
        lateinit var master: LocalServer
        lateinit var media: LocalServer
        media = LocalServer { ex ->
            if (ex.requestURI.path == "/abs/high.m3u8") {
                ex.respond(200, mediaPlaylist, mapOf("Content-Type" to "application/vnd.apple.mpegurl"))
            } else {
                ex.respond(404, "not found")
            }
        }
        master = LocalServer { ex ->
            when (ex.requestURI.path) {
                "/live/master.m3u8" -> ex.respond(
                    200,
                    masterBody.replace("MEDIA_URL", media.url("/abs/high.m3u8?token=xyz")),
                    mapOf("Content-Type" to "application/vnd.apple.mpegurl"),
                )

                "/live/low/index.m3u8" -> ex.respond(200, mediaPlaylist, mapOf("Content-Type" to "application/vnd.apple.mpegurl"))

                else -> ex.respond(404, "not found")
            }
        }
        val headersFor: (String) -> Map<String, String> = { url ->
            when {
                url.startsWith(media.url("/abs/high.m3u8")) -> mapOf("X-Variant" to "high")
                url.endsWith("/live/low/index.m3u8") -> mapOf("X-Variant" to "low")
                else -> emptyMap()
            }
        }
        master.use {
            media.use {
                SessionMediaBridge(OkHttpClient(), headersFor).use { bridge ->
                    val masterUrl = bridge.url(master.url("/live/master.m3u8"))
                    val bridgeOrigin = originOf(masterUrl)
                    val rewritten = getText(masterUrl)
                    val variants = rewritten.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
                    assertEquals(2, variants.size, "master did not keep both variants: $rewritten")
                    val highUrl = URI(masterUrl).resolve(variants[0]).toString()
                    val lowUrl = URI(masterUrl).resolve(variants[1]).toString()
                    assertEquals(bridgeOrigin, originOf(highUrl), "absolute variant must go through the bridge: ${variants[0]}")
                    assertEquals(bridgeOrigin, originOf(lowUrl), "relative variant must go through the bridge: ${variants[1]}")
                    assertTrue(getText(highUrl).startsWith("#EXTM3U"))
                    assertTrue(getText(lowUrl).startsWith("#EXTM3U"))
                }
            }
        }
        val high = media.requests.single { it.path == "/abs/high.m3u8" }
        assertEquals("token=xyz", high.query)
        assertEquals("high", high.header("X-Variant"))
        assertEquals("low", master.requests.single { it.path == "/live/low/index.m3u8" }.header("X-Variant"))
    }

    @Test
    fun `rewrites DASH BaseURL and SegmentTemplate against the final URL`() {
        val manifest = """
            <?xml version="1.0" encoding="UTF-8"?>
            <MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" mediaPresentationDuration="PT8S" minBufferTime="PT2S">
              <Period>
                <AdaptationSet mimeType="video/mp4">
                  <Representation id="v1" bandwidth="500000" width="640" height="360">
                    <BaseURL>media/</BaseURL>
                    <SegmentTemplate timescale="1000" duration="4000" initialization="init-${'$'}RepresentationID${'$'}.mp4" media="seg-${'$'}Number${'$'}.m4s" startNumber="1"/>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        lateinit var upstream: LocalServer
        upstream = LocalServer { ex ->
            when (ex.requestURI.path) {
                "/dash/start.mpd" -> ex.redirect(upstream.url("/dash/final/manifest.mpd"))
                "/dash/final/manifest.mpd" -> ex.respond(200, manifest, mapOf("Content-Type" to "application/dash+xml"))
                "/dash/final/media/init-v1.mp4" -> ex.respond(200, "INIT")
                "/dash/final/media/seg-1.m4s" -> ex.respond(200, "SEG1")
                else -> ex.respond(404, "not found")
            }
        }
        val headersFor: (String) -> Map<String, String> = { url ->
            when {
                url.endsWith("/dash/final/manifest.mpd") -> mapOf("X-Dash" to "manifest")
                url.endsWith("/dash/final/media/init-v1.mp4") -> mapOf("X-Dash" to "init")
                url.endsWith("/dash/final/media/seg-1.m4s") -> mapOf("X-Dash" to "segment")
                else -> emptyMap()
            }
        }
        upstream.use {
            SessionMediaBridge(OkHttpClient(), headersFor).use { bridge ->
                val manifestUrl = bridge.url(upstream.url("/dash/start.mpd"))
                val bridgeOrigin = originOf(manifestUrl)
                val rewritten = getText(manifestUrl)
                val base = Regex("<BaseURL>([^<]+)</BaseURL>").find(rewritten)?.groupValues?.get(1)?.trim()
                    ?: error("manifest has no BaseURL: $rewritten")
                val template = Regex("<SegmentTemplate\\b[^>]*>").find(rewritten)?.value
                    ?: error("manifest has no SegmentTemplate: $rewritten")
                val initialization = attribute(template, "initialization").replace("\$RepresentationID\$", "v1")
                val media = attribute(template, "media").replace("\$Number\$", "1")
                val baseUrl = URI(manifestUrl).resolve(base).toString()
                val initUrl = URI(baseUrl).resolve(initialization).toString()
                val segmentUrl = URI(baseUrl).resolve(media).toString()
                assertEquals(bridgeOrigin, originOf(baseUrl), "BaseURL must go through the bridge: $base")
                assertEquals(bridgeOrigin, originOf(initUrl), "initialization must go through the bridge: $initialization")
                assertEquals(bridgeOrigin, originOf(segmentUrl), "segment must go through the bridge: $media")
                assertEquals("INIT", getText(initUrl))
                assertEquals("SEG1", getText(segmentUrl))
            }
        }
        assertEquals("manifest", upstream.requests.single { it.path == "/dash/final/manifest.mpd" }.header("X-Dash"))
        assertEquals("init", upstream.requests.single { it.path == "/dash/final/media/init-v1.mp4" }.header("X-Dash"))
        assertEquals("segment", upstream.requests.single { it.path == "/dash/final/media/seg-1.m4s" }.header("X-Dash"))
    }

    @Test
    fun `rejects loopback requests for unregistered URLs`() {
        val upstream = LocalServer { ex -> ex.respond(200, "upstream") }
        upstream.use {
            SessionMediaBridge(OkHttpClient(), { emptyMap() }).use { bridge ->
                val known = bridge.url(upstream.url("/known"))
                val unknown = "${originOf(known)}/${UUID.randomUUID()}"
                OkHttpClient().newCall(Request.Builder().url(unknown).build()).execute().use { r ->
                    assertTrue(r.code in 400..499, "expected a 4xx rejection, got ${r.code}")
                }
                assertTrue(upstream.requests.isEmpty(), "unregistered URL reached upstream")
            }
        }
    }

    // why: #1668, mpv opens the entries of a PLS and other playlists it reads itself, which the bridge does not rewrite
    @Test
    fun `as mpv's proxy it serves its own routes and refuses every other address`() {
        val upstream = LocalServer { ex -> ex.respond(200, "upstream") }
        upstream.use {
            SessionMediaBridge(OkHttpClient(), { emptyMap() }).use { bridge ->
                val known = bridge.url(upstream.url("/known"))
                assertEquals(originOf(known), bridge.origin)
                val mpv = OkHttpClient.Builder().proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", URI(known).port))).build()
                fun open(url: String) = mpv.newCall(Request.Builder().url(url).build()).execute().use { it.code to it.body.string() }
                assertEquals(200 to "upstream", open(known))
                assertEquals(404, open(upstream.url("/known")).first)
                listOf(upstream.url("/known").replace("http://", "https://"), "https://media.example/known").forEach { assertFailsWith<IOException> { open(it) } }
                assertEquals(1, upstream.requests.size)
            }
        }
    }

    @Test
    fun `fails without a direct fallback when the client cannot reach upstream`() {
        val upstream = LocalServer { ex -> ex.respond(200, "direct-body") }
        upstream.use {
            val blocked = OkHttpClient.Builder().addInterceptor { throw IOException("network blocked") }.build()
            SessionMediaBridge(blocked, { emptyMap() }).use { bridge ->
                val url = bridge.url(upstream.url("/media.bin"))
                val result = runCatching {
                    OkHttpClient().newCall(Request.Builder().url(url).build()).execute().use { r -> r.code to r.body.string() }
                }
                val succeeded = result.getOrNull()?.first?.let { it in 200..299 } == true
                assertTrue(!succeeded, "bridge served a response when its client failed: $result")
                assertTrue(upstream.requests.isEmpty(), "bridge connected directly around its client")
            }
        }
    }

    @Test
    fun `close stops serving loopback URLs`() {
        val upstream = LocalServer { ex -> ex.respond(200, "body") }
        upstream.use {
            val bridge = SessionMediaBridge(OkHttpClient(), { emptyMap() })
            val url = bridge.url(upstream.url("/file"))
            assertEquals("body", getText(url))
            bridge.close()
            assertFailsWith<IOException> {
                OkHttpClient.Builder().retryOnConnectionFailure(false).build().newCall(Request.Builder().url(url).build()).execute().close()
            }
        }
    }

    private fun getText(url: String): String = OkHttpClient().newCall(Request.Builder().url(url).build()).execute().use { r ->
        assertEquals(200, r.code, "GET $url")
        r.body.string()
    }

    private fun originOf(url: String): String {
        val uri = URI(url)
        return "${uri.scheme}://${uri.host}:${uri.port}"
    }

    private fun attribute(tag: String, name: String): String = Regex("\\b$name=\"([^\"]*)\"").find(tag)?.groupValues?.get(1) ?: error("$tag has no $name attribute")
}

private data class SeenRequest(val method: String, val path: String, val query: String?, val headers: Map<String, String>) {
    fun header(name: String): String? = headers[name.lowercase(Locale.ROOT)]
}

private class LocalServer(handler: (HttpExchange) -> Unit) : AutoCloseable {
    private val executor = Executors.newCachedThreadPool { task -> Thread(task, "session-media-fixture").apply { isDaemon = true } }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val requests = CopyOnWriteArrayList<SeenRequest>()
    val base: String

    init {
        server.executor = executor
        server.createContext("/") { exchange ->
            val headers = exchange.requestHeaders.entries.associate { (name, values) ->
                name.lowercase(Locale.ROOT) to values.joinToString(",")
            }
            requests += SeenRequest(exchange.requestMethod, exchange.requestURI.path, exchange.requestURI.query, headers)
            try {
                handler(exchange)
            } finally {
                exchange.close()
            }
        }
        server.start()
        base = "http://127.0.0.1:${server.address.port}"
    }

    fun url(path: String): String = base + path

    override fun close() {
        server.stop(0)
        executor.shutdownNow()
    }
}

private fun HttpExchange.header(name: String): String? = requestHeaders.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()

private fun HttpExchange.redirect(location: String) {
    responseHeaders.add("Location", location)
    sendResponseHeaders(302, -1)
}

private fun HttpExchange.respond(code: Int, body: String, headers: Map<String, String> = emptyMap()) = respond(code, body.toByteArray(), headers)

private fun HttpExchange.respond(code: Int, body: ByteArray, headers: Map<String, String> = emptyMap()) {
    headers.forEach { (name, value) -> responseHeaders.add(name, value) }
    if (body.isEmpty()) {
        sendResponseHeaders(code, -1)
    } else {
        sendResponseHeaders(code, body.size.toLong())
        responseBody.use { it.write(body) }
    }
}
