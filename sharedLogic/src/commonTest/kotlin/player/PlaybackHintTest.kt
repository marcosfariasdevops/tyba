package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.ktor.http.decodeURLPart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val EXT = "hint.ext"

// why: streams() tells the server what it read, and answers with another server for each one that failed
private const val BUNDLE = """
globalThis.extension = {
  detail(id) { return { item: { id, type: "video", title: id, url: "https://e/" + id } }; },
  async streams(id) {
    await http.get("https://example.org/" + encodeURIComponent(JSON.stringify(playback)));
    return { streams: [{ url: "https://e/server" + playback.failedUrls.length, kind: "progressive", height: 720 }] };
  } };"""

/** docs/player.md: what the source is told before it is asked for streams, and the second ask after a failed playback. */
class PlaybackHintTest {
    private val threads = TestThreads()

    // why: the app's player runs on one thread, the main one
    private val main = TestThreads(threads = 1)
    private var now = 1_000_000L

    @AfterTest
    fun closeThreads() {
        threads.close()
        main.close()
    }

    private inner class Fixture(val graph: TestGraph, val engine: FakeEngine, val controller: PlayerController, val told: List<String>) {
        val loaded get() = engine.loaded.map { it.url.substringAfterLast('/') }

        suspend fun play() = main.run { controller.play(PlayItem(EXT, "a", ContentType.VIDEO, "Ta", "https://e/a")) }

        suspend fun await(p: (NowPlaying) -> Boolean): NowPlaying = withTimeout(10_000) { checkNotNull(controller.nowPlaying.first { it != null && p(it) }) }

        suspend fun awaitLoads(n: Int) = withTimeout(10_000) { while (engine.loaded.size < n || controller.nowPlaying.value?.loading != false) delay(5) }

        // why: a message of its own each time, so that the state is a new one even to a collector that missed the load in between
        fun breaks() = engine.state.update { it.copy(loaded = true, error = "broke ${engine.loaded.size}") }
    }

    private fun player(block: suspend Fixture.() -> Unit) = runTest {
        val told = copyOnWriteList<String>()
        val fetcher = HttpFetcher { req ->
            told += req.url.removePrefix("https://example.org/").decodeURLPart()
            HttpResponse(req.url, 200, emptyMap(), "")
        }
        val graph = TestGraph(testDatabase(), extensionHttp = fetcher, scope = CoroutineScope(UnconfinedTestDispatcher()), clock = { now })
        val scope = CoroutineScope(main.dispatcher + Job())
        try {
            val keys = Keys()
            graph.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            val info = lenientJson.encodeToString(manifest().copy(id = EXT, capabilities = setOf(Capability.DETAIL, Capability.STREAMS)))
            graph.db.extensions().upsertInstalled(InstalledExtension(EXT, "https://repo.test/index.json", "T", "1.0.0", info, BUNDLE, keys.sign(info.encodeToByteArray(), BUNDLE.encodeToByteArray())))
            threads.run {
                val engine = FakeEngine()
                val controller = main.run { PlayerController(graph, engine, scope) }
                graph.prefs.prefRows.filterNotNull().first()
                Fixture(graph, engine, controller, told).block()
            }
        } finally {
            scope.cancel()
        }
    }

    @Test fun theSourceIsToldTheQualityAndTheLanguagesBeforeItIsAsked() = player {
        graph.prefs.set(QualityPref, Quality.Max(480))
        graph.prefs.set(AudioLanguagePref, "ja")
        graph.prefs.set(SubtitlesLanguagePref, "pt")
        play()
        awaitLoads(1)
        val hint = told.single()
        assertEquals(true, """"maxHeight":480""" in hint, hint)
        assertEquals(true, """"audioLanguage":"ja"""" in hint, hint)
        assertEquals(true, """"subtitleLanguages":["pt"""" in hint, hint)
        assertEquals(true, """"failedUrls":[]""" in hint, hint)
    }

    @Test fun aPlaybackThatFailsAsksTheSourceAgainOnceWithWhatFailed() = player {
        play()
        awaitLoads(1)
        breaks()
        awaitLoads(2)
        assertEquals(listOf("server0", "server1"), loaded)
        assertNull(controller.nowPlaying.value?.error)
        assertEquals(true, """"failedUrls":["https://e/server0"]""" in told.last(), told.last())
    }

    @Test fun aPausedItemIsAskedForAgainAndStaysPaused() = player {
        main.run { controller.prepare(PlayItem(EXT, "a", ContentType.VIDEO, "Ta", "https://e/a")) }
        awaitLoads(1)
        breaks()
        awaitLoads(2)
        assertEquals(false, engine.state.value.playing)
    }

    @Test fun aSecondFailureIsAnErrorWhoseRetryStillSaysWhatFailed() = player {
        play()
        awaitLoads(1)
        breaks()
        awaitLoads(2)
        breaks()
        assertNotNull(await { it.error != null }.error)
        assertEquals(2, engine.loaded.size)
        main.run { controller.retry() }
        awaitLoads(3)
        assertEquals("server2", loaded.last())
    }

    @Test fun aPlaybackThatWentOnForAMinuteMayBeAskedForAgain() = player {
        play()
        awaitLoads(1)
        breaks()
        awaitLoads(2)
        // why: a minute of watching, told a few seconds at a time as an engine does
        repeat(15) {
            now += 5_000
            main.run { engine.state.update { s -> s.copy(started = true, playing = true, positionMillis = s.positionMillis + 5_000, durationMillis = 600_000) } }
            delay(20)
        }
        breaks()
        awaitLoads(3)
        assertNull(controller.nowPlaying.value?.error)
    }

    @Test fun aWaitThatGoesNowhereAlsoAsksAgain() = player {
        controller.patience.floor = 400
        play()
        awaitLoads(1)
        engine.state.update { it.copy(started = false, playing = true, buffering = true) }
        awaitLoads(2)
        assertEquals(listOf("server0", "server1"), loaded)
    }
}
