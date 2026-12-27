package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.encodeTranscripts
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val LENGTH = 600_000L

/** An episode's chapters and transcript come after its sound starts (docs/library.md, "Podcasts"). */
class PodcastExtrasArriveTest {
    private val threads = TestThreads()

    @AfterTest fun closeThreads() = threads.close()

    /** Holds the chapters and the transcript of every episode until each is let go; [cancelled] once a request was given up. */
    private class Server {
        val chapters = CompletableDeferred<Unit>()
        val transcript = CompletableDeferred<Unit>()
        val transcriptAsked = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        var transcriptStatus = HttpStatusCode.OK
    }

    private class Fixture(val graph: TestGraph, val engine: FakeEngine, val controller: PlayerController, val server: Server) {
        val shown get() = controller.nowPlaying.value!!
    }

    private fun episode(id: String) = PlayItem(RSS_SOURCE, id, ContentType.PODCAST, "T$id", "https://p/$id.mp3")

    private fun player(block: suspend Fixture.() -> Unit) = runTest {
        val server = Server()
        val http = HttpClient(
            MockEngine { req ->
                val transcript = req.url.encodedPath.endsWith(".vtt")
                if (transcript) server.transcriptAsked.complete(Unit)
                val answered = if (transcript) server.transcript else server.chapters
                try {
                    answered.await()
                } finally {
                    if (!answered.isCompleted) server.cancelled.complete(Unit)
                }
                when {
                    !transcript -> respond("""{"chapters":[{"startTime":0,"title":"Intro"},{"startTime":60,"title":"News"}]}""")
                    server.transcriptStatus != HttpStatusCode.OK -> respondError(server.transcriptStatus)
                    else -> respond("WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n")
                }
            },
        ) { expectSuccess = true }
        val graph = testGraph(http = http)
        val engine = FakeEngine()
        // why: the one thread of the app's player, where a late answer and the next item take turns
        val main = threads.dispatcher.limitedParallelism(1)
        val scope = CoroutineScope(main + Job())
        try {
            graph.db.subscriptions().upsert(Subscription(RSS_SOURCE, "f", "Pod"))
            graph.db.feed().upsertAll(
                listOf("a", "b").map { id ->
                    FeedItem(
                        RSS_SOURCE, id, "f", "Pod", ContentType.PODCAST, "T$id", "https://p/$id.mp3",
                        chaptersUrl = "https://p/$id.json", transcripts = encodeTranscripts(listOf(TranscriptRef("https://p/$id.vtt", "text/vtt"))),
                    )
                } + FeedItem(RSS_SOURCE, "bare", "f", "Pod", ContentType.PODCAST, "Tbare", "https://p/bare.mp3"),
            )
            withContext(main) { Fixture(graph, engine, PlayerController(graph, engine, scope), server).block() }
        } finally {
            scope.cancel()
        }
    }

    // why: Room and the requests run on real time, outside the test scheduler; the timeout only guards a hang
    private suspend fun <T> Flow<T>.await(p: (T) -> Boolean): T = withTimeout(10_000) { first(p) }

    private suspend fun Fixture.settle() = delay(200)

    @Test fun theSoundStartsAndEachExtraJoinsItWithoutALoadOrASeek() = player {
        graph.db.history().upsert(HistoryEntry(RSS_SOURCE, "a", ContentType.PODCAST, "t", "u", null, null, null, 60_000, LENGTH, 1, false))
        controller.play(episode("a"))
        assertEquals(60_000, engine.loaded.single().startMillis)
        assertEquals(false, shown.loading)
        assertEquals(emptyList(), shown.chapters)
        // Asked for while the chapters are still held
        withTimeout(10_000) { server.transcriptAsked.await() }
        engine.state.update { it.copy(positionMillis = 75_000, durationMillis = LENGTH) }

        server.chapters.complete(Unit)
        controller.nowPlaying.await { it!!.chapters.isNotEmpty() }
        assertEquals(listOf("Intro", "News"), shown.chapters.map { it.title })
        assertEquals(emptyList(), engine.added)

        server.transcript.complete(Unit)
        controller.nowPlaying.await { it!!.transcript.isNotEmpty() }
        assertEquals(listOf(TranscriptCue(1_000, 2_000, "Hi")), shown.transcript)
        assertEquals(listOf("Intro", "News"), shown.chapters.map { it.title })
        assertEquals(shown.streams!!.subtitles, engine.added)
        assertEquals("und", engine.added.single().language)
        assertEquals(1, engine.loaded.size)
        assertEquals(emptyList(), engine.seeks)
        assertEquals(75_000, engine.state.value.positionMillis)
        assertEquals(true, engine.state.value.playing)
        assertNull(engine.state.value.selectedSubtitle)
    }

