package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** docs/ui.md, "Series page": a row's play button goes by what the player really has, also while its engine still holds the item before it. */
class PlayingNowTest : UiTest() {
    private val feed = PlayItem("rss", "r1", ContentType.PODCAST, "Feed episode", "https://t.test/r1.mp3")
    private val talk = PlayItem("t.ext", "e1", ContentType.PODCAST, "Talk", "https://t.test/e1")

    /** What the source of [talk] answers to each load of it. */
    private val answers = ArrayDeque<CompletableDeferred<HttpResponse>>()
    private val ok = HttpResponse("https://t.test/e1", 200, emptyMap(), "{}")

    // why: a parameter with the default, because detekt's InjectDispatcher flags Dispatchers.Unconfined used in a body
    private fun unconfinedGraph(http: HttpFetcher, db: TybaDatabase, clock: () -> Long, dispatcher: CoroutineDispatcher = Dispatchers.Unconfined) = testGraph(extensionHttp = http, db = db, clock = clock, defaultDispatcher = dispatcher)

    private val lib: TestGraph by lazy {
        val http = HttpFetcher { answers.removeFirst().await() }
        val graph = testFixture(newGraph = { d, clock -> unconfinedGraph(http, d, clock) }).graph
        val manifest = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["detail"]}"""
        val code = """
globalThis.extension = {
  detail(id) { return { item: { id, type: "video", title: id, url: "https://t.test/" + id }, parts: id === "film" ? [{ id: "p1", title: "A" }, { id: "p2", title: "B" }] : undefined, partsKind: "parts" }; },
  async streams(id) { if (id !== "e1") return { streams: [{ url: "https://t.test/" + id, kind: "progressive" }] }; await http.get("https://t.test/" + id); return { streams: [{ url: "https://t.test/" + id + ".mp3", kind: "audio-only" }] }; } };"""
        runBlocking { graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test")) }
        graph
    }
    private val ui: PlayerUi by lazy { testPlayerUi(lib) }
    private val engine get() = ui.controller.engine as FakeEngine
    private val tapped = mutableListOf<PlayItem>()

    private suspend fun until(check: (PlayingNow) -> Boolean): PlayingNow = withTimeout(10_000) { ui.playingNow().first(check) }

    private suspend fun playFeed() {
        until { it.item == null }.press(feed)
        until { it.holds(feed) && it.state == PlayingState.PLAYING }
    }

    private fun PlayingNow.press(target: PlayItem) = press(target) { tapped += it }

    @Test fun aRowPlaysInPlaceThenPausesAndGoesOn() = runBlocking<Unit> {
        playFeed()
        assertFalse(ui.expanded)
        assertEquals(emptyList(), tapped)
        until { it.state == PlayingState.PLAYING }.press(feed)
        until { it.state == PlayingState.PAUSED }.press(feed)
        until { it.state == PlayingState.PLAYING }
        assertEquals(1, engine.loaded.size)
    }

    @Test fun anItemStillLoadingIgnoresThePress() = runBlocking<Unit> {
        val answer = CompletableDeferred<HttpResponse>().also { answers += it }
        playFeed()
        until { it.holds(feed) }.press(talk)
        val loading = until { it.holds(talk) }
        assertEquals(PlayingState.LOADING, loading.state)
        loading.press(talk)
        assertFalse(engine.state.value.playing, "the item before it does not go on under the new row")
        answer.complete(ok)
        until { it.holds(talk) && it.state == PlayingState.PLAYING }
        assertEquals(2, engine.loaded.size)
    }

    @Test fun anItemThatFailedToLoadStartsAgain() = runBlocking<Unit> {
        answers += CompletableDeferred<HttpResponse>().apply { completeExceptionally(IllegalStateException("down")) }
        answers += CompletableDeferred(ok)
        playFeed()
        until { it.holds(feed) }.press(talk)
        until { it.holds(talk) && it.state == PlayingState.FAILED }.press(talk)
        until { it.holds(talk) && it.state == PlayingState.PLAYING }
        assertTrue(engine.loaded.last().toString().contains("e1.mp3"))
        assertFalse(ui.expanded)
    }

    @Test fun anItemThatFailedWhilePlayingStartsAgain() = runBlocking<Unit> {
        playFeed()
        engine.state.update { it.copy(error = "gone", playing = false) }
        until { it.state == PlayingState.FAILED }.press(feed)
        until { it.holds(feed) && it.state == PlayingState.PLAYING }
        assertEquals(2, engine.loaded.size)
        assertFalse(engine.navigation.first, "the item is not on its own back stack")
    }

    @Test fun inASessionAnItemThatFailedWhilePlayingStartsAgainToo() = runBlocking<Unit> {
        val film = PlayItem("t.ext", "film", ContentType.VIDEO, "Film", "https://t.test/film")
        val watch = lib.watchTogether
        watch.host()
        try {
            ui.controller.open(film)
            until { it.holds(film) && it.state == PlayingState.PLAYING }
            engine.state.update { it.copy(error = "gone", playing = false) }
            val loads = engine.loaded.size
            until { it.state == PlayingState.FAILED }.press(film)
            withTimeout(10_000) { engine.loadCount.first { it > loads } }
            until { it.holds(film) && it.state != PlayingState.FAILED }
            assertEquals(emptyList(), tapped)
        } finally {
            watch.end()
        }
    }

    @Test fun aPartThatFailedStartsThatPartAgain() = runBlocking<Unit> {
        lib.prefs.set(HistoryPausedPref, true)
        val film = PlayItem("t.ext", "film", ContentType.VIDEO, "Film", "https://t.test/film")
        until { it.item == null }.press(film)
        until { it.holds(film) && it.state == PlayingState.PLAYING }
        ui.controller.playPart(1)
        withTimeout(10_000) { ui.controller.nowPlaying.first { it?.partIndex == 1 } }
        // why: the source is asked once more by itself, so the failure is shown when that fails too
        engine.state.update { it.copy(error = "gone", playing = false) }
        withTimeout(10_000) { engine.loadCount.first { it == 3 } }
        withTimeout(10_000) { ui.controller.nowPlaying.first { it?.loading == false } }
        engine.state.update { it.copy(error = "still gone", playing = false) }
        until { it.state == PlayingState.FAILED }.press(film)
        withTimeout(10_000) { engine.loadCount.first { it == 4 } }
        assertEquals("https://t.test/p2", engine.loaded.last().url)
        assertFalse(ui.expanded)
    }

    @Test fun anItemThatEndedIsNoLongerHeld() = runBlocking<Unit> {
        playFeed()
        engine.finish()
        assertNull(until { !it.holds(feed) }.item)
    }

    @Test fun inASessionTheButtonDoesWhatATapDoes() = runBlocking<Unit> {
        val watch = lib.watchTogether
        watch.host()
        try {
            until { it.item == null }.press(feed)
            assertEquals(listOf(feed), tapped)
            assertNull(ui.controller.nowPlaying.value)
        } finally {
            watch.end()
        }
    }
}
