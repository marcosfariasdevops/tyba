package io.gitlab.marcosfariasdev.tyba.desktop.download

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FfmpegTest {
    private val fixture = """
        [STREAM]
        index=0
        codec_type=video
        height=1080
        bit_rate=N/A
        [/STREAM]
        [STREAM]
        index=1
        codec_type=video
        height=720
        bit_rate=N/A
        [/STREAM]
        [STREAM]
        index=2
        codec_type=audio
        bit_rate=128000
        [/STREAM]
        [STREAM]
        index=3
        codec_type=audio
        bit_rate=N/A
        [/STREAM]
        [STREAM]
        index=4
        codec_type=subtitle
        [/STREAM]
    """.trimIndent()

    @Test
    fun mux() {
        val a = muxArgs("v", "a", "o.mkv")
        assertTrue("0:v:0" in a && "1:a:0" in a)
        assertTrue(a.zipWithNext().contains("-c" to "copy") && a.zipWithNext().contains("-f" to "matroska"))
        assertEquals("o.mkv", a.last())
    }

    @Test
    fun probe() {
        val s = parseProbe(fixture)
        assertEquals(listOf("video", "video", "audio", "audio", "subtitle"), s.map { it.type })
        assertEquals(1080, s[0].height)
        assertEquals(128000L, s[2].bitrate)
        assertNull(s[3].bitrate)
    }

    @Test
    fun pick() {
        val s = parseProbe(fixture)
        assertEquals(listOf(1, 2), pickManifestStreams(s, 720, false))
        assertEquals(listOf(1, 2), pickManifestStreams(s, 480, false))
        assertEquals(listOf(0, 2), pickManifestStreams(s, null, false))
        assertEquals(listOf(2), pickManifestStreams(s, null, true))
        assertEquals(listOf(0), pickManifestStreams(s.filter { it.type == "video" }, null, false))
    }

    @Test
    fun manifest() {
        val a = manifestArgs("u", listOf(1, 2), "o")
        assertTrue("0:1" in a && "0:2" in a)
        assertEquals(4096L, progressBytes("total_size=4096"))
        assertNull(progressBytes("out_time=00:00:01"))
        assertNull(progressBytes("total_size=N/A"))
    }

    @Test fun probeArgsPassTheUrlAsInput() = assertEquals(listOf("-i", "http://x/m.m3u8"), probeArgs("http://x/m.m3u8").takeLast(2))

    // why: #1668, a manifest that names httpproxy://host/ makes ffmpeg dial that host, and https needs tls, which dials past http_proxy
    @Test fun networkInputsOpenOnlyHttpThroughTheirProxy() {
        listOf(probeArgs("http://x/m.m3u8"), manifestArgs("http://x/m.m3u8", listOf(0), "o")).forEach { a ->
            val p = a.zipWithNext()
            assertEquals(setOf("http", "tcp", "crypto"), p.single { it.first == "-protocol_whitelist" }.second.split(",").toSet())
            // why: an IMF package opens tcp:// addresses from its asset map, and concat, RTSP and SDP open what they name too
            assertEquals(setOf("aac", "ac3", "dash", "eac3", "flac", "hls", "matroska", "mov", "mp3", "mpegts", "webvtt"), p.single { it.first == "-format_whitelist" }.second.split(",").toSet())
            assertTrue("-rw_timeout" to "90000000" in p)
            assertTrue(listOf("-protocol_whitelist", "-format_whitelist", "-rw_timeout").all { a.indexOf(it) < a.indexOf("-i") })
        }
    }

    @Test fun muxReadsOnlyLocalFiles() {
        val a = muxArgs("v", "a", "o.mkv")
        val inputs = a.indices.filter { a[it] == "-i" }
        assertEquals(2, inputs.size)
        inputs.forEach { assertEquals(listOf("-protocol_whitelist", "file"), a.subList(it - 2, it)) }
    }
}
