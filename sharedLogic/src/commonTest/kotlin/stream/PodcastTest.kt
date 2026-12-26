package io.gitlab.marcosfariasdev.tyba.sharedlogic.stream

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.parseFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val FEED = """<?xml version="1.0"?>
<rss version="2.0" xmlns:podcast="https://podcastindex.org/namespace/1.0"><channel><title>Pod</title>
<item><title>One</title><guid>g1</guid><enclosure url="https://p/1.mp3" type="audio/mpeg"/>
<podcast:chapters url="https://p/1.chapters.json" type="application/json+chapters"/>
<podcast:transcript url="https://p/1.html" type="text/html"/>
<podcast:transcript url="https://p/1.vtt" type="text/vtt"/>
<podcast:transcript url="https://p/1.json" type="application/json"/>
<podcast:transcript url="https://p/1.srt" type="application/x-subrip"/></item>
<item><title>Two</title><guid>g2</guid><enclosure url="https://p/2.mp3" type="audio/mpeg"/></item></channel></rss>"""

class PodcastTest {
    @Test fun feedKeepsChaptersAndTranscripts() {
        val (a, b) = parseFeed("https://p/feed", FEED, 1).items
        assertEquals("https://p/1.chapters.json", a.chaptersUrl)
        assertEquals(4, decodeTranscripts(a.transcripts).size)
        assertNull(b.chaptersUrl)
        assertNull(b.transcripts)
    }

    @Test fun transcriptPreference() {
        val refs = decodeTranscripts(parseFeed("https://p/feed", FEED, 1).items.first().transcripts)
        assertEquals(listOf("text/vtt", "application/x-subrip", "application/json", "text/html"), rankTranscripts(refs).map { it.type })
    }

    @Test fun chaptersMapAndSkipHidden() {
        val json = """{"version":"1.2.0","chapters":[
            {"startTime":60.5,"title":"Second","img":"https://p/i.jpg"},
            {"startTime":0,"title":"Intro"},
            {"startTime":30,"title":"Ad","toc":false},
            {"startTime":-1,"title":"bad"},{"title":"no start"}]}"""
        val c = parseChaptersJson(json)
        assertEquals(listOf("Intro", "Second"), c.map { it.title })
        assertEquals(60.5, c[1].startSeconds)
        assertEquals("https://p/i.jpg", c[1].thumbnail)
        assertNull(c[0].thumbnail)
        assertEquals(emptyList(), parseChaptersJson("not json"))
    }

    @Test fun vttCues() {
        val cues = parseVttCues("WEBVTT\n\n1\n00:00:01.000 --> 00:00:02.500\n<v Ann>Hello &amp; hi\nthere\n\n01:00.000 --> 01:02.000\nLater\n")
        assertEquals(listOf(TranscriptCue(1000, 2500, "Hello & hi there"), TranscriptCue(60_000, 62_000, "Later")), cues)
    }

    @Test fun transcriptConversions() {
        val srt = "1\n00:00:01,000 --> 00:00:02,000\nHi\n"
        assertEquals(listOf(TranscriptCue(1000, 2000, "Hi")), parseVttCues(assertNotNull(transcriptToVtt(srt, "application/x-subrip"))))
        val json = """{"version":"1.0.0","segments":[{"speaker":"Ann","startTime":1,"endTime":2,"body":"Hi"},{"startTime":3,"body":"Bye"}]}"""
        assertEquals(listOf(TranscriptCue(1000, 2000, "Ann: Hi"), TranscriptCue(3000, 8000, "Bye")), parseVttCues(assertNotNull(transcriptToVtt(json, "application/json"))))
        assertNull(transcriptToVtt("<html>words</html>", "text/html"))
    }

    @Test fun extrasOverTheCapCountAsNotFetched() = runBlocking<Unit> {
        val vtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n"
        val big = "x".repeat(2 * 1024 * 1024 + 1)
        val lib = testGraph(
            HttpClient(
                MockEngine { req ->
                    when (req.url.encodedPath) {
                        "/big.json" -> respond("""{"chapters":[{"startTime":0,"title":"Intro","note":"$big"}]}""")
                        "/big.vtt" -> respond(vtt + "\n00:00:03.000 --> 00:00:04.000\n$big\n")
                        "/small.json" -> respond("""{"chapters":[{"startTime":0,"title":"Intro"}]}""")
                        else -> respond(vtt)
                    }
                },
            ) { expectSuccess = true },
        )
        lib.db.subscriptions().upsert(Subscription(RSS_SOURCE, "https://p/feed", "Pod"))
        fun row(id: String, chapters: String, transcript: String) = FeedItem(
            RSS_SOURCE, id, "https://p/feed", "Pod", ContentType.PODCAST, id, "https://p/$id",
            chaptersUrl = chapters, transcripts = encodeTranscripts(listOf(TranscriptRef(transcript, "text/vtt"))),
        )
        lib.db.feed().upsertAll(listOf(row("big", "https://p/big.json", "https://p/big.vtt"), row("small", "https://p/small.json", "https://p/small.vtt")))
        assertEquals(emptyList(), lib.streams.podcastExtras(RSS_SOURCE, "big").toList())
        val small = lib.streams.podcastExtras(RSS_SOURCE, "small").last()
        assertEquals(listOf("Intro"), small.chapters.map { it.title })
        assertNotNull(small.transcript)
    }

