package io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PrepareSubtitlesTest {
    private val bcc = """{"body":[{"from":1.0,"to":2.0,"content":"Hi"}]}"""
    private val ass = "[Script Info]\n\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\nDialogue: 0,0:00:01.00,0:00:02.00,D,,0,0,0,,Yo"
    private val requests = ArrayList<io.ktor.client.request.HttpRequestData>()

    private fun client(status: HttpStatusCode = HttpStatusCode.OK, body: String = bcc) = HttpClient(
        MockEngine {
            requests += it
            respond(body, status)
        },
    )

    private fun dir() = File.createTempFile("subs", "").let {
        it.delete()
        it.toOkioPath()
    }
    private val vtt = setOf(SubtitleFormat.VTT)

    @Test fun readableUntouchedNoRequest() = runBlocking {
        val s = Subtitle("https://e/a.vtt", "en")
        assertEquals(listOf(s.copy(format = "vtt")), prepareSubtitles(listOf(s), emptyMap(), vtt, client(), dir()))
        assertTrue(requests.isEmpty())
    }

    @Test fun bccBecomesLocalVttWithHeaders() = runBlocking {
        val s = Subtitle("https://e/sub?id=1", "zh", "ZH", auto = true, format = "bcc")
        val out = prepareSubtitles(listOf(s), mapOf("Referer" to "https://r"), vtt, client(), dir()).single()
        assertEquals("vtt", out.format)
        assertEquals("zh", out.language)
        assertEquals("ZH", out.label)
        assertTrue(out.auto)
        assertTrue(out.url.endsWith(".vtt"))
        assertEquals("WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n\n", File(out.url).readText())
        assertEquals("https://r", requests.single().headers["Referer"])
    }

    @Test fun assDependsOnEngine() = runBlocking {
        val s = Subtitle("https://e/a.ass", "en")
        val http = client(body = ass)
        assertEquals(s.copy(format = "ass"), prepareSubtitles(listOf(s), emptyMap(), setOf(SubtitleFormat.VTT, SubtitleFormat.SRT, SubtitleFormat.ASS), http, dir()).single())
        val out = prepareSubtitles(listOf(s), emptyMap(), setOf(SubtitleFormat.VTT, SubtitleFormat.SRT, SubtitleFormat.TTML), http, dir()).single()
        assertTrue(File(out.url).readText().contains("Yo"))
    }

    @Test fun failuresPassThrough() = runBlocking {
        val s = Subtitle("https://e/sub", "en", format = "bcc")
        assertEquals(listOf(s), prepareSubtitles(listOf(s), emptyMap(), vtt, client(HttpStatusCode.NotFound), dir()))
        assertEquals(listOf(s), prepareSubtitles(listOf(s), emptyMap(), vtt, client(body = "junk"), dir()))
    }

    @Test fun secondCallUsesCache() = runBlocking {
        val d = dir()
        val http = client()
        val s = Subtitle("https://e/sub", "en", format = "bcc")
        val a = prepareSubtitles(listOf(s), emptyMap(), vtt, http, d)
        val b = prepareSubtitles(listOf(s), emptyMap(), vtt, http, d)
        assertEquals(a, b)
        assertEquals(1, requests.size)
    }

    @Test fun aBodyOverTheCapPassesThroughAndWritesNothing() = runBlocking {
        val d = dir()
        val s = Subtitle("https://e/sub", "en", format = "bcc")
        val big = "x".repeat(10 * 1024 * 1024 + 1)
        assertEquals(listOf(s), prepareSubtitles(listOf(s), emptyMap(), vtt, client(body = big), d))
        assertTrue(d.toFile().listFiles().orEmpty().isEmpty())
    }

    @Test fun aLeftoverTempFileIsNotReusedAndIsGone() = runBlocking {
        val d = dir().also { it.toFile().mkdirs() }
        val s = Subtitle("https://e/sub", "en", format = "bcc")
        val sha = java.security.MessageDigest.getInstance("SHA-1").digest(s.url.encodeToByteArray()).joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
        File(d.toFile(), "$sha.vtt.tmp").writeText("WEBVTT\n\ntruncated")
        val out = prepareSubtitles(listOf(s), emptyMap(), vtt, client(), d).single()
        assertEquals("WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n\n", File(out.url).readText())
        assertEquals(listOf("$sha.vtt"), d.toFile().list().orEmpty().toList())
    }

    private fun local(text: String) = File.createTempFile("local", ".sub").also { it.writeText(text) }

    @Test fun aLocalPathIsReadWithoutARequest() = runBlocking {
        val f = local(bcc)
        val out = prepareSubtitles(listOf(Subtitle(f.path, "zh", format = "bcc")), emptyMap(), vtt, client(), dir()).single()
        assertEquals("vtt", out.format)
        assertTrue(File(out.url).readText().contains("Hi"))
        assertTrue(requests.isEmpty())
    }

    @Test fun aFileUriIsReadWithoutARequest() = runBlocking {
        val out = prepareSubtitles(listOf(Subtitle(local(bcc).toURI().toString(), "zh", format = "bcc")), emptyMap(), vtt, client(), dir()).single()
        assertTrue(File(out.url).readText().contains("Hi"))
        assertTrue(requests.isEmpty())
    }

    @Test fun aLocalFileOverTheCapPassesThrough() = runBlocking {
        val s = Subtitle(local("x".repeat(10 * 1024 * 1024 + 1)).path, "zh", format = "bcc")
        assertEquals(listOf(s), prepareSubtitles(listOf(s), emptyMap(), vtt, client(), dir()))
    }

    @Test fun aMissingLocalFilePassesThrough() = runBlocking {
        val s = Subtitle(File.createTempFile("gone", ".sub").also { it.delete() }.path, "zh", format = "bcc")
        assertEquals(listOf(s), prepareSubtitles(listOf(s), emptyMap(), vtt, client(), dir()))
    }
}
