package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.encodeDetail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.encodeSubtitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateVideoPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.pointerIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import okio.Path
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun rss(id: String, type: ContentType = ContentType.PODCAST) = PlayItem(RSS_SOURCE, id, type, "T$id", "https://x/$id.mp3")

/** A queue over [items] whose pointer moves like Queue.kt's, with a gate on the move so a test can interrupt a load between the move and the start. */
private class GatedSource(val items: List<PlayItem>, var pointer: Int) : NavigationSource {
    val moved = CompletableDeferred<Unit>()
    val gate = CompletableDeferred<Unit>()
    var gateAdvance = false
    var gateRetreat = false

    override val queue = MutableStateFlow(emptyList<QueueEntry>())

    override suspend fun advanceQueue(): PlayItem? {
        if (pointer + 1 >= items.size) return null
        pointer++
        if (gateAdvance) {
            moved.complete(Unit)
            gate.await()
        }
        return items[pointer]
    }

    override suspend fun retreatQueue(playing: PlayItem): PlayItem? {
        if (gateRetreat) {
            moved.complete(Unit)
            // why: the move is already made when the interrupt arrives, so the gate does not observe the cancellation
            withContext(NonCancellable) { gate.await() }
        }
        if (pointer <= 0 || items[pointer].itemId != playing.itemId) return null
        pointer--
        return items[pointer]
    }

    override suspend fun nextEntry(np: NowPlaying): PlayItem? = null
    override suspend fun previousEntry(np: NowPlaying): PlayItem? = null
    override suspend fun entries(item: PlayItem, ref: EntryRef): EntriesPage? = null
    override suspend fun moreEntries(np: NowPlaying, ref: EntryRef): EntriesPage? = null
}

private const val SEG_BUNDLE = """globalThis.extension = {
  detail(id) { return { item: { id, type: "video", title: "D", url: "https://e/" + id }, description: "desc", chapters: [{ title: "Ch", startSeconds: 0 }] }; },
  streams(id) { return { streams: [{ url: "https://e/v.mp4", kind: "progressive", height: 720 }] }; },
  segments() { return [{ startSeconds: 10, endSeconds: 20, category: "sponsor" }]; } };"""

private const val PARTS_BUNDLE = """globalThis.extension = {
  detail(id, src) { return { item: { id, type: "video", title: "D", url: "https://e/" + id },
    parts: id === "v1" ? [{ id: "p1", title: "A" }, { id: "p2", title: "B" }, { id: "p3", title: "C" }] : [] }; },
  streams(id, src) { return { streams: [{ url: "https://e/" + id + "@" + src, kind: "progressive", height: 720 }] }; } };"""

// why: s1 has two entries, s2 one; ids are e<section><number>, and streams() echoes the id so a test sees which entry loaded
private const val SERIES_BUNDLE = """const ep = (s, n) => ({ id: "e" + s + n, type: "video", title: "S" + s + "E" + n, url: "https://e/e" + s + n });
globalThis.extension = {
  series(id) { return { id, title: "Show", url: "https://e/sr", sections: [{ id: "s1", title: "Section 1", number: 1 }, { id: "s2", title: "Section 2", number: 2 }] }; },
  section(seriesId, sectionId) { return sectionId === "s1" ? { items: [ep(1, 1), ep(1, 2)] } : { items: [ep(2, 1)] }; },
  streams(id) { return { streams: [{ url: "https://e/" + id, kind: "progressive", height: 720 }] }; } };"""

// why: the series call fails once the walk has to leave the section
private const val FAILING_SERIES_BUNDLE = """globalThis.extension = {
  series(id) { throw new Error("down"); },
  section(seriesId, sectionId) { return { items: [{ id: "e21", type: "video", title: "S2E1", url: "https://e/e21" }] }; },
  streams(id) { return { streams: [{ url: "https://e/" + id, kind: "progressive", height: 720 }] }; } };"""

// why: the series is known but its section fails to load, so the entries stay empty
private const val BROKEN_SECTION_BUNDLE = """globalThis.extension = {
  series(id) { return { id, title: "Show", url: "https://e/sr", sections: [{ id: "s1", title: "Section 1", number: 1 }, { id: "s2", title: "Section 2", number: 2 }] }; },
  section(seriesId, sectionId) { throw new Error("down"); },
  streams(id) { return { streams: [{ url: "https://e/" + id, kind: "progressive", height: 720 }] }; } };"""

// why: one section over two pages, e11 and e12 then e13
private const val PAGED_SERIES_BUNDLE = """const ep = n => ({ id: "e1" + n, type: "video", title: "E" + n, url: "https://e/e1" + n });
globalThis.extension = {
  series(id) { return { id, title: "Show", url: "https://e/sr", sections: [{ id: "s1", title: "Section 1", number: 1 }] }; },
  section(seriesId, sectionId, cursor) { return cursor === "p2" ? { items: [ep(3)] } : { items: [ep(1), ep(2)], nextCursor: "p2" }; },
  streams(id) { return { streams: [{ url: "https://e/" + id, kind: "progressive", height: 720 }] }; } };"""

// why: s1 has nine pages of one entry each, more than an opening reads of the section beside it; e18 and what follows it cannot be had while the page is down
private const val LONG_SERIES_BUNDLE = """const ep = (s, n) => ({ id: "e" + s + n, type: "video", title: "S" + s + "E" + n, url: "https://e/e" + s + n });
globalThis.extension = {
  series(id) { return { id, title: "Show", url: "https://e/sr", sections: [{ id: "s1", title: "Section 1", number: 1 }, { id: "s2", title: "Section 2", number: 2 }] }; },
  section(seriesId, sectionId, cursor) {
    const n = Number(cursor || 1);
    if (seriesId === "down" && n === 8) throw new Error("down");
    return sectionId === "s2" ? { items: [ep(2, 1)] } : { items: [ep(1, n)], nextCursor: n < 9 ? String(n + 1) : undefined };
  },
  streams(id) { return { streams: [{ url: "https://e/" + id, kind: "progressive", height: 720 }] }; } };"""

// why: one section of four entries, whose streams take a request each, so a test can hold the load of one
private const val HELD_SERIES_BUNDLE = """const ep = n => ({ id: "e1" + n, type: "video", title: "E" + n, url: "https://e/e1" + n });
globalThis.extension = {
  series(id) { return { id, title: "Show", url: "https://e/sr", sections: [{ id: "s1", title: "Section 1", number: 1 }] }; },
  section(seriesId, sectionId) { return { items: [ep(1), ep(2), ep(3), ep(4)] }; },
  async streams(id) { await http.get("https://example.org/" + id); return { streams: [{ url: "https://e/" + id, kind: "progressive", height: 720 }] }; } };"""

private const val LANG_BUNDLE = """globalThis.extension = {
  streams(id) { return {
    streams: [{ url: "https://e/v.mp4", kind: "video-only", height: 720 },
      { url: "https://e/pt.m4a", kind: "audio-only", language: "pt", label: "Portuguese (dubbed)" },
      { url: "https://e/en.m4a", kind: "audio-only", language: "en", label: "English (original)", original: true }],
    subtitles: [{ url: "https://e/en.vtt", language: "en", translateUrl: "https://e/en.vtt?tlang={lang}" }],
    translations: ["pt", "ja"] }; } };"""

private const val BCC_BUNDLE = """globalThis.extension = {
  streams(id) { return { streams: [{ url: "https://e/v.mp4", kind: "progressive", height: 720 }],
    subtitles: [{ url: "https://e/s?id=1", language: "zh", format: "bcc" }, { url: "https://e/en.vtt", language: "en" }] }; } };"""

class ControllerTest {
    private val threads = TestThreads()

    // why: the controller reads each engine state by itself too, and on another thread the test would look before the captions are picked
    private val main = TestThreads(threads = 1)

    @AfterTest
    fun closeThreads() {
        main.close()
        threads.close()
    }

    // why: Room flows and the extension timeout run on real time, outside the test scheduler; the timeout only guards a hang
    private suspend fun <T> Flow<T>.await(p: (T) -> Boolean): T = threads.run { withTimeout(10_000) { first(p) } }

    private val sponsor = SegmentCategory.SPONSOR

    private fun TestScope.setup(): Triple<TestGraph, FakeEngine, PlayerController> {
        val l = testGraph()
        val e = FakeEngine()
        return Triple(l, e, PlayerController(l, e, backgroundScope))
    }

    private suspend fun TestGraph.row(id: String) = db.history().get(RSS_SOURCE, id)

    @Test fun resumeFromHistory() = runTest {
        val (l, e, c) = setup()
        l.db.history().upsert(HistoryEntry(RSS_SOURCE, "a", ContentType.PODCAST, "t", "u", null, null, null, 60_000, 600_000, 1, false))
        l.db.history().upsert(HistoryEntry(RSS_SOURCE, "b", ContentType.PODCAST, "t", "u", null, null, null, 590_000, 600_000, 1, true))
        c.play(rss("a"))
        assertEquals(60_000, e.loaded.last().startMillis)
        assertEquals(StreamKind.PROGRESSIVE, e.loaded.last().kind)
        assertEquals("https://x/a.mp3", e.loaded.last().url)
        c.play(rss("b"))
        assertEquals(0, e.loaded.last().startMillis)
        assertEquals(false, c.nowPlaying.value!!.loading)
    }

    @Test fun aShortItemOrOneWatchedPastNinetyPercentOpensAtTheStart() = runTest {
        val (l, e, c) = setup()
        // a song of 4 minutes left at 1:00, a video of 10 minutes left at 9:10, a podcast of 10 minutes left at 5:00
        l.db.history().upsert(HistoryEntry(RSS_SOURCE, "song", ContentType.MUSIC, "t", "u", null, null, null, 60_000, 240_000, 1, false))
        l.db.history().upsert(HistoryEntry(RSS_SOURCE, "credits", ContentType.VIDEO, "t", "u", null, null, null, 550_000, 600_000, 1, false))
        l.db.history().upsert(HistoryEntry(RSS_SOURCE, "half", ContentType.PODCAST, "t", "u", null, null, null, 300_000, 600_000, 1, false))
        c.play(rss("song", ContentType.MUSIC))
        assertEquals(0, e.loaded.last().startMillis)
        c.play(rss("credits", ContentType.VIDEO))
        assertEquals(0, e.loaded.last().startMillis)
        c.play(rss("half"))
        assertEquals(300_000, e.loaded.last().startMillis)
    }

    @Test fun anItemPlayedToItsEndOpensAtTheStartNextTime() = runTest {
        val (l, e, c) = setup()
        c.play(rss("a"))
        e.state.update { it.copy(loaded = true, started = true, playing = true, positionMillis = 600_000, durationMillis = 600_000) }
        c.onEvent(EngineEvent.Ended)
        assertEquals(true, l.row("a")?.finished)
        c.close()
        c.play(rss("a"))
        assertEquals(0, e.loaded.last().startMillis)
    }

    @Test fun bookmarkStartOverridesResumePoint() = runTest {
        val (l, e, c) = setup()
        l.db.history().upsert(HistoryEntry(RSS_SOURCE, "a", ContentType.PODCAST, "t", "u", null, null, null, 60_000, 600_000, 1, false))
        c.play(rss("a"), startMillis = 123_000)
        assertEquals(123_000, e.loaded.last().startMillis)
    }