    @Test fun aByteOrderMarkIsIgnored() {
        val json = """{"chapters":[{"startTime":1,"title":"A"}]}"""
        assertEquals(parseChaptersJson(json), parseChaptersJson("\uFEFF" + json))
        val vtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n"
        assertEquals(parseVttCues(vtt), parseVttCues("\uFEFF" + vtt))
        assertEquals(1, parseVttCues("\uFEFF" + vtt).size)
    }

    /** A feed with episode "i", whose chapters and transcript [answer] gives by the path asked for. */
    private suspend fun episode(answer: suspend (String) -> String) = testGraph(HttpClient(MockEngine { respond(answer(it.url.encodedPath)) }) { expectSuccess = true }).also { lib ->
        lib.db.subscriptions().upsert(Subscription(RSS_SOURCE, "https://p/feed", "Pod"))
        val transcripts = encodeTranscripts(listOf(TranscriptRef("https://p/i.vtt", "text/vtt")))
        lib.db.feed().upsertAll(listOf(FeedItem(RSS_SOURCE, "i", "https://p/feed", "Pod", ContentType.PODCAST, "i", "https://p/i.mp3", chaptersUrl = "https://p/i.json", transcripts = transcripts)))
    }

    private val chaptersJson = """{"chapters":[{"startTime":0,"title":"Intro"}]}"""
    private val oneLine = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n"

    @Test fun chaptersAndTranscriptAreAskedForTogetherAndComeAsTheyAnswer() = runBlocking<Unit> {
        val both = CompletableDeferred<Unit>()
        val shown = CompletableDeferred<Unit>()
        val lib = episode { path ->
            if (path == "/i.vtt") both.complete(Unit) else both.await()
            if (path == "/i.vtt") shown.await()
            if (path == "/i.vtt") oneLine else chaptersJson
        }
        val seen = withTimeout(10_000) { lib.streams.podcastExtras(RSS_SOURCE, "i").onEach { shown.complete(Unit) }.toList() }
        assertEquals(listOf(listOf("Intro") to null, listOf("Intro") to listOf(TranscriptCue(1_000, 2_000, "Hi"))), seen.map { e -> e.chapters.map { it.title } to e.transcript?.cues })
        assertEquals("und" to "vtt", seen.last().transcript?.track?.let { it.language to it.format })
    }

    @Test fun theEpisodeIsReadWhereTheCallerIs() = runBlocking<Unit> {
        val lib = testGraph()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { lib.streams.podcastExtras(RSS_SOURCE, "unknown").collect {} }
        // why: this database answers on the thread that asks, so only another thread leaves something to wait for
        assertTrue(job.isCompleted)
    }

    @Test fun oneThatFailsLeavesTheOther() = runBlocking<Unit> {
        val chapters = episode { if (it == "/i.vtt") error("down") else chaptersJson }.streams.podcastExtras(RSS_SOURCE, "i").toList().single()
        assertEquals(listOf("Intro"), chapters.chapters.map { it.title })
        assertNull(chapters.transcript)
        val transcript = episode { if (it == "/i.vtt") oneLine else error("down") }.streams.podcastExtras(RSS_SOURCE, "i").toList().single()
        assertEquals(emptyList(), transcript.chapters)
        assertNotNull(transcript.transcript)
    }

    @Test fun anEpisodePlaysWithoutAskingAndADownloadWaitsForBoth() = runBlocking<Unit> {
        var asked = 0
        val lib = episode {
            asked++
            if (it == "/i.vtt") oneLine else chaptersJson
        }
        val item = PlayItem(RSS_SOURCE, "i", ContentType.PODCAST, "i", "https://p/i.mp3")
        val playing = lib.streams.resolveMedia(item)
        assertEquals(0, asked)
        assertEquals("https://p/i.mp3", playing.streams.streams.single().url)
        assertEquals(emptyList(), playing.streams.subtitles)
        val download = lib.streams.resolveMedia(item, forDownload = true)
        assertEquals(listOf("Intro"), download.detail?.chapters?.map { it.title })
        assertEquals(listOf("und"), download.streams.subtitles.map { it.language })
    }

    @Test fun cancellingPodcastExtrasWhileTheFetchHangsCancelsTheCaller() = runBlocking<Unit> {
        val asked = CompletableDeferred<Unit>()
        val lib = testGraph(
            HttpClient(
                MockEngine {
                    asked.complete(Unit)
                    awaitCancellation()
                },
            ) { expectSuccess = true },
        )
        lib.db.subscriptions().upsert(Subscription(RSS_SOURCE, "https://p/feed", "Pod"))
        lib.db.feed().upsertAll(listOf(FeedItem(RSS_SOURCE, "i", "https://p/feed", "Pod", ContentType.PODCAST, "i", "https://p/i", chaptersUrl = "https://p/i.json")))
        var extras: PodcastExtras? = null
        val job = launch(start = CoroutineStart.UNDISPATCHED) { lib.streams.podcastExtras(RSS_SOURCE, "i").collect { extras = it } }
        withTimeout(10_000) { asked.await() }
        job.cancel()
        withTimeout(10_000) { job.join() }
        assertTrue(job.isCancelled)
        assertNull(extras)
    }
}
