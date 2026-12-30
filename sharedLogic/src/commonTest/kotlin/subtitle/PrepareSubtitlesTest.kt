package io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha1Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.testPath
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.incrementAndFetch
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

    private fun dir() = tempFile("subs", "", exists = false)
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
        assertEquals("WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n\n", testPath(out.url).readText())
        assertEquals("https://r", requests.single().headers["Referer"])
    }

    @Test fun assDependsOnEngine() = runBlocking {
        val s = Subtitle("https://e/a.ass", "en")
        val http = client(body = ass)
        assertEquals(s.copy(format = "ass"), prepareSubtitles(listOf(s), emptyMap(), setOf(SubtitleFormat.VTT, SubtitleFormat.SRT, SubtitleFormat.ASS), http, dir()).single())
        val out = prepareSubtitles(listOf(s), emptyMap(), setOf(SubtitleFormat.VTT, SubtitleFormat.SRT, SubtitleFormat.TTML), http, dir()).single()
        assertTrue(testPath(out.url).readText().contains("Yo"))
    }

    @Test fun failuresPassThrough() = runBlocking {
        val s = Subtitle("https://e/sub", "en", format = "bcc")
        assertEquals(listOf(s), prepareSubtitles(listOf(s), emptyMap(), vtt, client(HttpStatusCode.NotFound), dir()))
        assertEquals(listOf(s), prepareSubtitles(listOf(s), emptyMap(), vtt, client(body = "junk"), dir()))
    }

    @Test fun hungTracksHoldTheStartForOneTimeoutInAll() = runBlocking {
        // why: the four handlers run at once, and appends to a list from them are lost
        val asked = AtomicInt(0)
        val hung = HttpClient(
            MockEngine {
                val _ = asked.incrementAndFetch()
                awaitCancellation()
            },
        )
        val subs = List(12) { Subtitle("https://e/sub$it", "en", format = "bcc") }
        // why: long enough for the first four to reach the engine on a loaded runner
        assertEquals(subs, prepareSubtitles(subs, emptyMap(), vtt, hung, dir(), timeoutMillis = 3_000))
        // why: the four that were asked for used up the wait, so the other eight are not asked for at all
        assertEquals(4, asked.load())
    }

    @Test fun theWantedLanguagesArePreparedFirstAndTheOrderIsKept() = runBlocking {
        // why: only the wanted tracks are answered, so any other one asked for before them holds its permit to the end
        val slow = HttpClient(MockEngine { if (it.url.encodedPath.startsWith("/wanted")) respond(bcc) else awaitCancellation() })
        val others = List(5) { Subtitle("https://e/other$it", "en", format = "bcc") }
        val subs = others + Subtitle("https://e/wanted-de", "de", format = "bcc") + Subtitle("https://e/wanted-pt", "pt-BR", format = "bcc")
        val out = prepareSubtitles(subs, emptyMap(), vtt, slow, dir(), timeoutMillis = 3_000, first = listOf("pt", "de"))
        assertEquals(subs.map { it.language }, out.map { it.language })
        assertEquals(others, out.take(5))
        assertEquals(listOf("vtt", "vtt"), out.drop(5).map { it.format })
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
        assertTrue(d.children().isEmpty())
    }

    @Test fun aLeftoverTempFileIsNotReusedAndIsGone() = runBlocking {
        val d = dir().also { it.mkdirs() }
        val s = Subtitle("https://e/sub", "en", format = "bcc")
        val sha = sha1Of(s.url.encodeToByteArray()).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        (d / "$sha.vtt.tmp").writeText("WEBVTT\n\ntruncated")
        val out = prepareSubtitles(listOf(s), emptyMap(), vtt, client(), d).single()
        assertEquals("WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n\n", testPath(out.url).readText())
        assertEquals(listOf("$sha.vtt"), d.children().map { it.name })
    }

    private fun local(text: String) = tempFile("local", ".sub").also { it.writeText(text) }

    @Test fun aLocalPathIsReadWithoutARequest() = runBlocking {
        val f = local(bcc)
        val out = prepareSubtitles(listOf(Subtitle(f.toString(), "zh", format = "bcc")), emptyMap(), vtt, client(), dir()).single()
        assertEquals("vtt", out.format)
        assertTrue(testPath(out.url).readText().contains("Hi"))
        assertTrue(requests.isEmpty())
    }

    @Test fun aFileUriIsReadWithoutARequest() = runBlocking {
        val out = prepareSubtitles(listOf(Subtitle("file:" + local(bcc).toString(), "zh", format = "bcc")), emptyMap(), vtt, client(), dir()).single()
        assertTrue(testPath(out.url).readText().contains("Hi"))
        assertTrue(requests.isEmpty())
    }

    // why: a parameter with the default, because detekt's InjectDispatcher flags Dispatchers.Default used in a body
    private suspend fun captions(s: Subtitle, headers: Map<String, String>, http: HttpClient, io: CoroutineDispatcher = Dispatchers.Default) = subtitleCues(s, headers, http, io)

    @Test fun captionsAreReadAsLines() = runBlocking {
        val lines = listOf(TranscriptCue(1_000, 2_000, "Hi"))
        assertEquals(lines, captions(Subtitle("https://e/sub", "zh", format = "bcc"), mapOf("Referer" to "https://r"), client()))
        assertEquals("https://r", requests.single().headers["Referer"])
        assertEquals(lines, captions(Subtitle(local(bcc).toString(), "zh", format = "bcc"), emptyMap(), client()))
        assertEquals(emptyList(), captions(Subtitle("https://e/sub", "zh", format = "bcc"), emptyMap(), client(HttpStatusCode.NotFound)))
        assertEquals(emptyList(), captions(Subtitle("https://e/sub", "zh"), emptyMap(), client(body = "junk")))
    }

    @Test fun aLocalFileOverTheCapPassesThrough() = runBlocking {
        val s = Subtitle(local("x".repeat(10 * 1024 * 1024 + 1)).toString(), "zh", format = "bcc")
        assertEquals(listOf(s), prepareSubtitles(listOf(s), emptyMap(), vtt, client(), dir()))
    }

    @Test fun aMissingLocalFilePassesThrough() = runBlocking {
        val s = Subtitle(tempFile("gone", ".sub", exists = false).toString(), "zh", format = "bcc")
        assertEquals(listOf(s), prepareSubtitles(listOf(s), emptyMap(), vtt, client(), dir()))
    }
}