    @Test fun aReloadTakesTheTranscriptWithIt() = player {
        server.transcript.complete(Unit)
        controller.play(episode("a"))
        controller.nowPlaying.await { it!!.transcript.isNotEmpty() }
        val track = engine.added.single()
        controller.setAudioOnly(true)
        assertEquals(2, engine.loaded.size)
        assertEquals(listOf(track), engine.loaded.last().subtitles)
        server.chapters.complete(Unit)
        controller.nowPlaying.await { it!!.chapters.isNotEmpty() }
        assertEquals(emptyList(), engine.added, "the reloaded source has it already")
    }

    @Test fun theCaptionsPickedLastShowOnceTheyArriveAlsoBesideOnesInsideTheFile() = player {
        graph.prefs.set(SubtitlesLanguagePref, "und")
        controller.play(episode("a"))
        engine.state.update { it.copy(subtitleTracks = listOf(Track("1", "English", "en"))) }
        settle()
        assertNull(engine.state.value.selectedSubtitle)
        server.transcript.complete(Unit)
        val picked = engine.state.await { it.selectedSubtitle != null }
        assertEquals(engine.added.single().url, picked.selectedSubtitle)
    }

    @Test fun captionsThatShowStayWhenTheTranscriptArrives() = player {
        controller.play(episode("a"))
        engine.state.update { it.copy(subtitleTracks = listOf(Track("1", "Undetermined", "und"))) }
        controller.selectSubtitle("1")
        server.transcript.complete(Unit)
        engine.state.await { it.subtitleTracks.size == 2 }
        settle()
        assertEquals("1", engine.state.value.selectedSubtitle)
    }

    @Test fun nothingLandsOnTheItemAfterAndTheRequestsEnd() = player {
        controller.play(episode("a"))
        withTimeout(10_000) { server.transcriptAsked.await() }
        controller.play(episode("bare"))
        withTimeout(10_000) { server.cancelled.await() }
        server.chapters.complete(Unit)
        server.transcript.complete(Unit)
        settle()
        assertEquals("bare", shown.item.itemId)
        assertEquals(emptyList(), shown.chapters)
        assertEquals(emptyList(), shown.transcript)
        assertEquals(emptyList(), engine.added)
    }

    @Test fun closingThePlayerEndsTheRequests() = player {
        controller.play(episode("a"))
        withTimeout(10_000) { server.transcriptAsked.await() }
        controller.close()
        withTimeout(10_000) { server.cancelled.await() }
        assertNull(controller.nowPlaying.value)
    }

    // why: Next at the end of the queue keeps the episode, which must not lose what is on its way
    @Test fun aNextThatGoesNowhereKeepsWhatIsOnItsWay() = player {
        controller.play(episode("a"))
        controller.next()
        server.chapters.complete(Unit)
        controller.nowPlaying.await { it!!.chapters.isNotEmpty() }
        assertEquals("a", shown.item.itemId)
        assertEquals(1, engine.loaded.size)
    }

    @Test fun aTranscriptThatFailsIsLeftOutInSilence() = player {
        server.transcriptStatus = HttpStatusCode.InternalServerError
        server.transcript.complete(Unit)
        server.chapters.complete(Unit)
        controller.play(episode("a"))
        controller.nowPlaying.await { it!!.chapters.isNotEmpty() }
        settle()
        assertNull(shown.error)
        assertEquals(emptyList(), shown.transcript)
        assertEquals(emptyList(), engine.added)
        assertEquals(true, engine.state.value.playing)
    }
}
