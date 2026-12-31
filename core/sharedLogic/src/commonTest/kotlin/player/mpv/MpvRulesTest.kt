package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRequestHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MpvRulesTest {
    private fun source(url: String) = MediaSource(url, StreamKind.PROGRESSIVE, title = "v")

    /** The items of `[a,b]` after [name] in an mpv key-value list. */
    private fun listed(options: String, name: String) = options.substringAfter("$name=[").substringBefore(']').split(',')

    // why: OpenGL ES on iOS holds the second chroma channel in alpha, which mpv's separable chroma scalers read as the first (#2255)
    @Test fun chromaOfOpenGlEsIsScaledWhereItsPlanesAreRead() {
        assertEquals("bilinear", openGlEsOptions()["cscale"])
    }

    @Test fun httpsAndFilesOfThisDevicePlay() {
        for (url in listOf("https://h/v.mp4", "HTTPS://h/v.mp4", "/var/v.mp4", "file:/var/v.mp4", "file:///var/v.mp4")) assertNull(routedRefusal(source(url)), url)
        assertNull(routedRefusal(source("https://h/v").copy(audioUrl = "https://h/a", subtitles = listOf(Subtitle(url = "/cache/s.vtt", language = "en", label = "s")))))
    }

    @Test fun whatWouldLeaveInTheClearIsRefusedWhereverItIsNamed() {
        val plain = "http://h/x"
        assertTrue("http" in routedRefusal(source(plain)).orEmpty())
        assertNotNull(routedRefusal(source("https://h/v").copy(audioUrl = plain)))
        assertNotNull(routedRefusal(source("https://h/v").copy(subtitles = listOf(Subtitle(url = plain, language = "en", label = "s")))))
    }

    @Test fun anotherSchemeIsRefused() {
        for (url in listOf("rtsp://h/v", "edl://https://h/v", "av://lavfi:sine", "content://x/1", "file://h/v.mp4", "v.mp4", "")) assertNotNull(routedRefusal(source(url)), url)
    }

    @Test fun aSignedInSessionIsRefusedAndNotPlayedWithoutItsCookies() {
        val headers = ExtensionRequestHeaders("ext", mapOf("Referer" to "r"), null, setOf("Cookie"), mapOf("Referer" to "r", "Cookie" to "c"))
        assertNotNull(routedRefusal(source("https://h/v").copy(headers = headers)))
        assertNull(routedRefusal(source("https://h/v").copy(headers = mapOf("Cookie" to "c"))))
    }

    @Test fun mpvOpensAnAddressOfTheWebWithoutTls() {
        assertEquals("http://h:443/v.mp4", playable("https://h/v.mp4"))
        assertEquals("/var/v 1.mp4", playable("file:/var/v%201.mp4"))
        assertEquals("/var/v.mp4", playable("/var/v.mp4"))
    }

    @Test fun mpvConnectsNowhereOfItsOwn() {
        val options = mpvOptions()
        assertTrue(options.getValue("http-proxy").startsWith("http://127.0.0.1:"))
        val protocols = listed(options.getValue("stream-lavf-o"), "protocol_whitelist")
        assertEquals(setOf("http", "tcp", "crypto", "data"), protocols.toSet())
    }

    @Test fun theSecondMpvReadsFilesAlone() {
        val options = previewOptions()
        assertEquals(mpvOptions().getValue("http-proxy"), options["http-proxy"])
        assertEquals(listOf("file"), listed(options.getValue("stream-lavf-o"), "protocol_whitelist"))
    }

    @Test fun noFormatThatOpensSocketsIsRead() {
        for (options in listOf(mpvOptions().getValue("demuxer-lavf-o"), demuxerOptions(12))) {
            val formats = listed(options, "format_whitelist")
            assertTrue(formats.containsAll(listOf("hls", "dash", "matroska", "mov", "ogg", "webvtt")))
            for (socket in listOf("rtsp", "rtp", "sdp", "concat", "imf")) assertFalse(socket in formats, socket)
        }
        assertTrue(demuxerOptions(12).endsWith("],live_start_index=-12"))
    }
}
