package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.desktop.SessionMediaBridge
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRequestHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeArrivingFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SocketFileServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import okhttp3.OkHttpClient
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What mpv's `http-proxy` is, load by load: the last thing between a playlist's own addresses and the network (#1668). */
class MpvSessionProxyTest {
    private val loads = mutableListOf<Pair<String, String?>>()
    private val mpv = object : MpvPort {
        val props = mutableMapOf<String, String>()
        override var opensHttps = true
        override fun get(name: String) = props[name]
        override fun set(name: String, value: String) {
            props[name] = value
        }
        val commands = mutableListOf<String>()
        override fun command(c: String) {
            commands += c
        }
        override fun load(path: String) {
            loads += path to props["http-proxy"]
        }
        override fun stop() {}
        override fun close() {}
    }
    private val bridged = mutableListOf<Map<String, String>>()
    private val engine = MpvEngine(
        CoroutineScope(UnconfinedTestDispatcher()),
        mpv,
        autoPoll = false,
        proxy = { "http://tyba:pw@127.0.0.1:1" },
        bridgeFactory = { headers, _ ->
            bridged += headers
            SessionMediaBridge(OkHttpClient(), { emptyMap() })
        },
    )

    // why: only the merge of a WebView session builds these, and it needs an installed extension
    private val sessionHeaders = ExtensionRequestHeaders::class.java.constructors.first { it.parameterCount == 5 }
        .newInstance("test.ext", emptyMap<String, String>(), null, emptySet<String>(), emptyMap<String, String>()) as ExtensionRequestHeaders

    @Test fun aServedFileLeavesMpvNoAddressButItsServer() {
        val server = SocketFileServer()
        val served = server.serve(FakeArrivingFile(byteArrayOf(1)))
        val source = MediaSource(served.url, StreamKind.PROGRESSIVE, title = "t", servedBy = server)
        engine.load(source)
        assertEquals(served.url to server.origin, loads.single())
        served.close()
        engine.load(source)
        assertEquals("http://127.0.0.1:1", loads.last().second)
        engine.load(MediaSource("https://h.example/a.mp4", StreamKind.PROGRESSIVE, title = "t"))
        assertEquals("http://tyba:pw@127.0.0.1:1", loads.last().second)
        engine.release()
    }

    @Test fun sessionMediaLeavesMpvNoAddressButTheBridge() {
        engine.load(MediaSource("https://h.example/a.mp4", StreamKind.PROGRESSIVE, headers = sessionHeaders, title = "t"))
        val (path, proxy) = loads.single()
        val bridge = URI(path)
        assertEquals("127.0.0.1", bridge.host)
        assertEquals("http://127.0.0.1:${bridge.port}", proxy)
        engine.load(MediaSource("https://h.example/a.mp4", StreamKind.PROGRESSIVE, title = "t"))
        assertEquals("https://h.example/a.mp4" to "http://tyba:pw@127.0.0.1:1", loads.last())
        engine.release()
    }

    // why: #2134, FFmpeg needs protocols for HTTPS that would let a playlist past the proxy, so the app makes the requests
    @Test fun anMpvThatOpensNoHttpsGetsItsMediaFromTheBridge() {
        mpv.opensHttps = false
        val headers = mapOf("Referer" to "https://r.example/", "User-Agent" to "UA")
        engine.load(MediaSource("https://h.example/v.mp4", StreamKind.PROGRESSIVE, audioUrl = "https://h.example/a.m4a", headers = headers, title = "t"))
        val (path, proxy) = loads.single()
        assertTrue(path.startsWith("edl://"))
        assertFalse("h.example" in path)
        assertEquals(2, path.split("$proxy/r/").size - 1)
        assertEquals(listOf(headers), bridged)
        assertEquals("", mpv.props["user-agent"])
        engine.release()
    }

    @Test fun aTranscriptThatComesLaterGoesThroughTheBridgeToo() {
        mpv.opensHttps = false
        engine.load(MediaSource("https://h.example/a.mp3", StreamKind.PROGRESSIVE, title = "t"))
        val track = Subtitle("https://h.example/t.vtt", "en", "Transcript")
        engine.addSubtitles(track, emptyList())
        val (path, proxy) = loads.single()
        mpv.props += mapOf("path" to path, "track-list/count" to "1", "track-list/0/id" to "1", "track-list/0/type" to "sub")
        engine.poll()
        val sent = mpv.commands.single { it.startsWith("async sub-add") }.substringAfter('"').substringBefore('"')
        assertTrue(sent.startsWith("$proxy/r/"), sent)
        mpv.props["track-list/0/external-filename"] = sent
        engine.poll()
        assertEquals("Transcript", engine.state.value.subtitleTracks.single().label)
        engine.release()
    }

    @Test fun anMpvThatOpensNoHttpsReadsServedAndLocalFilesItself() {
        mpv.opensHttps = false
        val server = SocketFileServer()
        val served = server.serve(FakeArrivingFile(byteArrayOf(1)))
        engine.load(MediaSource(served.url, StreamKind.PROGRESSIVE, title = "t", servedBy = server))
        assertEquals(served.url to server.origin, loads.single())
        served.close()
        engine.load(MediaSource("/v/a.mp4", StreamKind.PROGRESSIVE, title = "t"))
        assertEquals("/v/a.mp4", loads.last().first)
        assertEquals(emptyList(), bridged)
        engine.release()
    }
}
