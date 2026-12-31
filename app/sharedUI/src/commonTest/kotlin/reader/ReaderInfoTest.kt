package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemStats
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.Tag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.channels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

private const val WORK_TEXT = "A lamplighter finds a street that is on no map."

internal val infoChapter = PlayItem("t.ext", "c12", ContentType.COMIC, "The Bakery", "https://h/c12", entry = EntryRef("s1", "Lantern Street", section = 2, number = 12.0), stats = ItemStats(views = 12_000, likes = 340))

internal fun infoSeries(poster: String? = null) = Series("s1", "Lantern Street", "https://h/s1", poster = poster, description = WORK_TEXT, genres = listOf("Mystery"), year = 2019, creator = CreatorRef("UC1", "Ada Inkwell"), type = ContentType.COMIC, tags = listOf(Tag("slice", "Slice of life")))

/** docs/reader.md: Info over the comic and the book reader, drawn from the shared detail contract (docs/ui.md, "Detail pages"). */
@OptIn(ExperimentalTestApi::class)
class ReaderInfoTest : UiTest() {
    private val stack = NavState()

    private fun ComposeUiTest.info(item: PlayItem, work: InfoWork = InfoWork(), document: BookDocument? = null, gate: ContentGate = ContentGate()) {
        val graph = testGraph()
        setContent {
            TestHost(graph, shell = testShell(expanded = true, stack = stack)) {
                val events = remember { ReaderInfoEvents(testLinkEvents(graph), NoMenu) {} }
                CompositionLocalProvider(LocalContentGate provides gate) { ReaderInfoDialog(readerDetail(item, work, "Fixture Comics", events, {}, document), {}, {}, {}) }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.count(text: String) = onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun aChapterStatesItsOwnFactsAndNamesWhatIsItsWorks() = runComposeUiTest(1000, 1000) {
        info(infoChapter, InfoWork(infoSeries()))
        onNodeWithTag("detail-title").assertTextEquals("The Bakery")
        assertEquals(1, count("About Lantern Street"))
        onNodeWithText(WORK_TEXT).assertExists()
        listOf("Part of", "Creator", "Views", "Likes", "Source").forEach { assertEquals(1, count(it), it) }
        assertEquals(1, count("Slice of life, Mystery"))
        // why: the year is the work's first, not this chapter's, and the chapter is open already
        assertEquals(0, count("Year"))
        onNodeWithTag("detail-primary").assertDoesNotExist()
    }

    @Test fun theWorkOpensItsPage() = runComposeUiTest(1000, 1000) {
        info(infoChapter, InfoWork(infoSeries()))
        onNode(hasText("Go to series") and hasClickAction()).performScrollTo().performClick()
        waitForIdle()
        assertEquals("s1", stack.shown.filterIsInstance<SeriesRoute>().single().seriesId)
    }

    @Test fun theCreatorOpensTheirPage() = runComposeUiTest(1000, 1000) {
        info(infoChapter, InfoWork(infoSeries()))
        // why: the header names them and the facts do
        onAllNodes(hasText("Ada Inkwell") and hasClickAction()).onLast().performScrollTo().performClick()
        waitForIdle()
        assertEquals("UC1", stack.channels.single().creatorId)
    }

    @Test fun aWorkGivenAsTheCreatorIsNotOne() = runComposeUiTest(1000, 1000) {
        info(infoChapter.copy(creatorId = "s1", creatorName = "Lantern Street"))
        assertEquals(0, count("Creator"))
        assertEquals(1, count("Part of"))
    }

    @Test fun whatIsNotKnownIsNotStated() = runComposeUiTest(1000, 1000) {
        info(PlayItem("t.ext", "z", ContentType.COMIC, "Untitled zine", ""))
        onNodeWithTag("detail-title").assertTextEquals("Untitled zine")
        onNodeWithTag("detail-synopsis").assertDoesNotExist()
        onNodeWithTag("detail-cover").assertDoesNotExist()
        listOf("Part of", "Creator", "Views", "Likes", "Go to series", "Open in browser", "Genres").forEach { assertEquals(0, count(it), it) }
    }

    @Test fun aBookOnThisDeviceStatesWhatItsOpenFileSaysAndNoWork() = runComposeUiTest(1000, 1000) {
        val book = PlayItem(LOCAL_SOURCE, "h", ContentType.BOOK, "Tides", "", entry = EntryRef("h", "Tides", "book", 1, 1.0))
        info(book, document = BookDocument("Tides", authors = listOf("Ann Author"), description = "Notes from a shore.", chapters = emptyList()))
        onNodeWithText("Notes from a shore.").assertExists()
        assertEquals(1, count("Creator"))
        listOf("Part of", "Go to series", "About Tides").forEach { assertEquals(0, count(it), it) }
    }

    @Test fun aBlurredChapterTellsNothingAboutItself() = runComposeUiTest(1000, 1000) {
        info(infoChapter.copy(contentRating = ContentRating.EROTICA), InfoWork(infoSeries()), gate = ContentGate(sfwMode = true, style = SfwStyle.BLUR))
        onNodeWithTag("detail-header").assertExists()
        listOf("The Bakery", WORK_TEXT, "Ada Inkwell", "Part of").forEach { assertEquals(0, count(it), it) }
    }

    @Test fun aHiddenChapterShowsTheGatesMessage() = runComposeUiTest(1000, 1000) {
        info(infoChapter.copy(contentRating = ContentRating.EROTICA), InfoWork(infoSeries()), gate = ContentGate(sfwMode = true, style = SfwStyle.HIDE))
        onNodeWithTag("gate-empty").assertExists()
        onNodeWithTag("detail-header").assertDoesNotExist()
    }

    @Test fun aChapterThatFailedToLoadStillHasItsInfoAndClosingItKeepsTheReader() = runComposeUiTest(1000, 800) {
        val graph = testGraph()
        lateinit var ui: PlayerUi
        setContent {
            PlayerTestHost(graph, shell = testShell(expanded = true)) { player ->
                ui = player
                ReaderScreen(player, WatchControls.None)
            }
        }
        // why: no such source is installed, so there are no pages to show
        runOnIdle { ui.reading = infoChapter }
        waitForIdle()
        onNodeWithTag("reader-info-open").performClick()
        waitForIdle()
        onNodeWithTag("detail-title").assertTextEquals("The Bakery")
        onNode(hasText("Close") and hasClickAction() and hasAnyAncestor(hasTestTag("reader-info"))).performClick()
        waitForIdle()
        onNodeWithTag("reader-info").assertDoesNotExist()
        assertNotNull(ui.reading)
    }

    @Test fun theBarOffersInfoAloneAsAButton() = runComposeUiTest {
        var opened = 0
        setContent { TestHost(testGraph()) { TopBar("Work", "Ch. 1", {}, onInfo = { opened++ }) } }
        waitForIdle()
        onNodeWithContentDescription("Information").performClick()
        assertEquals(1, opened)
        onNodeWithContentDescription("More options").assertDoesNotExist()
    }

    @Test fun aWideBarKeepsInfoAsAButtonBesideTheMenuOfWatchTogether() = runComposeUiTest {
        var opened = 0
        var watched = 0
        setContent { TestHost(testGraph()) { TopBar("Work", "Ch. 1", {}, onInfo = { opened++ }, onWatch = { watched++ }) } }
        waitForIdle()
        onNodeWithTag("reader-info-open").performClick()
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        onNodeWithText("Information").assertDoesNotExist()
        onNodeWithText("Watch together").performClick()
        waitForIdle()
        assertEquals(1 to 1, opened to watched)
    }

    @Test fun aNarrowBarPutsInfoAndWatchTogetherInOneMenu() = runComposeUiTest(400, 800) {
        var opened = 0
        var watched = 0
        setContent { TestHost(testGraph()) { TopBar("Work", "Ch. 1", {}, onInfo = { opened++ }, onWatch = { watched++ }) } }
        waitForIdle()
        onNodeWithTag("reader-info-open").assertDoesNotExist()
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        onNodeWithText("Information").performClick()
        waitForIdle()
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        onNodeWithText("Watch together").performClick()
        waitForIdle()
        assertEquals(1 to 1, opened to watched)
    }
}
