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
    fun headerArgs() {
        assertEquals(
            listOf("-user_agent", "UA", "-headers", "Referer: r\r\nX-A: 1\r\n"),
            ffmpegHeaderArgs(mapOf("user-agent" to "UA", "Referer" to "r", "X-A" to "1")),
        )
        assertEquals(emptyList(), ffmpegHeaderArgs(emptyMap()))
    }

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
        val a = manifestArgs("u", mapOf("Referer" to "r"), listOf(1, 2), "o")
        assertTrue(a.indexOf("-headers") < a.indexOf("-i"))
        assertTrue("0:1" in a && "0:2" in a)
        assertEquals(4096L, progressBytes("total_size=4096"))
        assertNull(progressBytes("out_time=00:00:01"))
        assertNull(progressBytes("total_size=N/A"))
    }

    @Test fun probeArgsPassTheUrlAsInput() = assertEquals(listOf("-i", "https://x/m.m3u8"), probeArgs("https://x/m.m3u8", emptyMap()).takeLast(2))

    @Test fun headerArgsStripLineBreaks() {
        val a = ffmpegHeaderArgs(mapOf("User-Agent" to "UA\r\nX-Evil: 1", "Referer" to "r\nX: y", "Bad\r\n" to "v", "\r\n" to "z"))
        assertEquals(listOf("-user_agent", "UAX-Evil: 1", "-headers", "Referer: rX: y\r\nBad: v\r\n"), a)
    }

    @Test fun networkInputsAreLockedDown() {
        listOf(probeArgs("https://x/m.m3u8", emptyMap()), manifestArgs("https://x/m.m3u8", emptyMap(), listOf(0), "o")).forEach { a ->
            val p = a.zipWithNext()
            assertTrue("-protocol_whitelist" to "http,https,tls,tcp,crypto,httpproxy" in p)
            assertTrue("-rw_timeout" to "30000000" in p)
            assertTrue(a.indexOf("-protocol_whitelist") < a.indexOf("-i") && a.indexOf("-rw_timeout") < a.indexOf("-i"))
        }
    }

    @Test fun muxReadsOnlyLocalFiles() {
        val a = muxArgs("v", "a", "o.mkv")
        val inputs = a.indices.filter { a[it] == "-i" }
        assertEquals(2, inputs.size)
        inputs.forEach { assertEquals(listOf("-protocol_whitelist", "file"), a.subList(it - 2, it)) }
    }
}
