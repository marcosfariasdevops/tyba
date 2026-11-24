package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.reader.tapZone
import io.gitlab.marcosfariasdev.tyba.core.player.FakeEngine
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription

import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.core.library.Opening
import io.gitlab.marcosfariasdev.tyba.core.library.enqueue
import io.gitlab.marcosfariasdev.tyba.core.library.playFromQueue
import io.gitlab.marcosfariasdev.tyba.core.library.queue
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReaderRoutingTest {
    private val chapter = PlayItem("s", "c1", ContentType.COMIC, "Chapter 1", "u")
    private val video = PlayItem("s", "v1", ContentType.VIDEO, "Video", "u")

    @Test fun aComicChapterOpensTheReaderNotThePlayer() {
        val ui = testPlayerUi(testLibrary())
        ui.expanded = true
        ui.open(chapter)
        assertEquals(chapter, ui.reading)
        assertFalse(ui.expanded, "the player steps back behind the reader")
        assertNull(ui.controller.nowPlaying.value, "nothing was handed to the player")
    }

    @Test fun openingAComicPausesWhatIsPlaying() {
        val ui = testPlayerUi(testLibrary())
        val engine = ui.controller.engine as FakeEngine
        engine.begin()
        assertTrue(engine.state.value.playing)
        ui.open(chapter)
        assertFalse(engine.state.value.playing, "a full-screen reader does not leave sound running under it")
    }

    @Test fun theReaderAndThePlayerAreOneOverlayAnswer() {
        val ui = testPlayerUi(testLibrary())
        val overlays = Overlays(ui)
        assertFalse(overlays.anyOpen)
        ui.open(video)
        assertTrue(overlays.open is PlayerOverlay)
        ui.open(chapter)
        assertTrue(overlays.open is ReaderOverlay)
        overlays.closeAll()
        assertNull(ui.reading)
        assertFalse(overlays.anyOpen)
    }

    @Test fun anythingElseStillOpensThePlayer() {
        val ui = testPlayerUi(testLibrary())
        ui.open(video)
        assertNull(ui.reading)
        assertTrue(ui.expanded)
    }

    @Test fun anUnavailableChapterOpensNothingAndKeepsItsReason() {
        val ui = testPlayerUi(testLibrary())
        val unavailable = chapter.copy(unavailable = "Removed by the source")
        ui.open(unavailable)
        assertNull(ui.reading)
        assertFalse(ui.expanded)
        assertNull(ui.controller.nowPlaying.value)
        assertEquals(unavailable, ui.blocked)
    }

    private val series = PlayItem("s", "sr1", ContentType.VIDEO, "A series", "u", thumbnail = "art", kind = ItemKind.SERIES)

    @Test fun aSeriesCardOpensItsPageAndPlaysNothing() {
        val ui = testPlayerUi(testLibrary())
        val shown = mutableListOf<Opening.SeriesPage>()
        ui.showSeries = { shown += it }
        ui.open(series)
        assertEquals(listOf(Opening.SeriesPage("s", "sr1", "A series", "art")), shown)
        assertNull(ui.reading)
        assertFalse(ui.expanded)
        assertNull(ui.controller.nowPlaying.value)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun tappingASeriesCardOpensThePage() = runComposeUiTest {
        val shown = mutableListOf<Opening.SeriesPage>()
        setContent {
            TestHost(testLibrary()) {
                val ui = LocalPlayerUi.current
                ui.showSeries = { shown += it }
                MediaCard(series, onClick = { ui.open(series) })
            }
        }
        onNodeWithContentDescription("A series, Series").performClick()
        assertEquals(1, shown.size)
    }

    @Test fun aComicFromTheQueueOpensTheReader() = runBlocking {
        val ui = testPlayerUi(testLibrary())
        ui.library.enqueue(chapter)
        val id = ui.library.queue().first().single().id
        ui.library.playFromQueue(id)?.let { ui.open(it) }
        assertEquals(chapter.itemId, ui.reading?.itemId)
        assertNull(ui.controller.nowPlaying.value)
    }

    @Test fun theQueueReachingAComicOpensTheReader() = runBlocking {
        val ui = testPlayerUi(testLibrary())
        ui.library.enqueue(chapter)
        ui.controller.play(video)
        ui.controller.next()
        assertEquals(chapter, ui.reading)
        assertEquals("v1", ui.controller.nowPlaying.value?.item?.itemId)
    }

    @Test fun aComicOpenedStraightOnTheControllerStillOpensTheReader() {
        val ui = testPlayerUi(testLibrary())
        ui.controller.open(chapter)
        assertEquals(chapter, ui.reading)
        assertNull(ui.controller.nowPlaying.value)
    }

    @Test fun playAllStartingWithAComicOpensTheReaderAndQueuesTheRest() = runBlocking {
        val ui = testPlayerUi(testLibrary())
        playAll(ui, listOf(chapter, video))
        assertEquals(chapter, ui.reading)
        assertEquals(listOf("v1"), ui.library.queue().first().map { it.itemId })
    }

    @Test fun edgeTapsFollowTheReadingDirection() {
        assertEquals(listOf(-1, 0, 1), listOf(0.1f, 0.5f, 0.9f).map { tapZone(it, rtl = false) })
        assertEquals(listOf(1, 0, -1), listOf(0.1f, 0.5f, 0.9f).map { tapZone(it, rtl = true) }, "right to left: the left edge turns forward")
    }
}