    @Test fun audioSwitchesReachTheEngineAndSurviveARestart() = runTest {
        val (l, e, c) = setup()
        e.silenceSkippedFlow.await { !it }
        c.setSkipSilence(true)
        c.setNormalizeVolume(true)
        e.silenceSkippedFlow.await { it }
        e.volumeNormalizedFlow.await { it }
        assertEquals("true", l.db.settings().get(SKIP_SILENCE_SETTING))
        assertEquals("true", l.db.settings().get(NORMALIZE_VOLUME_SETTING))
        val e2 = FakeEngine()
        PlayerController(l, e2, backgroundScope)
        e2.silenceSkippedFlow.await { it }
        e2.volumeNormalizedFlow.await { it }
        c.setSkipSilence(false)
        e.silenceSkippedFlow.await { !it }
        assertNull(l.db.settings().get(SKIP_SILENCE_SETTING))
    }

    @Test fun endOfItemSleepPausesInsteadOfAdvancing() = runTest {
        val (l, e, c) = setup()
        l.queueRepository.enqueue(rss("a"))
        l.queueRepository.enqueue(rss("b"))
        c.play(rss("a"))
        c.sleepTimer.endOfItem()
        c.onEvent(EngineEvent.Ended)
        assertEquals("a", c.nowPlaying.value!!.item.itemId)
        assertFalse(e.state.value.playing)
        assertEquals(SleepState.Off, c.sleepTimer.state.value)
    }

    @Test fun musicStartsAudioOnlyWhenSet() = runTest {
        val (l, e, c) = setup()
        c.play(rss("m", ContentType.MUSIC))
        assertEquals(false, e.loaded.last().audioOnly)
        l.prefs.set(MusicAudioOnlyPref, true)
        c.play(rss("m", ContentType.MUSIC))
        assertEquals(true, e.loaded.last().audioOnly)
        assertEquals(true, c.nowPlaying.value!!.audioOnly)
        c.play(rss("p"))
        assertEquals(false, e.loaded.last().audioOnly)
    }

    @Test fun progressOnPause() = runTest {
        val (l, _, c) = setup()
        c.play(rss("a"))
        c.onState(EngineState(loaded = true, started = true, playing = true, positionMillis = 30_000, durationMillis = 600_000))
        c.onState(EngineState(loaded = true, started = true, playing = false, positionMillis = 31_000, durationMillis = 600_000))
        assertEquals(31_000, l.row("a")!!.positionMillis)
        l.db.history().deleteAll()
        l.prefs.set(HistoryPausedPref, true)
        c.onState(EngineState(loaded = true, started = true, playing = true, positionMillis = 40_000, durationMillis = 600_000))
        c.onState(EngineState(loaded = true, started = true, playing = false, positionMillis = 41_000, durationMillis = 600_000))
        assertNull(l.row("a"))
    }

    private suspend fun TestGraph.sql(vararg statements: String) = db.useWriterConnection { tx ->
        for (statement in statements) tx.usePrepared(statement) { it.step() }
    }

    private suspend fun TestGraph.failHistoryWrites() = sql(
        "CREATE TRIGGER fail_history_i BEFORE INSERT ON history BEGIN SELECT RAISE(ABORT, 'disk full'); END",
        "CREATE TRIGGER fail_history_u BEFORE UPDATE ON history BEGIN SELECT RAISE(ABORT, 'disk full'); END",
    )

    private suspend fun TestGraph.allowHistoryWrites() = sql("DROP TRIGGER fail_history_i", "DROP TRIGGER fail_history_u")

    // why: the controller's own collector runs onState on the test scheduler; a pause after playing is the tick that records progress
    private fun TestScope.recordingTick(e: FakeEngine, position: Long) {
        e.state.update { it.copy(loaded = true, started = true, playing = true, positionMillis = position - 1_000, durationMillis = 600_000) }
        runCurrent()
        e.state.update { it.copy(playing = false, positionMillis = position) }
        runCurrent()
    }

    @Test fun aDatabaseErrorDoesNotStopProgressSaves() = runTest {
        val (l, e, c) = setup()
        c.play(rss("a"))
        runCurrent()
        l.failHistoryWrites()
        recordingTick(e, 31_000)
        l.allowHistoryWrites()
        recordingTick(e, 41_000)
        assertEquals(41_000, l.row("a")!!.positionMillis)
    }

    @Test fun aFailedSaveDoesNotBlockTheNextItem() = runTest {
        val (l, e, c) = setup()
        c.play(rss("a"))
        l.failHistoryWrites()
        c.play(rss("b"))
        assertEquals("https://x/b.mp3", e.loaded.last().url)
        assertEquals("b", c.nowPlaying.value!!.item.itemId)
    }

    @Test fun anInterruptedNextKeepsThePointerOnThePlayingItem() = runTest {
        val items = listOf(rss("a"), rss("b"), rss("c"))
        val source = GatedSource(items, pointer = 0).also { it.gateAdvance = true }
        val c = PlayerController(playerParts(testGraph()), FakeEngine(), backgroundScope, { "en" }, tempDirectory(), source)
        c.play(items[0])
        val next = backgroundScope.launch { c.next() }
        source.moved.await()
        val previous = backgroundScope.launch { c.previous() }
        runCurrent()
        source.gate.complete(Unit)
        threads.run { withTimeout(10_000) { next.join() } }
        previous.join()
        assertEquals(items[source.pointer].itemId, c.nowPlaying.value!!.item.itemId)
        assertEquals("a", c.nowPlaying.value!!.item.itemId)
    }

    @Test fun anInterruptedPreviousKeepsTheBackStackEntry() = runTest {
        val items = listOf(rss("a"), rss("b"))
        val source = GatedSource(items, pointer = -1).also { it.gateRetreat = true }
        val e = FakeEngine()
        val c = PlayerController(playerParts(testGraph()), e, backgroundScope, { "en" }, tempDirectory(), source)
        c.play(items[0])
        c.play(items[1])
        val first = backgroundScope.launch { c.previous() }
        source.moved.await()
        val second = backgroundScope.launch { c.previous() }
        runCurrent()
        source.gate.complete(Unit)
        first.join()
        second.join()
        assertEquals("a", c.nowPlaying.value!!.item.itemId)
    }

    @Test fun watchSessionCountsPlayingTimeOnly() = runTest {
        var now = 1_000_000L
        val l = testGraph(clock = { now })
        val e = FakeEngine()
        val c = PlayerController(l, e, backgroundScope)
        c.play(rss("a"))
        fun state(playing: Boolean, buffering: Boolean = false) = EngineState(loaded = true, started = true, playing = playing, buffering = buffering, positionMillis = 1_000, durationMillis = 600_000)
        for (i in 0..12) {
            c.onState(state(true))
            now += 1_000
        }
        c.onState(state(true, buffering = true))
        now += 30_000
        c.onState(state(false))
        now += 60_000
        c.play(rss("b"))
        val rows = l.db.watchSessions().list()
        assertEquals(listOf("a"), rows.map { it.itemId })
        assertEquals(13_000, rows.single().watchedMillis)
    }

    @Test fun endedAdvancesQueueAndPreviousGoesBack() = runTest {
        val (l, e, c) = setup()
        l.queueRepository.enqueue(rss("b"))
        e.navigationFlow.await { it == (false to true) }
        c.play(rss("a"))
        e.state.value = EngineState(loaded = true, started = true, playing = true, positionMillis = 600_000, durationMillis = 600_000)
        c.onEvent(EngineEvent.Ended)
        assertEquals(true, l.row("a")!!.finished)
        assertEquals("b", c.nowPlaying.value!!.item.itemId)
        e.navigationFlow.await { it == (true to false) }
        c.previous() // b is at ~0 s
        assertEquals("a", c.nowPlaying.value!!.item.itemId)
        assertEquals(listOf("b"), l.queueRepository.queue().first().map { it.itemId })
    }

