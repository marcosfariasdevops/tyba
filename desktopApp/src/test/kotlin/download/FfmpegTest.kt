package io.gitlab.marcosfariasdev.tyba.desktop.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.pickManifestStreams
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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

    // why: what ffprobe 6.1 printed for each shape of manifest, since the pick rests on the programs it lists
    private fun picked(shape: String, maxHeight: Int?, audioOnly: Boolean = false) = pickManifestStreams(parseProbe(assertNotNull(javaClass.getResource("/download/probe/$shape.txt")).readText()), maxHeight, audioOnly)

    @Test fun theStreamsOfEachShapeOfManifest() {
        // why: audio muxed into each variant, without a bitrate (MPEG-TS) and with one (fMP4)
        assertEquals(listOf(listOf(0, 1), listOf(2, 3), listOf(4, 5)), listOf(360, 480, 720).map { picked("ts-variants", it) })
        assertEquals(listOf(0, 1), picked("fmp4-variants", 360))
        // why: two renditions every variant names, one of them a description
        assertEquals(listOf(listOf(2, 1), listOf(3, 1)), listOf(360, 720).map { picked("renditions", it) })
        assertEquals(listOf(listOf(2, 0), listOf(3, 1)), listOf(360, 720).map { picked("groups-per-variant", it) })
        assertEquals(listOf(listOf(2, 1), listOf(4, 1)), listOf(360, 720).map { picked("variants-per-group", it) })
        assertEquals(listOf(listOf(1, 0), listOf(3, 0)), listOf(360, 720).map { picked("extra-language", it) })
        assertEquals(listOf(listOf(0, 3), listOf(1, 3)), listOf(360, 720).map { picked("dash", it) })
        assertEquals(listOf(3), picked("dash", null, audioOnly = true))
    }

    @Test fun aStreamListedInProgramsIsListedOnce() {
        val streams = parseProbe(assertNotNull(javaClass.getResource("/download/probe/renditions.txt")).readText())
        assertEquals(listOf(0, 1, 2, 3), streams.map { it.index })
        assertEquals(listOf(setOf(0, 1), setOf(0, 1), setOf(0), setOf(1)), streams.map { it.programs })
        assertTrue(probeArgs("u").any { "program=program_id:program_stream=index" in it })
    }

    @Test
    fun manifest() {
        val a = manifestArgs("u", listOf(1, 2), "o")
        assertTrue("0:1" in a && "0:2" in a)
        assertEquals(4096L, progressBytes("total_size=4096"))
        assertNull(progressBytes("out_time=00:00:01"))
        assertNull(progressBytes("total_size=N/A"))
    }

    // why: ffmpeg ends a DASH input with the first track that ends, which would cut off a video longer than its sound
    @Test fun eachTrackOfADashManifestHasAnInputOfItsOwn() {
        val a = manifestArgs("u", listOf(1, 2), "o", apart = true)
        assertEquals(listOf("0:1", "1:2"), a.zipWithNext().filter { it.first == "-map" }.map { it.second })
        assertEquals(2, a.zipWithNext().count { it == "-i" to "u" })
        assertEquals(2, a.count { it == "-protocol_whitelist" })
        assertTrue(isDash("$fixture\n[FORMAT]\nformat_name=dash\n[/FORMAT]\n"))
        assertFalse(isDash("$fixture\n[FORMAT]\nformat_name=hls\n[/FORMAT]\n"))
        assertEquals(5, parseProbe("$fixture\n[FORMAT]\nformat_name=dash\n[/FORMAT]\n").size)
        assertTrue(probeArgs("u").any { "format=format_name" in it })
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
