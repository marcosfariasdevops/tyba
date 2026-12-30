package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArtifactTest {
    private val root = tempDirectory("art")
    private val dir = testFile(root, "out").apply { mkdirs() }
    private val host = fakeHost(root)
    private val ttml = """<?xml version="1.0"?><tt xmlns="http://www.w3.org/ns/ttml"><body><div><p begin="1s" end="2s">One</p></div></body></tt>"""
    private val bodies = mapOf("http://m/v.mp4" to "VIDEO", "http://m/a.m4a" to "AUDIO", "http://m/s.ttml" to ttml, "http://m/s.xyz" to "garbage", "http://m/s" to "garbage")
    private val http = HttpClient(
        MockEngine { req ->
            bodies[req.url.toString()]?.let { respond(it) } ?: respond("", HttpStatusCode.NotFound)
        },
    )
    private val fetcher = ArtifactFetcher(http, host)
    private fun v(u: String) = Stream(u, StreamKind.PROGRESSIVE, "video/mp4", 720)
    private suspend fun run(choice: DownloadChoice, subs: List<Subtitle> = emptyList()) = fetcher.fetch(choice, Streams(emptyList(), subs), false, dir.toOkioPath(), "B", SubtitleChoice(SubtitleKeep.ALL)) { _, _ -> }

    @Test fun single() = runTest {
        val a = run(DownloadChoice.Single(v("http://m/v.mp4")))
        assertEquals(testFile(dir, "B.mp4").toOkioPath(), a.file)
        assertEquals("VIDEO", a.file.readText())
        assertEquals(listOf("B.mp4"), dir.list().toList())
    }

    @Test fun separateMuxes() = runTest {
        val a = run(DownloadChoice.Separate(Stream("http://m/v.mp4", StreamKind.VIDEO_ONLY), Stream("http://m/a.m4a", StreamKind.AUDIO_ONLY)))
        assertEquals(1, host.muxed.size)
        assertEquals(testFile(dir, "B.mkv").toOkioPath(), a.file)
        assertEquals("VIDEOAUDIO", a.file.readText())
    }

    @Test fun subtitles() = runTest {
        val single = DownloadChoice.Single(v("http://m/v.mp4"))
        val conv = run(single, listOf(Subtitle("http://m/s.ttml", "en", format = "ttml"))).subtitles.single()
        assertEquals(testFile(dir, "B.en.vtt").path, conv.url)
        assertTrue(testFile(conv.url).readText().startsWith("WEBVTT"))
        val kept = run(single, listOf(Subtitle("http://m/s.xyz", "en"))).subtitles.single()
        assertEquals(testFile(dir, "B.en.xyz").path, kept.url)
        val noSuffix = run(single, listOf(Subtitle("http://m/s", "en"))).subtitles.single()
        assertEquals(testFile(dir, "B.en.vtt").path, noSuffix.url)
        val dropped = run(single, listOf(Subtitle("http://m/missing.vtt", "en")))
        assertTrue(dropped.subtitles.isEmpty())
        assertTrue(dropped.file.exists())
    }

    @Test fun subtitlesOfOneLanguageKeepTheirOwnFiles() = runTest {
        val kept = run(DownloadChoice.Single(v("http://m/v.mp4")), listOf(Subtitle("http://m/s.ttml", "en", format = "ttml"), Subtitle("http://m/s.xyz", "en", label = "SDH"), Subtitle("http://m/s", "en"))).subtitles
        assertEquals(listOf("B.en.vtt", "B.en.2.xyz", "B.en.3.vtt").map { testFile(dir, it).path }, kept.map { it.url })
        assertTrue(kept.all { testFile(it.url).exists() })
    }

    @Test fun discardDeletes() = runTest {
        val a = run(DownloadChoice.Single(v("http://m/v.mp4")), listOf(Subtitle("http://m/s.ttml", "en", format = "ttml")))
        fetcher.discard(a)
        assertFalse(a.file.exists())
        assertFalse(testFile(a.subtitles.single().url).exists())
    }

    @Test fun noTotalSidecarsRemain() = runTest {
        val sized = ArtifactFetcher(
            HttpClient(
                MockEngine { req ->
                    bodies[req.url.toString()]?.let { respond(it, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, it.length.toString())) } ?: respond("", HttpStatusCode.NotFound)
                },
            ),
            host,
        )
        suspend fun go(c: DownloadChoice) = sized.fetch(c, Streams(emptyList(), emptyList()), false, dir.toOkioPath(), "B", SubtitleChoice(SubtitleKeep.ALL)) { _, _ -> }
        go(DownloadChoice.Single(v("http://m/v.mp4")))
        go(DownloadChoice.Separate(Stream("http://m/v.mp4", StreamKind.VIDEO_ONLY), Stream("http://m/a.m4a", StreamKind.AUDIO_ONLY)))
        assertTrue(dir.list().none { it.endsWith(".total") })
    }

    @Test fun fileBaseFitsFileNameLimitAndKeepsCodePoints() {
        fun base(title: String) = fileBase(DownloadEntry("s", "i", ContentType.VIDEO, title, "u", kind = DownloadKind.MANUAL, createdAtMillis = 1))
        val cjk = base("漢".repeat(80))
        assertTrue((cjk + ".video.part.total").encodeToByteArray().size <= 255)
        val emoji = base("a".repeat(148) + String(Character.toChars(0x1D49C)))
        assertEquals(emoji, emoji.encodeToByteArray().decodeToString())
        assertTrue(emoji.startsWith("a".repeat(148) + " ["))
    }
}