    @Test fun anEngineErrorShowsOnNowPlayingAndAsANotice() = runTest {
        val (_, e, c) = setup()
        val notices = mutableListOf<PlayerNotice>()
        backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) { c.notices.collect { notices += it } }
        c.play(rss("a"))
        e.state.update { it.copy(started = true, error = "HTTP 403") }
        c.onState(e.state.value)
        assertEquals("HTTP 403", c.nowPlaying.value!!.error)
        assertEquals(PlayerNotice.Failed("HTTP 403"), notices.last())
    }

    @Test fun aPrematureEndIsNotFinished() = runTest {
        val (l, e, c) = setup()
        l.queueRepository.enqueue(rss("b"))
        e.navigationFlow.await { it == (false to true) }
        c.play(rss("a"))
        e.state.value = EngineState(loaded = true, started = true, playing = true, positionMillis = 100_000, durationMillis = 600_000)
        c.onEvent(EngineEvent.Ended)
        assertEquals("a", c.nowPlaying.value!!.item.itemId)
        assertNotEquals(true, l.row("a")?.finished)
        assertNotNull(c.nowPlaying.value!!.error)
    }

    @Test fun anEndWithinAnEstimatedDurationsMarginIsTheEnd() = runTest {
        val (l, e, c) = setup()
        l.queueRepository.enqueue(rss("b"))
        e.navigationFlow.await { it == (false to true) }
        c.play(rss("a"))
        e.state.value = EngineState(loaded = true, started = true, playing = true, positionMillis = 570_000, durationMillis = 600_000)
        c.onEvent(EngineEvent.Ended)
        assertNull(c.nowPlaying.value?.error)
        assertEquals(true, l.row("a")?.finished)
    }

    @Test fun aLongItemDroppedMinutesBeforeItsEndIsNotFinished() = runTest {
        val (l, e, c) = setup()
        l.queueRepository.enqueue(rss("b"))
        e.navigationFlow.await { it == (false to true) }
        c.play(rss("a"))
        e.state.value = EngineState(loaded = true, started = true, playing = true, positionMillis = 6_600_000, durationMillis = 7_200_000)
        c.onEvent(EngineEvent.Ended)
        assertEquals("a", c.nowPlaying.value!!.item.itemId)
        assertNotEquals(true, l.row("a")?.finished)
        assertNotNull(c.nowPlaying.value!!.error)
    }

    @Test fun theQueueStopsBeforeAComicAndHandsItToTheSink() = runTest {
        val (l, _, c) = setup()
        val handed = mutableListOf<String>()
        c.unplayable = UnplayableSink { handed += it.itemId }
        l.queueRepository.enqueue(rss("comic", ContentType.COMIC))
        c.play(rss("a"))
        c.next()
        assertEquals("a", c.nowPlaying.value!!.item.itemId)
        assertEquals(listOf("comic"), handed)
    }

    @Test fun previousHandsAQueuedComicToTheSinkAndKeepsPlaying() = runTest {
        val (l, _, c) = setup()
        val handed = mutableListOf<String>()
        c.unplayable = UnplayableSink { handed += it.itemId }
        l.queueRepository.enqueue(rss("comic", ContentType.COMIC))
        l.queueRepository.enqueue(rss("b"))
        c.play(rss("x"))
        c.next()
        c.next()
        assertEquals("b", c.nowPlaying.value!!.item.itemId)
        c.previous()
        assertEquals(listOf("comic", "comic"), handed)
        assertEquals("b", c.nowPlaying.value!!.item.itemId)
    }

    @Test fun openingAComicNeverReachesTheEngine() = runTest {
        val (_, e, c) = setup()
        val handed = mutableListOf<String>()
        c.unplayable = UnplayableSink { handed += it.itemId }
        c.open(rss("comic", ContentType.COMIC))
        c.play(rss("comic2", ContentType.COMIC))
        c.prepare(rss("comic3", ContentType.COMIC))
        assertEquals(listOf("comic", "comic2", "comic3"), handed)
        assertNull(c.nowPlaying.value)
        assertFalse(e.state.value.playing)
    }

    @Test fun nextAndPreviousWalkThePersistedQueue() = runTest {
        val (l, _, c) = setup()
        listOf("a", "b", "c").forEach { l.queueRepository.enqueue(rss(it)) }
        c.play(rss("x"))
        c.next()
        c.next()
        assertEquals("b", c.nowPlaying.value!!.item.itemId)
        c.previous()
        assertEquals("a", c.nowPlaying.value!!.item.itemId)
        val q = l.queueRepository.queue().first()
        assertEquals(listOf("a", "b", "c"), q.map { it.itemId })
        assertEquals(0, q.pointerIndex())
        c.next()
        assertEquals("b", c.nowPlaying.value!!.item.itemId)
    }

    @Test fun performRunsPlaybackActions() = runTest {
        val (l, e, c) = setup()
        l.queueRepository.enqueue(rss("b"))
        c.play(rss("a"))
        e.state.update { it.copy(durationMillis = 100_000, positionMillis = 10_000, subtitleTracks = listOf(Track("s1", null, "en"))) }
        assertTrue(c.perform(PlayerAction.TogglePlay))
        assertFalse(e.state.value.playing)
        assertTrue(c.perform(PlayerAction.TogglePlay))
        assertTrue(e.state.value.playing)
        assertTrue(c.perform(PlayerAction.SeekBy(5_000)))
        assertEquals(15_000L, e.seeks.last())
        assertTrue(c.perform(PlayerAction.SeekToFraction(0.5f)))
        assertEquals(50_000L, e.seeks.last())
        assertTrue(c.perform(PlayerAction.Volume(-0.5f)))
        assertEquals(0.5f, e.state.value.volume)
        assertTrue(c.perform(PlayerAction.ToggleMute))
        assertTrue(e.state.value.muted)
        e.pause()
        assertTrue(c.perform(PlayerAction.FrameStep(false)))
        assertEquals(listOf(false), e.frameSteps)
        assertTrue(c.perform(PlayerAction.Speed(true)))
        assertEquals(1.25f, e.state.value.speed)
        assertTrue(c.perform(PlayerAction.ToggleSubtitles))
        assertEquals("s1", e.state.value.selectedSubtitle)
        assertTrue(c.perform(PlayerAction.Next))
        c.nowPlaying.await { it?.item?.itemId == "b" }
        e.state.update { it.copy(positionMillis = 0) }
        assertTrue(c.perform(PlayerAction.Previous))
        c.nowPlaying.await { it?.item?.itemId == "a" }
        val before = e.state.value
        val seeks = e.seeks.size
        for (a in listOf(PlayerAction.ToggleFullscreen, PlayerAction.ToggleTheater, PlayerAction.ToggleStats, PlayerAction.Screenshot)) assertFalse(c.perform(a))
        assertEquals(before, e.state.value)
        assertEquals(seeks, e.seeks.size)
    }

    @Test fun volumeRule() = runTest {
        val (_, e, c) = setup()
        e.state.update { it.copy(volume = 0.8f, muted = true) }
        c.perform(PlayerAction.Volume(0.05f))
        assertEquals(0.05f, e.state.value.volume, 1e-6f)
        assertFalse(e.state.value.muted)
        e.state.update { it.copy(volume = 0.5f, muted = false) }
        c.stepVolume(0.05f)
        assertEquals(0.55f, e.state.value.volume, 1e-6f)
        c.stepVolume(1f)
        assertEquals(1f, e.state.value.volume)
        c.stepVolume(-2f)
        assertEquals(0f, e.state.value.volume)
        c.toggleMute()
        assertTrue(e.state.value.muted)
        c.toggleMute()
        assertFalse(e.state.value.muted)
        c.toggleMute()
        c.setVolume(0.3f)
        assertEquals(0.3f, e.state.value.volume)
        assertFalse(e.state.value.muted)
    }

    @Test fun frameStepOnlyWhilePaused() = runTest {
        val (_, e, c) = setup()
        c.play(rss("a"))
        c.frameStep(true)
        assertEquals(emptyList(), e.frameSteps)
        c.togglePlay()
        c.frameStep(true)
        assertEquals(listOf(true), e.frameSteps)
    }

    @Test fun controlsFollowState() = runTest {
        val (_, e, c) = setup()
        advanceUntilIdle()
        assertNull(c.controls.value)
        c.play(rss("a"))
        advanceUntilIdle()
        runCurrent()
        assertEquals("1×", c.controls.value!!.speedLabel)
        e.setSpeed(1.5f)
        advanceUntilIdle()
        runCurrent()
        assertEquals("1.5×", c.controls.value!!.speedLabel)
    }

    @Test fun loopReplaysInsteadOfNext() = runTest {
        val (l, e, c) = setup()
        l.queueRepository.enqueue(rss("b"))
        c.play(rss("a"))
        c.setLoop(true)
        e.state.value = EngineState(loaded = true, started = true, playing = false, positionMillis = 600_000, durationMillis = 600_000)
        c.onEvent(EngineEvent.Ended)
        assertEquals("a", c.nowPlaying.value!!.item.itemId)
        assertEquals(0, e.seeks.last())
        assertTrue(e.state.value.playing)
        assertEquals(listOf("b"), l.queueRepository.queue().first().map { it.itemId })
    }

    @Test fun failedItemDoesNotLeaveThePreviousOnePlaying() = runTest {
        val (_, e, c) = setup()
        c.play(rss("a"))
        assertTrue(e.state.value.playing)
        c.play(PlayItem("ext.none", "v1", ContentType.VIDEO, "T", "https://e/v1"))
        assertNotNull(c.nowPlaying.value!!.error)
        assertFalse(e.state.value.playing)
    }

    private suspend fun TestGraph.install(id: String, bundle: String, capabilities: Set<Capability>, segmentSources: List<String> = emptyList()) {
        val keys = Keys()
        db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(manifest().copy(id = id, capabilities = capabilities, segmentSources = segmentSources))
        db.extensions().upsertInstalled(InstalledExtension(id, "https://repo.test/index.json", "X", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())))
    }

    private fun sponsorBlockBody(id: String) = """[{"videoID":"$id","segments":[{"category":"sponsor","segment":[10,20]}]}]"""

    @Test fun mediaLoadsWithoutWaitingForSegmentsAndTheyArriveLater() = runTest {
        val gate = CompletableDeferred<Unit>()
        val l = testGraph(
            http = HttpClient(
                MockEngine {
                    gate.await()
                    respond(sponsorBlockBody("aaaaaaaaaaa"))
                },
            ),
        )
        val e = FakeEngine()
        val realScope = CoroutineScope(threads.dispatcher + Job())
        val c = PlayerController(l, e, realScope)
        try {
            l.install("youtube", SEG_BUNDLE, setOf(Capability.DETAIL, Capability.STREAMS))
            l.prefs.set(IntegrationSwitch.SPONSORBLOCK.pref, true)
            threads.run { c.play(PlayItem("youtube", "aaaaaaaaaaa", ContentType.VIDEO, "t", "https://www.youtube.com/watch?v=aaaaaaaaaaa")) }
            assertEquals(1, e.loaded.size)
            assertFalse(c.nowPlaying.value!!.loading)
            assertTrue(c.nowPlaying.value!!.segments.isEmpty())
            gate.complete(Unit)
            c.nowPlaying.await { it!!.segments.isNotEmpty() }
            assertEquals(sponsor, c.nowPlaying.value!!.segments.single().category)
        } finally {
            realScope.cancel()
        }
    }

    @Test fun segmentsOfAnItemTheUserLeftNeverLandOnTheNextOne() = runTest {
        val gate = CompletableDeferred<Unit>()
        val l = testGraph(
            http = HttpClient(
                MockEngine { req ->
                    if (req.url.encodedPath.endsWith(hashPrefixOf("aaaaaaaaaaa"))) gate.await()
                    respond(sponsorBlockBody("aaaaaaaaaaa"))
                },
            ),
        )
        val e = FakeEngine()
        val realScope = CoroutineScope(threads.dispatcher + Job())
        val c = PlayerController(l, e, realScope)
        try {
            l.install("youtube", SEG_BUNDLE, setOf(Capability.DETAIL, Capability.STREAMS))
            l.prefs.set(IntegrationSwitch.SPONSORBLOCK.pref, true)
            threads.run { c.play(PlayItem("youtube", "aaaaaaaaaaa", ContentType.VIDEO, "t", "https://www.youtube.com/watch?v=aaaaaaaaaaa")) }
            threads.run { c.play(PlayItem("youtube", "bbbbbbbbbbb", ContentType.VIDEO, "t", "https://www.youtube.com/watch?v=bbbbbbbbbbb")) }
            gate.complete(Unit)
            threads.run { delay(200) }
            assertEquals("bbbbbbbbbbb", c.nowPlaying.value!!.item.itemId)
            assertTrue(c.nowPlaying.value!!.segments.isEmpty())
        } finally {
            realScope.cancel()
        }
    }

    private fun hashPrefixOf(id: String) = io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.hashPrefix(id)

    @Test fun loopingAsksSegmentsAgainOnEveryPass() = runTest {
        val l = testGraph()
        val e = FakeEngine()
        val realScope = CoroutineScope(threads.dispatcher + Job())
        val c = PlayerController(l, e, realScope)
        try {
            l.install("seg.ext", SEG_BUNDLE, setOf(Capability.DETAIL, Capability.STREAMS, Capability.SEGMENTS), listOf("seg.ext"))
            threads.run { c.play(PlayItem("seg.ext", "v1", ContentType.VIDEO, "t", "https://e/v1")) }
            c.nowPlaying.await { it!!.segments.isNotEmpty() }
            c.setLoop(true)
            val playing = EngineState(loaded = true, started = true, playing = true, positionMillis = 12_000, durationMillis = 60_000)
            c.onState(playing)
            assertEquals(20_000, e.seeks.last())
            c.onEvent(EngineEvent.Ended)
            assertEquals(0, e.seeks.last())
            c.onState(playing)
            assertEquals(20_000, e.seeks.last())
            assertEquals(3, e.seeks.size)
        } finally {
            realScope.cancel()
        }
    }

    // why: Media3 seeks to the start by itself before it passes on a Play from the notification or a headset
    @Test fun playAgainAfterTheEndAsksSegmentsAgainAlsoWhenTheSystemSeeksFirst() = listOf(false, true).forEach { system ->
        runTest {
            val l = testGraph()
            val e = FakeEngine()
            val realScope = CoroutineScope(threads.dispatcher + Job())
            val c = PlayerController(l, e, realScope)
            try {
                l.install("seg.ext", SEG_BUNDLE, setOf(Capability.DETAIL, Capability.STREAMS, Capability.SEGMENTS), listOf("seg.ext"))
                threads.run { c.play(PlayItem("seg.ext", "v1", ContentType.VIDEO, "t", "https://e/v1")) }
                c.nowPlaying.await { it!!.segments.isNotEmpty() }
                val playing = EngineState(loaded = true, started = true, playing = true, positionMillis = 12_000, durationMillis = 60_000)
                c.onState(playing)
                e.state.value = playing.copy(playing = false, ended = true, positionMillis = 60_000)
                if (system) c.seekTo(0)
                c.setPlaying(true)
                c.onState(playing)
                assertEquals(listOf(20_000L, 0L, 20_000L), e.seeks)
            } finally {
                realScope.cancel()
            }
        }
    }

    @Test fun captionsTranslatedForAnItemTheUserLeftAreDropped() = runTest {
        val gate = CompletableDeferred<Unit>()
        val served = CompletableDeferred<Unit>()
        val http = io.ktor.client.HttpClient(
            io.ktor.client.engine.mock.MockEngine { req ->
                if (req.url.toString().contains("tlang")) {
                    gate.await()
                    served.complete(Unit)
                }
                respond("")
            },
        )
        val l = testGraph(http = http)
        val fake = FakeEngine()
        val e = object : PlayerEngine by fake {
            override val subtitleFormats = emptySet<io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.SubtitleFormat>()
        }
        val realScope = CoroutineScope(threads.dispatcher + Job())
        val c = PlayerController(l, e, realScope, systemLanguage = { "pt" }, subtitleDir = tempDirectory())
        try {
            l.install("lang.ext", LANG_BUNDLE, setOf(Capability.STREAMS))
            threads.run { c.play(PlayItem("lang.ext", "v1", ContentType.VIDEO, "t", "https://e/v1")) }
            c.translateSubtitles("ja")
            threads.run { c.play(rss("b")) }
            val loads = fake.loaded.size
            gate.complete(Unit)
            threads.run {
                withTimeout(5_000) { served.await() }
                delay(200)
            }
            assertEquals("b", c.nowPlaying.value!!.item.itemId)
            assertNull(c.nowPlaying.value!!.subtitleTranslation)
            assertEquals(loads, fake.loaded.size)
        } finally {
            realScope.cancel()
        }
    }

    @Test fun reloadKeepsTheSessionSpeed() = runTest {
        val (l, e, c) = setup()
        l.prefs.set(SpeedPref, 1.25f)
        c.play(rss("a"))
        assertEquals(1.25f, e.state.value.speed)
        c.setSpeed(1.5f)
        c.setAudioOnly(true)
        assertEquals(2, e.loaded.size)
        assertEquals(1.5f, e.state.value.speed)
        c.play(rss("live", ContentType.LIVE))
        assertEquals(1f, e.state.value.speed)
        e.setSpeed(2f)
        c.setAudioOnly(false)
        assertEquals(1f, e.state.value.speed)
    }

    @Test fun reloadKeepsTheRelay() = runTest {
        val (_, e, c) = setup()
        c.play(rss("a"))
        c.setAudioOnly(true)
        assertEquals(2, e.loaded.size)
        assertEquals(e.loaded.first().relay, e.loaded.last().relay)
        assertEquals(c.nowPlaying.value?.relay, e.loaded.last().relay)
    }

    @Test fun eachLoadAppliesTheCaptionsPickAgain() = runTest {
        val (_, e, c) = setup()
        val tracks = listOf(Track("1", "English", "en"), Track("2", "Deutsch", "de-DE"))
        c.play(rss("a"))
        e.state.value = EngineState(loaded = true, subtitleTracks = tracks)
        c.selectSubtitle("2")
        c.setAudioOnly(true)
        assertEquals(2, e.loaded.size)
        assertNull(e.state.value.selectedSubtitle)
        c.onState(EngineState(loaded = true, subtitleTracks = tracks))
        assertEquals("2", e.state.value.selectedSubtitle)
        c.setAudioOnly(false)
        e.state.update { it.copy(subtitleTracks = tracks, selectedSubtitle = null) }
        c.onState(e.state.value)
        assertEquals("2", e.state.value.selectedSubtitle)
    }

    @Test fun captionsWithoutALanguageStayThroughAReloadOnly() = runTest {
        val (_, e, c) = setup()
        val tracks = listOf(Track("1", "2 English", null), Track("2", "3 Portuguese", null))
        c.play(rss("a"))
        e.state.value = EngineState(loaded = true, subtitleTracks = tracks)
        c.selectSubtitle("2")
        c.setAudioOnly(true)
        c.onState(EngineState(loaded = true, subtitleTracks = tracks))
        assertEquals("2", e.state.value.selectedSubtitle)
        c.selectSubtitle(null)
        c.setAudioOnly(false)
        c.onState(EngineState(loaded = true, subtitleTracks = tracks))
        assertNull(e.state.value.selectedSubtitle)
        c.selectSubtitle("2")
        // What the track is called says nothing about the captions of another item
        c.play(rss("b"))
        c.onState(EngineState(loaded = true, subtitleTracks = tracks))
        assertNull(e.state.value.selectedSubtitle)
    }

    @Test fun captionsOfOneNameAreToldApartAfterAReloadAndARetry() = runTest {
        val (_, e, c) = setup()
        val tracks = listOf(Track("1", "film", null), Track("2", "film", null))
        c.play(rss("a"))
        e.state.value = EngineState(loaded = true, subtitleTracks = tracks)
        c.selectSubtitle("2")
        c.setAudioOnly(true)
        c.onState(EngineState(loaded = true, subtitleTracks = tracks))
        assertEquals("2", e.state.value.selectedSubtitle)
        // Fails once, and once more before the retry has any captions
        repeat(2) {
            e.state.update { it.copy(error = "the connection ended") }
            c.onState(e.state.value)
            val loads = e.loaded.size
            c.retry()
            c.nowPlaying.await { it?.loading == false && it.error == null && e.loaded.size > loads }
        }
        c.onState(EngineState(loaded = true, subtitleTracks = tracks))
        assertEquals("2", e.state.value.selectedSubtitle)
    }

    @Test fun aNewItemStartsAFreshSession() = runTest {
        var now = 1_000_000L
        val l = testGraph(clock = { now })
        val e = FakeEngine()
        val realScope = CoroutineScope(threads.dispatcher + Job())
        val c = PlayerController(l, e, realScope)
        try {
            l.install("seg.ext", SEG_BUNDLE, setOf(Capability.DETAIL, Capability.STREAMS, Capability.SEGMENTS), listOf("seg.ext"))
            val playing = EngineState(loaded = true, started = true, playing = true, positionMillis = 12_000, durationMillis = 60_000)
            threads.run { c.play(PlayItem("seg.ext", "v1", ContentType.VIDEO, "t", "https://e/v1")) }
            c.nowPlaying.await { it!!.segments.isNotEmpty() }
            for (i in 0..12) {
                c.onState(playing)
                now += 1_000
            }
            assertEquals(1, e.seeks.size)
            threads.run { c.play(PlayItem("seg.ext", "v2", ContentType.VIDEO, "t", "https://e/v2")) }
            c.nowPlaying.await { it!!.segments.isNotEmpty() }
            assertEquals(listOf("v1"), l.db.watchSessions().list().map { it.itemId })
            for (i in 0..12) {
                c.onState(playing)
                now += 1_000
            }
            assertEquals(2, e.seeks.size)
            threads.run { c.close() }
            assertEquals(listOf("v1", "v2"), l.db.watchSessions().list().map { it.itemId }.sorted())
        } finally {
            realScope.cancel()
        }
    }

    @Test fun commentChaptersReplaceTheItemsOwnUntilTheItemChanges() = runTest {
        val (_, _, c) = setup()
        c.play(rss("a"))
        assertEquals(emptyList(), c.nowPlaying.value!!.chapters)
        c.useCommentChapters("c1", "@alice", listOf(Chapter("Two", 60.0), Chapter("One", 0.0)))
        val np = c.nowPlaying.value!!
        assertEquals(listOf("One", "Two"), np.chapters.map { it.title })
        assertEquals("@alice", np.commentChapters?.author)
        c.clearCommentChapters()
        assertEquals(emptyList(), c.nowPlaying.value!!.chapters)
        c.useCommentChapters("c1", "@alice", listOf(Chapter("One", 0.0)))
        c.play(rss("b"))
        assertNull(c.nowPlaying.value!!.commentChapters)
        assertEquals(emptyList(), c.nowPlaying.value!!.chapters)
    }

    @Test fun closeEndsTheSession() = runTest {
        val (l, e, c) = setup()
        c.play(rss("a"))
        c.close()
        c.onState(EngineState(loaded = true, started = true, playing = true, positionMillis = 9_000, durationMillis = 60_000))
        c.onState(EngineState(loaded = true, started = true, playing = false, positionMillis = 9_000, durationMillis = 60_000))
        assertEquals(0, l.row("a")?.positionMillis)
    }

    @Test fun captionLanguageCarriesToNextItem() = runTest {
        val (l, e, c) = setup()
        val tracks = listOf(Track("1", "English", "en"), Track("2", "Deutsch", "de-DE"))
        c.play(rss("a"))
        e.state.value = EngineState(loaded = true, subtitleTracks = tracks)
        c.selectSubtitle("2")
        l.db.settings().observe(SUBTITLES_SETTING).await { it == "de-DE" }
        c.play(rss("b"))
        c.onState(EngineState(loaded = true, subtitleTracks = tracks))
        assertEquals("2", e.state.value.selectedSubtitle)
        c.toggleSubtitles()
        assertNull(e.state.value.selectedSubtitle)
    }

    @Test fun subtitlesFollowTheLanguagesReadAsTheyChange() = runTest {
        val (l, e, c) = setup()
        l.prefs.set(KeptLanguagesPref, "pt,de")
        c.play(rss("a"))
        e.state.value = EngineState(loaded = true, subtitleTracks = listOf(Track("1", null, "en"), Track("2", null, "de-DE"), Track("3", null, "pt-BR")))
        c.controls.await { it?.subtitles?.map { t -> t.id } == listOf("3", "2", "1") }
        l.prefs.set(KeptLanguagesPref, "de")
        c.controls.await { it?.subtitles?.map { t -> t.id } == listOf("2", "1", "3") }
    }

    private suspend fun TestGraph.insertDownload(file: Path, sub: Path) = db.downloads().upsert(
        DownloadEntry(
            source = "ext.none", itemId = "v1", type = ContentType.VIDEO, title = "T", url = "https://e/v1", kind = DownloadKind.MANUAL,
            status = DownloadStatus.DONE, path = file.toString(),
            detailJson = encodeDetail(Detail(Item("v1", ContentType.VIDEO, "D", "https://e/v1"), description = "desc", chapters = listOf(Chapter("Ch", 0.0)))),
            subtitlesJson = encodeSubtitles(listOf(Subtitle(sub.toString(), "en"))), createdAtMillis = 1,
        ),
    )

    private val localItem = PlayItem("ext.none", "v1", ContentType.VIDEO, "T", "https://e/v1")

    @Test fun playsLocalFileWithoutExtension() = runTest {
        val (l, e, c) = setup()
        val dir = tempDirectory()
        val file = (dir / "v.mp4").also { it.writeText("x") }
        val sub = (dir / "v.en.vtt").also { it.writeText("x") }
        l.insertDownload(file, sub)
        threads.run { c.play(localItem) }
        assertEquals(file.toString(), e.loaded.last().url)
        assertEquals(StreamKind.PROGRESSIVE, e.loaded.last().kind)
        assertEquals(sub.toString(), e.loaded.last().subtitles.single().url)
        val np = c.nowPlaying.value!!
        assertEquals(true, np.offline)
        assertNull(np.error)
        assertEquals("desc", np.detail?.description)
        assertEquals(1, np.detail?.chapters?.size)
    }

    @Test fun missingFileFallsBackToStreams() = runTest {
        val (l, _, c) = setup()
        val dir = tempDirectory()
        l.insertDownload(dir / "v.mp4", dir / "v.en.vtt")
        threads.run { c.play(localItem) }
        assertTrue(c.nowPlaying.value!!.error!!.contains("extension not installed: ext.none"))
        assertEquals(false, c.nowPlaying.value!!.offline)
    }

    @Test fun extensionItemSegments() = runTest {
        // Real-time scope: fetchSegments' 10s timeout must not run on the test scheduler's virtual time.
        val l = testGraph()
        val e = FakeEngine()
        val realScope = CoroutineScope(threads.dispatcher + Job())
        val c = PlayerController(l, e, realScope)
        try {
            extensionItemSegmentsBody(l, e, c)
        } finally {
            realScope.cancel()
        }
    }

    private suspend fun TestScope.extensionItemSegmentsBody(l: TestGraph, e: FakeEngine, c: PlayerController) {
        val keys = Keys()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(
            manifest().copy(id = "seg.ext", capabilities = setOf(Capability.DETAIL, Capability.STREAMS, Capability.SEGMENTS), segmentSources = listOf("seg.ext")),
        )
        l.db.extensions().upsertInstalled(
            InstalledExtension("seg.ext", "https://repo.test/index.json", "S", "1.0.0", mb, SEG_BUNDLE, keys.sign(mb.encodeToByteArray(), SEG_BUNDLE.encodeToByteArray())),
        )
        val item = PlayItem("seg.ext", "v1", ContentType.VIDEO, "t", "https://e/v1")
        threads.run { c.play(item) }
        c.nowPlaying.await { it!!.segments.isNotEmpty() }
        val np = c.nowPlaying.value!!
        assertEquals("desc", np.detail?.description)
        assertEquals(1, np.detail?.chapters?.size)
        assertEquals(1, np.segments.size)
        val seg = np.segments.single()
        val notices = mutableListOf<PlayerNotice>()
        backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) { c.notices.collect { notices += it } }
        advanceUntilIdle()

        // not started yet, or still seeking: the position is not the video's, so nothing is skipped
        val before = e.seeks.size
        c.onState(EngineState(loaded = true, playing = true, positionMillis = 12_000, durationMillis = 60_000))
        c.onState(EngineState(loaded = true, started = true, playing = true, buffering = true, positionMillis = 12_000, durationMillis = 60_000))
        assertEquals(before, e.seeks.size)
        c.onState(EngineState(loaded = true, started = true, playing = true, positionMillis = 12_000, durationMillis = 60_000))
        assertEquals(20_000, e.seeks.last())
        advanceUntilIdle()
        assertEquals(PlayerNotice.Skipped(seg), notices.single())
        c.undoSkip(seg)
        assertEquals(10_000, e.seeks.last())
        c.onState(EngineState(loaded = true, started = true, playing = true, positionMillis = 12_000, durationMillis = 60_000))
        assertEquals(2, e.seeks.size) // handled: does not fire again

        l.prefs.set(segmentActionPref(sponsor), SegmentAction.ASK)
        l.streams.segmentActions().await { it[sponsor] == SegmentAction.ASK }
        threads.run { c.play(item) }
        c.nowPlaying.await { it!!.segments.isNotEmpty() }
        advanceUntilIdle()
        val seeks = e.seeks.size
        c.onState(EngineState(loaded = true, started = true, playing = true, positionMillis = 12_000, durationMillis = 60_000))
        advanceUntilIdle()
        assertIs<PlayerNotice.AskSkip>(notices.last())
        assertEquals(2, notices.size)
        assertEquals(seeks, e.seeks.size)
    }

    @Test fun audioAndTranslatedCaptions() = runTest {
        val l = testGraph()
        val e = FakeEngine()
        val realScope = CoroutineScope(threads.dispatcher + Job())
        val c = PlayerController(l, e, realScope, systemLanguage = { "pt" })
        c.translatedLabel = { "$it (auto)" }
        try {
            val keys = Keys()
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            val mb = lenientJson.encodeToString(manifest().copy(id = "lang.ext", capabilities = setOf(Capability.STREAMS)))
            l.db.extensions().upsertInstalled(
                InstalledExtension("lang.ext", "https://repo.test/index.json", "L", "1.0.0", mb, LANG_BUNDLE, keys.sign(mb.encodeToByteArray(), LANG_BUNDLE.encodeToByteArray())),
            )
            val item = PlayItem("lang.ext", "v1", ContentType.VIDEO, "t", "https://e/v1")
            threads.run { c.play(item) }
            assertEquals("https://e/pt.m4a", e.loaded.last().audioUrl)
            assertEquals(1, e.loaded.last().subtitles.size)

            threads.run {
                c.setAudioLanguage("en")
                c.translateSubtitles("ja")
            }
            e.loadCount.await { it == 3 }
            assertEquals("https://e/en.m4a", e.loaded.last().audioUrl)
            assertEquals(Subtitle("https://e/en.vtt?tlang=ja", "ja", "ja (auto)", auto = true, format = "vtt"), e.loaded.last().subtitles.last())
            l.db.settings().observe(SUBTITLES_SETTING).await { it == "ja" }
            l.db.settings().observe(AUDIO_SETTING).await { it == ORIGINAL_AUDIO }

            threads.run { c.play(item) }
            assertEquals("https://e/en.m4a", e.loaded.last().audioUrl)
            assertEquals("ja", c.nowPlaying.value?.subtitleTranslation)
            val tracks = listOf(Track("1", "English", "en"), Track("2", "ja (auto)", "ja"))
            c.onState(EngineState(loaded = true, subtitleTracks = tracks))
            assertEquals("2", e.state.value.selectedSubtitle)
        } finally {
            realScope.cancel()
        }
    }

    @Test fun subtitlesAreMadeReadable() = runTest {
        val body = """{"body":[{"from":1,"to":2,"content":"Hi"}]}"""
        val l = testGraph(http = io.ktor.client.HttpClient(io.ktor.client.engine.mock.MockEngine { respond(body) }))
        val e = FakeEngine()
        val dir = tempFile("subs", "", exists = false)
        val realScope = CoroutineScope(threads.dispatcher + Job())
        val c = PlayerController(l, e, realScope, subtitleDir = dir)
        try {
            val keys = Keys()
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            val mb = lenientJson.encodeToString(manifest().copy(id = "bcc.ext", capabilities = setOf(Capability.STREAMS)))
            l.db.extensions().upsertInstalled(
                InstalledExtension("bcc.ext", "https://repo.test/index.json", "B", "1.0.0", mb, BCC_BUNDLE, keys.sign(mb.encodeToByteArray(), BCC_BUNDLE.encodeToByteArray())),
            )
            threads.run { c.play(PlayItem("bcc.ext", "v1", ContentType.VIDEO, "t", "https://e/v1")) }
            val subs = e.loaded.last().subtitles
            assertTrue(subs[0].url.startsWith(dir.toString()) && subs[0].url.endsWith(".vtt"))
            assertEquals("vtt", subs[0].format)
            assertEquals("https://e/en.vtt", subs[1].url)
        } finally {
            realScope.cancel()
        }
    }

    @Test fun preferredCaptionsOnlyForOtherLanguages() = runTest {
        val l = testGraph()
        val e = FakeEngine()
        val realScope = CoroutineScope(threads.dispatcher + Job())
        val c = PlayerController(l, e, realScope, systemLanguage = { "pt" })
        try {
            val keys = Keys()
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            val mb = lenientJson.encodeToString(manifest().copy(id = "lang.ext", capabilities = setOf(Capability.STREAMS)))
            l.db.extensions().upsertInstalled(
                InstalledExtension("lang.ext", "https://repo.test/index.json", "L", "1.0.0", mb, LANG_BUNDLE, keys.sign(mb.encodeToByteArray(), LANG_BUNDLE.encodeToByteArray())),
            )
            val item = PlayItem("lang.ext", "v1", ContentType.VIDEO, "t", "https://e/v1")
            l.db.settings().put(Setting(SUBTITLES_SETTING, "ja"))
            l.db.settings().put(Setting(CAPTIONS_SETTING, APP_LANGUAGE))
            // the Portuguese dub plays: no captions, and the remembered "ja" is ignored
            threads.run { c.play(item) }
            assertEquals("https://e/pt.m4a", e.loaded.last().audioUrl)
            assertNull(c.nowPlaying.value?.subtitleTranslation)
            c.onState(EngineState(loaded = true, subtitleTracks = listOf(Track("1", "English", "en"))))
            assertNull(e.state.value.selectedSubtitle)
            // the English original plays: Portuguese captions, machine-translated
            l.db.settings().put(Setting(AUDIO_SETTING, ORIGINAL_AUDIO))
            threads.run { c.play(item) }
            assertEquals("pt", c.nowPlaying.value?.subtitleTranslation)
            assertEquals("https://e/en.vtt?tlang=pt", e.loaded.last().subtitles.last().url)
            c.onState(EngineState(loaded = true, subtitleTracks = listOf(Track("1", "English", "en"), Track("2", "pt", "pt"))))
            assertEquals("2", e.state.value.selectedSubtitle)
        } finally {
            realScope.cancel()
        }
    }

    @Test fun liveAndSpeed() = runTest {
        val (l, e, c) = setup()
        c.play(rss("live", ContentType.LIVE))
        assertEquals(0, e.loaded.last().startMillis)
        c.setSpeed(2f)
        advanceUntilIdle()
        assertEquals(1f, e.state.value.speed)
        c.play(rss("a"))
        c.setSpeed(2f)
        advanceUntilIdle()
        c.play(rss("b"))
        assertEquals(2f, e.state.value.speed)
        assertNotNull(l.db.settings().get(SPEED_SETTING))
        repeat(20) { c.stepSpeed(false) }
        assertEquals(0.25f, e.state.value.speed)
        repeat(20) { c.stepSpeed(true) }
        assertEquals(3f, e.state.value.speed)
    }

    @Test fun laterOpenWinsOverSlowNext() = runTest {
        val gate = CompletableDeferred<Unit>()
        val fetched = CompletableDeferred<Unit>()
        val l = testGraph(
            extensionHttp = HttpFetcher { req ->
                if (req.url.endsWith("/b")) {
                    fetched.complete(Unit)
                    gate.await()
                }
                HttpResponse(req.url, 200, emptyMap(), "")
            },
        )
        val e = FakeEngine()
        val c = PlayerController(l, e, backgroundScope)
        val keys = Keys()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        val bundle = """globalThis.extension = { async streams(id) { await http.get("https://example.org/" + id); return { streams: [{ url: "https://e/" + id + ".mp4", kind: "progressive" }] }; } };"""
        val mb = lenientJson.encodeToString(manifest().copy(id = "slow.ext", capabilities = setOf(Capability.STREAMS)))
        l.db.extensions().upsertInstalled(
            InstalledExtension("slow.ext", "https://repo.test/index.json", "S", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
        )
        l.queueRepository.enqueue(PlayItem("slow.ext", "b", ContentType.VIDEO, "Tb", "https://e/b"))
        val next = backgroundScope.launch { c.next() }
        threads.run { withTimeout(10_000) { fetched.await() } }
        c.open(rss("c"))
        c.nowPlaying.await { it?.let { it.item.itemId == "c" && !it.loading } == true }
        gate.complete(Unit)
        threads.run { withTimeout(10_000) { next.join() } }
        assertEquals("c", c.nowPlaying.value!!.item.itemId)
        assertTrue(e.loaded.none { it.url == "https://e/b.mp4" })
        assertEquals("https://x/c.mp3", e.loaded.last().url)
    }

    @Test fun partsPlayInOrder() = runTest {
        val l = testGraph()
        val e = FakeEngine()
        val realScope = CoroutineScope(threads.dispatcher + Job())
        val c = PlayerController(l, e, realScope)
        try {
            val keys = Keys()
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            val mb = lenientJson.encodeToString(
                manifest().copy(id = "pt.ext", capabilities = setOf(Capability.DETAIL, Capability.STREAMS), sources = listOf(SourceSpec("vid", "Videos"))),
            )
            l.db.extensions().upsertInstalled(
                InstalledExtension("pt.ext", "https://repo.test/index.json", "P", "1.0.0", mb, PARTS_BUNDLE, keys.sign(mb.encodeToByteArray(), PARTS_BUNDLE.encodeToByteArray())),
            )
            val item = PlayItem("pt.ext", "v1", ContentType.VIDEO, "t", "https://e/v1", sourceId = "vid")
            fun end() = e.state.update { it.copy(loaded = true, positionMillis = 100_000, durationMillis = 100_000) }
            threads.run { c.play(item) }
            assertEquals("https://e/p1@vid", e.loaded.last().url) // part id, and the source id reached the runtime
            assertEquals("t \u00b7 A", e.loaded.last().title)
            assertEquals(0, c.nowPlaying.value!!.partIndex)

            end()
            threads.run {
                c.onEvent(EngineEvent.Ended)
                e.loadCount.await { it == 2 }
            }
            assertEquals("https://e/p2@vid", e.loaded.last().url)
            assertEquals(true, l.history.partProgress("pt.ext", "v1")["p1"]?.finished)
            assertEquals(false, l.db.history().get("pt.ext", "v1")!!.finished)

            e.state.update { it.copy(positionMillis = 1_000) }
            threads.run { c.previous() }
            assertEquals("https://e/p1@vid", e.loaded.last().url)
            threads.run {
                c.next()
                c.next()
            }
            assertEquals("https://e/p3@vid", e.loaded.last().url)

            // reopening resumes the last part at its position
            e.state.update { it.copy(positionMillis = 40_000, durationMillis = 600_000) }
            threads.run {
                c.close()
                c.play(item)
            }
            assertEquals("https://e/p3@vid", e.loaded.last().url)
            assertEquals(40_000, e.loaded.last().startMillis)

            // the last part ends: the queue takes over, and the item counts as finished
            l.queueRepository.enqueue(rss("q"))
            end()
            threads.run { c.onEvent(EngineEvent.Ended) }
            assertEquals("https://x/q.mp3", e.loaded.last().url)
            assertEquals(true, l.db.history().get("pt.ext", "v1")!!.finished)

            // a plain item still asks for streams(itemId)
            threads.run { c.play(PlayItem("pt.ext", "plain", ContentType.VIDEO, "t", "u", sourceId = "vid")) }
            assertEquals("https://e/plain@vid", e.loaded.last().url)
            assertNull(c.nowPlaying.value!!.partIndex)
        } finally {
            realScope.cancel()
        }
    }

    private fun entry(id: String, section: Int) = PlayItem("se.ext", id, ContentType.VIDEO, id, "https://e/$id", entry = EntryRef("sr", "Show", "s$section", section, id.last().digitToInt().toDouble()))

    private suspend fun withSeries(bundle: String = SERIES_BUNDLE, http: HttpFetcher = HttpFetcher { HttpResponse(it.url, 404, emptyMap(), "") }, block: suspend (TestGraph, FakeEngine, PlayerController) -> Unit) {
        val l = testGraph(extensionHttp = http)
        val e = FakeEngine()
        val realScope = CoroutineScope(main.dispatcher + Job())
        val c = PlayerController(l, e, realScope)
        try {
            val keys = Keys()
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            val mb = lenientJson.encodeToString(
                manifest().copy(id = "se.ext", capabilities = setOf(Capability.STREAMS), sources = listOf(SourceSpec("vid", "Videos"))),
            )
            l.db.extensions().upsertInstalled(
                InstalledExtension("se.ext", "https://repo.test/index.json", "S", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
            )
            main.run { block(l, e, c) }
        } finally {
            realScope.cancel()
        }
    }

    private val captions = listOf(Track("1", "English", "en"), Track("2", "Deutsch", "de"))

    /** Plays [item] and gives the engine its captions, as a loaded one reports them. */
    private suspend fun FakeEngine.opened(c: PlayerController, item: PlayItem) {
        c.play(item)
        state.update { it.copy(loaded = true, subtitleTracks = captions, selectedSubtitle = null) }
        c.onState(state.value)
    }

    private suspend fun TestGraph.stored(suffix: String, value: String) = db.settings().observe("player.series.se.ext.sr.$suffix").await { it == value }

    private val otherSeries = entry("e11", 1).copy(entry = EntryRef("other", "Other", "s1", 1, 1.0))

    @Test fun aSeriesKeepsTheQualityAndCaptionsPickedInOneOfItsEpisodes() = runTest {
        withSeries { l, e, c ->
            e.opened(c, entry("e11", 1))
            c.selectSubtitle("2")
            l.stored("subtitles", "de")
            c.setQuality(Quality.Max(480))
            l.stored("quality", "480")
            e.opened(c, entry("e12", 1))
            assertEquals(Quality.Max(480), c.nowPlaying.value!!.quality)
            assertEquals("2", e.state.value.selectedSubtitle)
            e.opened(c, otherSeries)
            assertEquals(DEFAULT_QUALITY, c.nowPlaying.value!!.quality)
        }
    }

    private suspend fun FakeEngine.opened(c: PlayerController, item: PlayItem, tracks: List<Track>) {
        c.play(item)
        state.update { it.copy(loaded = true, subtitleTracks = tracks, selectedSubtitle = null) }
        c.onState(state.value)
    }

    @Test fun aSeriesKeepsWhichOfALanguagesCaptionsWasPicked() = runTest {
        withSeries { l, e, c ->
            fun german(vararg labels: String?) = labels.mapIndexed { i, label -> Track("$i", label, "de") }
            e.opened(c, entry("e11", 1), german(null, null, null))
            c.selectSubtitle("1")
            l.stored("subtitles", "de")
            l.db.settings().observe("player.series.se.ext.sr.subtitleTrack").await { it != null }
            e.opened(c, entry("e12", 1), german(null, null, null))
            assertEquals("1", e.state.value.selectedSubtitle)
            e.opened(c, entry("e11", 1), german("Full", "Signs"))
            c.selectSubtitle("1")
            l.db.settings().observe("player.series.se.ext.sr.subtitleTrack").await { it?.endsWith("Signs") == true }
            // by its label, wherever the next episode lists it
            e.opened(c, entry("e12", 1), german("Signs", "Full"))
            assertEquals("0", e.state.value.selectedSubtitle)
            // and the first of the language when the episode has no such one
            e.opened(c, entry("e11", 1), german("Other"))
            assertEquals("0", e.state.value.selectedSubtitle)
        }
    }

    @Test fun aSeriesKeepsItsCaptionsSpeedAndAudioWhateverIsPickedElsewhere() = runTest {
        withSeries { l, e, c ->
            e.opened(c, entry("e11", 1))
            c.selectSubtitle("2")
            c.setSpeed(1.5f)
            c.setAudioLanguage("ja")
            l.stored("subtitles", "de")
            l.stored("speed", "1.5")
            l.stored("audio", "ja")
            e.opened(c, otherSeries)
            c.selectSubtitle(null)
            c.setSpeed(1f)
            l.db.settings().observe(SPEED_SETTING).await { it == null }
            l.db.settings().observe(SUBTITLES_SETTING).await { it == null }
            e.opened(c, entry("e12", 1))
            assertEquals("2", e.state.value.selectedSubtitle)
            assertEquals(1.5f, e.state.value.speed)
        }
    }

    @Test fun captionsTurnedOffInASeriesStayOffInItWhateverTheSettingSays() = runTest {
        withSeries { l, e, c ->
            l.db.settings().put(Setting(SUBTITLES_SETTING, "de"))
            e.opened(c, entry("e11", 1))
            assertEquals("2", e.state.value.selectedSubtitle)
            c.selectSubtitle(null)
            l.stored("subtitles", "off")
            // why: the device's own write is apart from the series', and one still on its way would undo the next line
            l.db.settings().observe(SUBTITLES_SETTING).await { it == null }
            l.db.settings().put(Setting(SUBTITLES_SETTING, "de"))
            e.opened(c, entry("e12", 1))
            assertNull(e.state.value.selectedSubtitle)
            e.opened(c, otherSeries)
            assertEquals("2", e.state.value.selectedSubtitle)
        }
    }

    @Test fun captionsNobodyTurnedOffAreNotKeptOffForTheSeries() = runTest {
        withSeries { l, e, c ->
            e.opened(c, entry("e11", 1))
            c.selectSubtitle("2")
            l.stored("subtitles", "de")
            // the key pressed in an episode without captions says nothing about the others
            e.state.update { it.copy(subtitleTracks = emptyList(), selectedSubtitle = null) }
            c.toggleSubtitles()
            // why: the store is written in order, so once the speed is there the picks before it would be too
            c.setSpeed(1.5f)
            l.stored("speed", "1.5")
            assertEquals("de", l.db.settings().get("player.series.se.ext.sr.subtitles"))
            // a track that names no language cannot be asked of the others, but it ends an off
            e.state.update { it.copy(subtitleTracks = listOf(Track("9", "Signs", null))) }
            c.selectSubtitle(null)
            l.stored("subtitles", "off")
            c.selectSubtitle("9")
            l.db.settings().observe("player.series.se.ext.sr.subtitles").await { it == null }
        }
    }

    @Test fun aSeriesKeepsTheAudioPickedInOneOfItsEpisodes() = runTest {
        withSeries(LANG_BUNDLE) { l, e, c ->
            e.opened(c, entry("e11", 1))
            c.setAudioLanguage("pt")
            l.stored("audio", "pt")
            // why: a pick is written for the series and for the device apart, and a device write still on its way would undo the next line
            l.prefs.pref(AudioLanguagePref).await { it == "pt" }
            l.prefs.set(AudioLanguagePref, "en")
            e.opened(c, entry("e12", 1))
            assertEquals("https://e/pt.m4a", e.loaded.last().audioUrl)
            e.opened(c, otherSeries)
            assertEquals("https://e/en.m4a", e.loaded.last().audioUrl)
        }
    }

    @Test fun anAudioWithoutALanguageDropsTheOneKeptForTheSeries() = runTest {
        withSeries(LANG_BUNDLE) { l, e, c ->
            e.opened(c, entry("e11", 1))
            c.setAudioLanguage("pt")
            l.stored("audio", "pt")
            c.setAudioLanguage(null)
            l.db.settings().observe("player.series.se.ext.sr.audio").await { it == null }
        }
    }

    @Test fun onAMeteredNetworkTheDataSaverQualityWinsOverTheSeries() = runTest {
        val l = testGraph()
        l.prefs.set(QualityPref, Quality.Max(720))
        l.db.settings().put(Setting("player.series.se.ext.sr.quality", "2160"))
        assertEquals(Quality.Max(2160), l.prefs.playbackPrefs(false, SeriesKey("se.ext", "sr")).quality)
        assertEquals(Quality.Max(2160), l.prefs.playbackPrefs(true, SeriesKey("se.ext", "sr")).quality)
        l.prefs.set(MeteredQualityPref, Quality.Max(360))
        assertEquals(Quality.Max(360), l.prefs.playbackPrefs(true, SeriesKey("se.ext", "sr")).quality)
        assertEquals(Quality.Max(720), l.prefs.playbackPrefs(false, null).quality)
    }

    private fun FakeEngine.end() = state.update { it.copy(loaded = true, positionMillis = 100_000, durationMillis = 100_000) }

    @Test fun anEntryLoadsItsSectionsEntries() = runTest {
        withSeries { _, e, c ->
            c.play(entry("e12", 1))
            c.nowPlaying.await { it?.entries?.size == 2 }
            val np = c.nowPlaying.value!!
            assertEquals(listOf("e11", "e12"), np.entries.map { it.id })
            assertEquals(1, np.entryIndex)
            assertEquals("s1", np.entryRef?.sectionId)
            assertTrue(np.entries.all { it.entry?.seriesId == "sr" })
            assertEquals("https://e/e12", e.loaded.last().url)
            assertFalse(np.lastEntry) // section 2 follows
            c.play(entry("e21", 2))
            c.nowPlaying.await { it?.let { it.item.itemId == "e21" && it.entries.isNotEmpty() } == true }
            assertTrue(c.nowPlaying.value!!.lastEntry)
        }
    }

    @Test fun theEntriesTabLoadsTheRestOfTheSectionPageByPage() = runTest {
        withSeries(PAGED_SERIES_BUNDLE) { _, _, c ->
            c.play(entry("e11", 1))
            c.nowPlaying.await { it?.entries?.size == 2 }
            assertEquals("p2", c.nowPlaying.value!!.entriesCursor)
            c.loadMoreEntries()
            c.nowPlaying.await { it?.entries?.size == 3 }
            val np = c.nowPlaying.value!!
            assertEquals(listOf("e11", "e12", "e13"), np.entries.map { it.id })
            assertNull(np.entriesCursor)
            assertFalse(np.lastEntry)
            c.loadMoreEntries()
            assertEquals(3, c.nowPlaying.value!!.entries.size, "nothing more to load")
        }
    }

    @Test fun anEntryOnALaterPageIsTheLastOnceThatPageEndsTheSeries() = runTest {
        withSeries(PAGED_SERIES_BUNDLE) { _, _, c ->
            c.play(entry("e11", 1))
            c.nowPlaying.await { it?.entries?.size == 2 }
            c.play(entry("e13", 1))
            c.nowPlaying.await { it?.let { it.item.itemId == "e13" && it.entries.size == 3 } == true }
            assertTrue(c.nowPlaying.value!!.lastEntry)
        }
    }

    @Test fun anEntryFarIntoALongSectionHasItsNeighboursAndPlaysOn() = runTest {
        withSeries(LONG_SERIES_BUNDLE) { _, e, c ->
            c.play(entry("e18", 1))
            c.nowPlaying.await { it?.entries?.size == 8 }
            assertEquals(7, c.nowPlaying.value!!.entryIndex)
            assertEquals(true to true, e.navigation)
            e.end()
            c.onEvent(EngineEvent.Ended)
            assertEquals("https://e/e19", e.loaded.last().url)
            c.nowPlaying.await { it?.entries?.size == 9 }
            c.previous()
            assertEquals("https://e/e18", e.loaded.last().url)
        }
    }

    @Test fun previousGoesToTheLastEntryOfALongSection() = runTest {
        withSeries(LONG_SERIES_BUNDLE) { _, e, c ->
            c.play(entry("e21", 2))
            c.nowPlaying.await { it?.entries?.isNotEmpty() == true }
            c.previous()
            assertEquals("https://e/e19", e.loaded.last().url)
        }
    }

    @Test fun theEntriesBeforeAPageThatFailsAreListed() = runTest {
        withSeries(LONG_SERIES_BUNDLE) { _, _, c ->
            c.play(entry("e19", 1).let { it.copy(entry = it.entry!!.copy(seriesId = "down")) })
            c.nowPlaying.await { it?.entries?.size == 7 }
            assertEquals("8", c.nowPlaying.value!!.entriesCursor)
            assertNull(c.nowPlaying.value!!.error)
        }
    }

    @Test fun anotherItemIsNotHeldUpByTheWalkToTheEntryBefore() = runTest {
        val looking = CompletableDeferred<Unit>()
        val ref = EntryRef("sr", "Show", "s2", 2, 1.0)
        val source = object : NavigationSource by GatedSource(emptyList(), pointer = -1) {
            override suspend fun entries(item: PlayItem, ref: EntryRef) = EntriesPage(listOf(Item("a", ContentType.PODCAST, "A", "u")), null, last = true)

            override suspend fun previousEntry(np: NowPlaying): PlayItem? {
                looking.complete(Unit)
                awaitCancellation()
            }
        }
        val c = PlayerController(playerParts(testGraph()), FakeEngine(), backgroundScope, { "en" }, tempDirectory(), source)
        c.play(rss("a").copy(entry = ref))
        val back = backgroundScope.launch { c.previous() }
        looking.await()
        c.play(rss("b"))
        back.join()
        assertEquals("b", c.nowPlaying.value!!.item.itemId)
    }

    @Test fun aPlainItemHasNoEntries() = runTest {
        withSeries { _, _, c ->
            c.play(PlayItem("se.ext", "plain", ContentType.VIDEO, "t", "u"))
            assertNull(c.nowPlaying.value!!.entryRef)
            assertTrue(c.nowPlaying.value!!.entries.isEmpty())
        }
    }

    @Test fun theNextEntryPlaysWithinASectionAndAcrossSections() = runTest {
        withSeries { l, e, c ->
            c.play(entry("e11", 1))
            c.nowPlaying.await { it?.entries?.size == 2 }
            e.end()
            c.onEvent(EngineEvent.Ended)
            assertEquals("https://e/e12", e.loaded.last().url)
            assertEquals(true, l.db.history().get("se.ext", "e11")!!.finished)
            c.nowPlaying.await { it?.entries?.size == 2 }
            e.end()
            c.onEvent(EngineEvent.Ended)
            assertEquals("https://e/e21", e.loaded.last().url)
            assertEquals("s2", c.nowPlaying.value!!.entryRef?.sectionId)
        }
    }

    @Test fun theQueueWinsOverTheNextEntry() = runTest {
        withSeries { l, e, c ->
            c.play(entry("e11", 1))
            l.queueRepository.enqueue(rss("q"))
            e.end()
            c.onEvent(EngineEvent.Ended)
            assertEquals("https://x/q.mp3", e.loaded.last().url)
        }
    }

    @Test fun nothingPlaysAfterTheLastEntry() = runTest {
        withSeries { _, e, c ->
            c.play(entry("e21", 2))
            c.nowPlaying.await { it?.entries?.isNotEmpty() == true }
            val before = e.loaded.size
            e.end()
            c.onEvent(EngineEvent.Ended)
            assertEquals(before, e.loaded.size)
            assertEquals("e21", c.nowPlaying.value!!.item.itemId)
            assertNull(c.nowPlaying.value!!.error)
        }
    }

    @Test fun previousGoesToTheEarlierEntry() = runTest {
        withSeries { _, e, c ->
            c.play(entry("e12", 1))
            c.nowPlaying.await { it?.entries?.size == 2 }
            e.state.update { it.copy(positionMillis = 1_000) }
            c.previous()
            assertEquals("https://e/e11", e.loaded.last().url)
        }
    }

    @Test fun previousOnTheFirstEntryOfASectionGoesToTheLastOfTheSectionBefore() = runTest {
        withSeries { _, e, c ->
            c.play(entry("e21", 2))
            c.nowPlaying.await { it?.entries?.isNotEmpty() == true }
            c.previous()
            assertEquals("https://e/e12", e.loaded.last().url)
        }
    }

    @Test fun aFailingSourceDoesNotBreakPrevious() = runTest {
        withSeries(FAILING_SERIES_BUNDLE) { _, e, c ->
            c.play(entry("e21", 2))
            c.nowPlaying.await { it?.entries?.isNotEmpty() == true }
            val before = e.loaded.size
            c.previous()
            assertEquals(before, e.loaded.size)
            assertEquals("e21", c.nowPlaying.value!!.item.itemId)
        }
    }

    @Test fun aPreviousThatFailedDoesNotStartTheItemOver() = runTest {
        withSeries(LONG_SERIES_BUNDLE) { _, e, c ->
            coroutineScope {
                val notice = async(start = CoroutineStart.UNDISPATCHED) { c.notices.first() }
                c.play(entry("e21", 2).let { it.copy(entry = it.entry?.copy(seriesId = "down")) })
                e.state.update { it.copy(positionMillis = 3_000) }
                c.previous()
                assertEquals(PlayerNotice.EntryFailed(forward = false), notice.await())
            }
            assertEquals("e21" to emptyList<Long>(), c.nowPlaying.value!!.item.itemId to e.seeks)
        }
    }

    /** The loads of the streams of [HELD_SERIES_BUNDLE]: the first one of [id] waits for [gate]. */
    private class HeldStreams(val id: String) {
        val gate = CompletableDeferred<Unit>()
        val asked = CompletableDeferred<Unit>()
        val http = HttpFetcher { request ->
            if (request.url.endsWith("/$id") && asked.complete(Unit)) gate.await()
            HttpResponse(request.url, 200, emptyMap(), "")
        }
    }

    /** Plays with [start] until an item loads that [held] holds, then does [press], then lets both end. */
    private suspend fun pressed(held: HeldStreams, start: suspend (TestGraph, FakeEngine, PlayerController) -> Unit, press: suspend (PlayerController) -> Unit, check: (FakeEngine, PlayerController) -> Unit) = withSeries(HELD_SERIES_BUNDLE, held.http) { l, e, c ->
        coroutineScope {
            launch { start(l, e, c) }
            held.asked.await()
            assertEquals(true, c.nowPlaying.value!!.loading)
            launch(start = CoroutineStart.UNDISPATCHED) { press(c) }
            held.gate.complete(Unit)
        }
        assertEquals(false to null, c.nowPlaying.value!!.let { it.loading to it.error })
        check(e, c)
    }

    @Test fun twoQuickPressesOfNextGoTwoEntriesOn() = runTest {
        val start: suspend (TestGraph, FakeEngine, PlayerController) -> Unit = { _, _, c ->
            c.play(entry("e11", 1))
            c.next()
        }
        pressed(HeldStreams("e12"), start, { it.next() }) { e, c ->
            assertEquals("e13" to "https://e/e13", c.nowPlaying.value!!.item.itemId to e.loaded.last().url)
        }
    }

    @Test fun twoQuickPressesOfPreviousGoTwoEntriesBack() = runTest {
        val start: suspend (TestGraph, FakeEngine, PlayerController) -> Unit = { _, _, c ->
            c.play(entry("e14", 1))
            c.previous()
        }
        pressed(HeldStreams("e13"), start, { it.previous() }) { e, c ->
            assertEquals("e12" to "https://e/e12", c.nowPlaying.value!!.item.itemId to e.loaded.last().url)
        }
    }

    @Test fun previousWhileTheNextEntryLoadsGoesBackToTheOneThatPlayed() = runTest {
        val start: suspend (TestGraph, FakeEngine, PlayerController) -> Unit = { _, e, c ->
            c.play(entry("e12", 1))
            e.state.update { it.copy(positionMillis = 60_000) }
            c.next()
        }
        pressed(HeldStreams("e13"), start, { it.previous() }) { e, c ->
            assertEquals("e12" to emptyList<Long>(), c.nowPlaying.value!!.item.itemId to e.seeks)
        }
    }

    @Test fun aNextOrPreviousWithNothingToGoToLeavesTheItemLoading() = runTest {
        for (forward in listOf(true, false)) {
            val id = if (forward) "e14" else "e11"
            pressed(HeldStreams(id), { _, _, c -> c.play(entry(id, 1), startMillis = 30_000) }, { if (forward) it.next() else it.previous() }) { e, c ->
                assertEquals(id, c.nowPlaying.value!!.item.itemId)
                assertEquals("https://e/$id" to 30_000L, e.loaded.last().let { it.url to it.startMillis }, "where it was to start")
                assertEquals(emptyList(), e.seeks)
            }
        }
    }

    @Test fun aNextToWhatOpensElsewhereLeavesTheItemLoading() = runTest {
        val start: suspend (TestGraph, FakeEngine, PlayerController) -> Unit = { l, _, c ->
            l.queueRepository.enqueue(PlayItem("se.ext", "comic", ContentType.COMIC, "Comic", "u"))
            c.play(entry("e11", 1))
        }
        pressed(HeldStreams("e11"), start, { it.next() }) { e, c ->
            assertEquals("e11" to "https://e/e11", c.nowPlaying.value!!.item.itemId to e.loaded.last().url)
        }
    }

    @Test fun aPreviousTriedAgainDoesNotStartTheItemOver() = runTest {
        withSeries { _, e, c ->
            c.play(entry("e12", 1))
            e.state.update { it.copy(positionMillis = 60_000) }
            c.previous()
            assertEquals("e12" to listOf(0L), c.nowPlaying.value!!.item.itemId to e.seeks)
            e.state.update { it.copy(positionMillis = 60_000) }
            c.previous(restarts = false)
            assertEquals("e11", c.nowPlaying.value!!.item.itemId)
        }
    }

    @Test fun entriesThatDoNotLoadAreNotTheEnd() = runTest {
        withSeries(BROKEN_SECTION_BUNDLE) { _, e, c ->
            coroutineScope {
                val notices = async(start = CoroutineStart.UNDISPATCHED) { c.notices.take(2).toList() }
                c.play(entry("e11", 1))
                assertTrue(c.nowPlaying.value!!.entries.isEmpty())
                assertEquals(true to true, e.navigation)
                c.next()
                e.end()
                c.onEvent(EngineEvent.Ended)
                assertEquals(List(2) { PlayerNotice.EntryFailed(forward = true) }, notices.await())
            }
            assertEquals("e11", c.nowPlaying.value!!.item.itemId)
        }
    }

    /** The section a, b, c, whose page is held until [gate] opens; [fails] of the first loads end without it. */
    private class HeldEntries(var fails: Int = 0) : NavigationSource by GatedSource(emptyList(), pointer = -1) {
        val gate = CompletableDeferred<Unit>()
        var loads = 0
        var ended = 0
        private val ids = listOf("a", "b", "c")

        override suspend fun entries(item: PlayItem, ref: EntryRef): EntriesPage {
            loads++
            try {
                gate.await()
            } finally {
                ended++
            }
            if (fails > 0) {
                fails--
                return EntriesPage(emptyList(), null, last = false, failed = true)
            }
            return EntriesPage(ids.map { Item(it, ContentType.PODCAST, it, "u") }, null, last = item.itemId == ids.last())
        }

        override suspend fun nextEntry(np: NowPlaying) = beside(np, 1)
        override suspend fun previousEntry(np: NowPlaying) = beside(np, -1)
        private fun beside(np: NowPlaying, step: Int) = ids.getOrNull(ids.indexOf(np.item.itemId) + step)?.let(::held)

        companion object {
            fun held(id: String) = rss(id).copy(entry = EntryRef("sr", "Show", "s1", 1))
        }
    }

    /** A player on [id], whose entries are being loaded by [source]. */
    private fun TestScope.playing(id: String, source: HeldEntries): Pair<FakeEngine, PlayerController> {
        val e = FakeEngine()
        val c = PlayerController(playerParts(testGraph()), e, backgroundScope, { "en" }, tempDirectory(), source)
        c.open(HeldEntries.held(id))
        return e to c
    }

    @Test fun aNextOrPreviousWhileTheEntriesLoadWaitsForThem() = runTest {
        for ((forward, to) in listOf(true to "c", false to "a")) {
            val source = HeldEntries()
            val (_, c) = playing("b", source)
            c.nowPlaying.await { it?.entryRef != null }
            val move = backgroundScope.launch { if (forward) c.next() else c.previous() }
            runCurrent()
            assertEquals("b", c.nowPlaying.value!!.item.itemId)
            assertEquals(1 to 0, source.loads to source.ended, "the press left the load alone")
            source.gate.complete(Unit)
            move.join()
            assertEquals(to, c.nowPlaying.value!!.item.itemId)
        }
    }

    @Test fun anEndWhileTheEntriesLoadGoesOnOnceTheyAreThere() = runTest {
        val source = HeldEntries()
        val (e, c) = playing("a", source)
        c.nowPlaying.await { it?.entryRef != null }
        e.end()
        val end = backgroundScope.launch { c.onEvent(EngineEvent.Ended) }
        runCurrent()
        source.gate.complete(Unit)
        end.join()
        assertEquals("b", c.nowPlaying.value!!.item.itemId)
        c.nowPlaying.await { it?.entries?.size == 3 }
    }

    @Test fun aNextWithNothingToGoToKeepsTheEntries() = runTest {
        val source = HeldEntries()
        val (e, c) = playing("c", source)
        c.nowPlaying.await { it?.entryRef != null }
        val move = backgroundScope.launch { c.next() }
        runCurrent()
        source.gate.complete(Unit)
        move.join()
        assertEquals(3, c.nowPlaying.value!!.entries.size)
        assertEquals(true to false, e.navigation)
    }

    @Test fun anotherItemEndsTheLoadOfTheEntries() = runTest {
        val source = HeldEntries()
        val (_, c) = playing("a", source)
        c.nowPlaying.await { it?.entryRef != null }
        c.play(rss("x"))
        assertEquals(1 to 1, source.loads to source.ended)
        assertTrue(c.nowPlaying.value!!.entries.isEmpty())
    }

    @Test fun entriesThatFailedLoadAgainOnTheWayToTheNextOne() = runTest {
        val source = HeldEntries(fails = 1).also { it.gate.complete(Unit) }
        val (e, c) = playing("a", source)
        c.nowPlaying.await { it?.entriesFailed == true }
        runCurrent()
        assertEquals(true to true, e.navigation)
        c.next()
        assertEquals("b", c.nowPlaying.value!!.item.itemId)
    }

    private fun PlayerController.row(id: OptionId) = options.value!!.first { it.id == id }
    private fun PlayerController.on(id: OptionId) = (row(id) as OptionRow.Toggle).on

    @Test fun optionsFollowThePlayer() = runTest {
        val (_, e, c) = setup()
        runCurrent()
        assertNull(c.options.value)
        c.play(rss("a"))
        runCurrent()
        assertEquals(false, c.on(OptionId.LOOP))
        c.perform(PlayerCommand.SetLoop(true))
        runCurrent()
        assertEquals(true, c.on(OptionId.LOOP))
        c.perform(PlayerCommand.SetSpeed(1.5f))
        runCurrent()
        assertEquals(1.5f, e.state.value.speed)
        assertEquals(listOf<PlayerCommand>(PlayerCommand.SetSpeed(1.5f)), (c.row(OptionId.SPEED) as OptionRow.Menu).choices.filter { it.checked }.map { it.command })
        c.perform(PlayerCommand.SetSkipSilence(true))
        c.options.await { it?.let { (it.first { r -> r.id == OptionId.SKIP_SILENCE } as OptionRow.Toggle).on } == true }
        c.perform(PlayerCommand.SleepIn(10))
        runCurrent()
        assertTrue(c.sleepTimer.state.value is SleepState.Counting)
        c.perform(PlayerCommand.SleepOff)
        runCurrent()
        assertEquals(SleepState.Off, c.sleepTimer.state.value)
    }

    @Test fun liveHasNoLoopOrSpeed() = runTest {
        val (_, _, c) = setup()
        c.play(rss("live", ContentType.LIVE))
        runCurrent()
        // why: the rows also need two settings, whose first read can wait for another thread that holds the database
        val ids = assertNotNull(c.options.await { it != null }).map { it.id }
        assertEquals(false, OptionId.LOOP in ids)
        assertEquals(false, OptionId.SPEED in ids)
    }

    @Test fun nextIsNonSuspendingAtTheSeam() = runTest {
        val (l, e, c) = setup()
        l.queueRepository.enqueue(rss("b"))
        e.navigationFlow.await { it == (false to true) }
        c.play(rss("a"))
        c.perform(PlayerAction.Next)
        c.nowPlaying.await { it?.item?.itemId == "b" }
    }

    @Test fun rotatingTheTunnelOnEachNewVideoSkipsReloadsOfTheSameItem() = runTest {
        val tunnel = FakeTunnel()
        val l = testGraph(tunnel = tunnel)
        val c = PlayerController(l, FakeEngine(), backgroundScope)
        val conf = "[Interface]\nPrivateKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=\nAddress = 10.0.0.2/32\n[Peer]\nPublicKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=\nEndpoint = %s.example:51820\n"
        l.tunnelControl.importServer("s1.conf", conf.replace("%s", "s1"))
        l.tunnelControl.importServer("s2.conf", conf.replace("%s", "s2"))
        l.prefs.set(TunnelRotateVideoPref, true)
        l.prefs.set(TunnelOnPref, true)
        l.tunnelControl.start()
        l.tunnelControl.state.await { it == TunnelState.Up("s1") }
        // why: the rotation's settle wait runs on runTest's virtual time while the tunnel comes up on real IO, so wait for the real state before the next play
        c.play(rss("a"))
        l.tunnelControl.state.await { it == TunnelState.Up("s2") }
        assertEquals(listOf("s1", "s2"), tunnel.started)
        c.play(rss("b"))
        l.tunnelControl.state.await { it == TunnelState.Up("s1") }
        assertEquals(listOf("s1", "s2", "s1"), tunnel.started)
        c.play(rss("b"))
        assertEquals(3, tunnel.started.size)
    }

    @Test fun fineSpeedStepsRoundAndClamp() = runTest {
        val (_, e, c) = setup()
        c.play(rss("a"))
        c.setSpeed(1.13f)
        assertEquals(1.15f, e.state.value.speed)
        c.setSpeed(5f)
        assertEquals(3f, e.state.value.speed)
        c.setSpeed(0.1f)
        assertEquals(0.25f, e.state.value.speed)
    }

    @Test fun abLoopSeeksBackAtEndAndClearsOnNewItem() = runTest {
        val (_, e, c) = setup()
        c.play(rss("a"))
        e.play()
        e.seekTo(10_000L)
        c.setLoopStart()
        e.seekTo(25_000L)
        c.setLoopEnd()
        assertEquals(AbLoop(10_000L, 25_000L), c.abLoop.value)
        assertTrue(c.abLoop.value.active)

        e.seeks.clear()
        e.state.update { it.copy(positionMillis = 25_500L) }
        c.onState(e.state.value)
        assertEquals(listOf(10_000L), e.seeks)

        c.clearAbLoop()
        assertEquals(AbLoop(), c.abLoop.value)

        // Setting B before A falls back to 0..B, and opening a new item clears the loop
        e.seekTo(15_000L)
        c.setLoopEnd()
        assertEquals(AbLoop(0L, 15_000L), c.abLoop.value)
        c.play(rss("b"))
        assertEquals(AbLoop(), c.abLoop.value)
    }

    @Test fun abLoopIgnoresLiveItems() = runTest {
        val (_, e, c) = setup()
        c.play(rss("live", ContentType.LIVE))
        e.seekTo(5_000L)
        c.setLoopStart()
        e.seekTo(15_000L)
        c.setLoopEnd()
        assertEquals(AbLoop(), c.abLoop.value)
    }

    @Test fun videoScaleCyclesThroughAllModes() = runTest {
        val (_, e, c) = setup()
        c.play(rss("a"))
        assertEquals(VideoScaleMode.FIT, e.state.value.videoScaleMode)
        assertEquals(VideoScaleMode.CROP, c.cycleVideoScaleMode())
        assertEquals(VideoScaleMode.CROP, e.state.value.videoScaleMode)
        assertEquals(VideoScaleMode.STRETCH, c.cycleVideoScaleMode())
        assertEquals(VideoScaleMode.FIT, c.cycleVideoScaleMode())
        c.setVideoScaleMode(VideoScaleMode.CROP)
        assertEquals(VideoScaleMode.CROP, e.state.value.videoScaleMode)
    }

    @Test fun volumeBoostAndSubtitlePrefsFlowToEngineAndDelayResets() = runTest {
        val (_, e, c) = setup()
        c.play(rss("a"))
        c.setVolumeBoost(1.75f)
        c.setSubtitleScale(1.5f)
        c.setSubtitleBackgroundAlpha(0.85f)
        e.state.await { it.volumeBoost == 1.75f }
        e.subtitleAppearanceFlow.await { it == SubtitleAppearance(1.5f, 0.85f) }

        c.setSubtitleDelay(50_000L)
        assertEquals(10_000L, e.state.value.subtitleDelayMillis)
        c.setSubtitleDelay(-50_000L)
        assertEquals(-10_000L, e.state.value.subtitleDelayMillis)

        c.play(rss("b"))
        assertEquals(0L, e.state.value.subtitleDelayMillis)
    }
}
