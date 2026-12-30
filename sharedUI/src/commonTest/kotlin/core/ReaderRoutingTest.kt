package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Opening
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReaderRoutingTest : UiTest() {
    private val chapter = PlayItem("s", "c1", ContentType.COMIC, "Chapter 1", "u")
    private val video = PlayItem("s", "v1", ContentType.VIDEO, "Video", "u")

    @Test fun aComicChapterOpensTheReaderNotThePlayer() {
        val ui = testPlayerUi(testGraph())
        ui.expanded = true
        ui.open(chapter)
        assertEquals(chapter, ui.reading)
        assertFalse(ui.expanded, "the player steps back behind the reader")
        assertNull(ui.controller.nowPlaying.value, "nothing was handed to the player")
    }

    @Test fun aBookEntryOpensTheBookReaderNotThePlayer() {
        val ui = testPlayerUi(testGraph())
        val engine = ui.controller.engine as FakeEngine
        engine.begin()
        ui.expanded = true
        val book = PlayItem("s", "b1", ContentType.BOOK, "Chapter 1", "u")
        ui.open(book)
        assertEquals(book, ui.readingBook)
        assertNull(ui.reading)
        assertFalse(ui.expanded)
        assertTrue(engine.state.value.playing, "docs/player.md: what plays keeps playing under the book reader")
        assertNull(ui.controller.nowPlaying.value, "nothing was handed to the player")
    }

    @Test fun openingAComicKeepsWhatIsPlaying() {
        val ui = testPlayerUi(testGraph())
        val engine = ui.controller.engine as FakeEngine
        engine.begin()
        ui.open(chapter)
        assertTrue(engine.state.value.playing, "docs/player.md: music read to keeps playing under the reader")
    }

    @Test fun theReaderAndThePlayerAreOneOverlayAnswer() {
        val ui = testPlayerUi(testGraph())
        val overlays = Overlays(ui)
        assertFalse(overlays.anyOpen)
        ui.open(video)
        assertTrue(overlays.open is PlayerOverlay)
        ui.open(chapter)
        assertTrue(overlays.open is ReaderOverlay)
        overlays.closeAll()
        assertNull(ui.reading)
        assertFalse(overlays.anyOpen)
        ui.open(PlayItem("s", "b1", ContentType.BOOK, "Book", "u"))
        assertTrue(overlays.open is BookReaderOverlay)
        overlays.closeAll()
        assertNull(ui.readingBook)
        assertFalse(overlays.anyOpen)
    }

    @Test fun aRowsPlayButtonLeavesThePageInView() {
        val ui = testPlayerUi(testGraph())
        ui.open(video, expand = false)
        assertFalse(ui.expanded)
        assertEquals(video, ui.controller.nowPlaying.value?.item)
    }

    @Test fun anythingElseStillOpensThePlayer() {
        val ui = testPlayerUi(testGraph())
        ui.open(video)
        assertNull(ui.reading)
        assertTrue(ui.expanded)
    }

    @Test fun anUnavailableChapterOpensNothingAndKeepsItsReason() {
        val ui = testPlayerUi(testGraph())
        val unavailable = chapter.copy(unavailable = "Removed by the source")
        ui.open(unavailable)
        assertNull(ui.reading)
        assertFalse(ui.expanded)
        assertNull(ui.controller.nowPlaying.value)
        assertEquals(unavailable, ui.blocked)
    }

    private val series = PlayItem("s", "sr1", ContentType.VIDEO, "A series", "u", thumbnail = "art", kind = ItemKind.SERIES)

    @Test fun aSeriesCardOpensItsPageAndPlaysNothing() {
        val ui = testPlayerUi(testGraph())
        val shown = mutableListOf<Opening.SeriesPage>()
        ui.showSeries = { shown += it }
        ui.open(series)
        assertEquals(listOf(Opening.SeriesPage("s", "sr1", "A series", "art")), shown)
        assertNull(ui.reading)
        assertFalse(ui.expanded)
        assertNull(ui.controller.nowPlaying.value)
    }

    @Test fun theCardOfAFilmOpensItsPageAndWatchTherePlaysIt() {
        val ui = testPlayerUi(testGraph())
        val shown = mutableListOf<PlayItem>()
        ui.showFilm = { shown += it }
        val film = video.copy(kind = ItemKind.WORK)
        ui.openCard(film)
        assertEquals(listOf(film), shown)
        assertNull(ui.controller.nowPlaying.value)
        ui.open(film)
        assertEquals(1, shown.size)
        assertEquals("v1", ui.controller.nowPlaying.value?.item?.itemId)
    }

    @Test fun theCardOfAnythingElseOpensAsEver() {
        val ui = testPlayerUi(testGraph())
        val shown = mutableListOf<PlayItem>()
        ui.showFilm = { shown += it }
        ui.openCard(chapter)
        assertEquals(chapter, ui.reading)
        ui.openCard(video)
        assertEquals("v1", ui.controller.nowPlaying.value?.item?.itemId)
        assertTrue(shown.isEmpty())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun tappingASeriesCardOpensThePage() = runComposeUiTest {
        val shown = mutableListOf<Opening.SeriesPage>()
        setContent {
            PlayerTestHost(testGraph()) { ui ->
                ui.showSeries = { shown += it }
                // why: a thumbnail that fails to load shows a retry button over the card centre, where the click lands
                MediaCard(MediaItemUi(series.copy(thumbnail = null)), NoMenu, { ui.open(series) })
            }
        }
        onNodeWithContentDescription("A series, Series").performClick()
        assertEquals(1, shown.size)
    }

    @Test fun aComicFromTheQueueOpensTheReader() = runBlocking {
        val lib = testGraph()
        val ui = testPlayerUi(lib)
        lib.queueRepository.enqueue(chapter)
        val id = lib.queueRepository.queue().first().single().id
        lib.queueRepository.playFromQueue(id)?.let { ui.open(it) }
        assertEquals(chapter.itemId, ui.reading?.itemId)
        assertNull(ui.controller.nowPlaying.value)
    }

    @Test fun theQueueReachingAComicOpensTheReader() = runBlocking {
        val lib = testGraph()
        val ui = testPlayerUi(lib)
        lib.queueRepository.enqueue(chapter)
        ui.controller.play(video)
        ui.controller.next()
        assertEquals(chapter, ui.reading)
        assertEquals("v1", ui.controller.nowPlaying.value?.item?.itemId)
    }

    @Test fun aComicOpenedStraightOnTheControllerStillOpensTheReader() {
        val ui = testPlayerUi(testGraph())
        ui.controller.open(chapter)
        assertEquals(chapter, ui.reading)
        assertNull(ui.controller.nowPlaying.value)
    }

    @Test fun playAllStartingWithAComicOpensTheReaderAndQueuesTheRest() = runBlocking {
        val lib = testGraph()
        val ui = testPlayerUi(lib)
        playAll(listOf(chapter, video), testItemActions(lib).menuEvents(), ui::open)
        assertEquals(chapter, ui.reading)
        assertEquals(listOf("v1"), lib.queueRepository.queue().first().map { it.itemId })
    }
}
