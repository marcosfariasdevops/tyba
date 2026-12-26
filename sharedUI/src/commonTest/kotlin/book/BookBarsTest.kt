package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.testEpub
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZonesSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.setAndShow
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/reader.md, "Books": the book reader's bars, its progress and the panel beside the page. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class BookBarsTest : UiTest() {
    private lateinit var ui: PlayerUi

    private fun ComposeUiTest.open() {
        val graph = testGraph()
        val text = "<p>" + "the tide came in before the bell ".repeat(300) + "</p>"
        systemFileSystem().write(graph.localBooks.file("bars")) { write(testEpub(title = "The Harbor Almanac", chapters = listOf("a.xhtml" to "<h1>Slate</h1>$text", "b.xhtml" to "<h1>Nets</h1>$text"))) }
        runBlocking { graph.prefs.setAndShow(TapZonesSeenPref, true) }
        setContent {
            PlayerTestHost(graph, desktop = true) { player ->
                ui = player
                CompositionLocalProvider(LocalBookMeasureDispatcher provides UnconfinedTestDispatcher()) { BookReaderScreen(ui, WatchControls(null, {}) { _, _, _ -> }) }
            }
        }
        runOnIdle { ui.readingBook = PlayItem(LOCAL_SOURCE, "bars", ContentType.BOOK, "Row title", "u") }
        waitFor { shows("book-pager") }
        waitForIdle()
    }

    private fun ComposeUiTest.shows(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun ComposeUiTest.says(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test fun aWideBarShowsItsActionsAndHowLongTheChapterStillTakes() = runComposeUiTest(1280, 800) {
        open()
        listOf("book-find", "book-bookmark", "book-fullscreen", "reader-info-open", "book-slider").forEach { onNodeWithTag(it).assertIsDisplayed() }
        waitFor { shows("book-time-left") }
        assertTrue(onAllNodesWithText("min left in the chapter", substring = true).fetchSemanticsNodes().isNotEmpty())
        val left = onNodeWithTag("book-time-left").fetchSemanticsNode().boundsInRoot
        val slider = onNodeWithTag("book-slider").fetchSemanticsNode().boundsInRoot
        assertTrue(left.bottom < slider.top)
        onRoot().performKeyInput { pressKey(Key.M) }
        waitFor { !shows("book-time-left") }
    }

    @Test fun aNarrowBarKeepsFindAndTheBookmarkAndPutsTheRestInItsMenu() = runComposeUiTest(400, 800) {
        open()
        listOf("book-find", "book-bookmark").forEach { onNodeWithTag(it).assertIsDisplayed() }
        onNodeWithTag("book-time-left").assertDoesNotExist()
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        listOf("Enter fullscreen", "Information", "Watch together").forEach { assertTrue(says(it), it) }
    }

    @Test fun aTapOrTheWheelOnABarStaysOffThePage() = runComposeUiTest(1280, 800) {
        open()
        repeat(2) {
            onRoot().performKeyInput { pressKey(Key.PageDown) }
            waitForIdle()
        }
        fun percent() = onNodeWithTag("book-slider").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
        val at = percent()
        assertTrue(at > 0f)
        val next = onNodeWithContentDescription("Next chapter").fetchSemanticsNode().boundsInRoot
        val spots = listOf("title" to onNodeWithText("The Harbor Almanac", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center, "gap" to Offset(next.right + 6f, next.center.y))
        for ((name, spot) in spots) {
            onRoot().performTouchInput { click(spot) }
            waitForIdle()
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            assertTrue(shows("book-top-bar"), "a tap on the $name hid the bars")
            assertEquals(at, percent(), "a tap on the $name turned the page")
            onRoot().performMouseInput {
                moveTo(spot)
                scroll(1f)
            }
            waitForIdle()
            assertEquals(at, percent(), "the wheel over the $name turned the page")
        }
        // why: the same tap below the bar turns the page, so the ones above say something
        onNodeWithTag("book-pager").performTouchInput { click(Offset(spots.first().second.x, 400f)) }
        waitFor { percent() < at }
    }

    @Test fun whatStandsOverThePageStandsBesideThePanel() = runComposeUiTest(1280, 800) {
        open()
        onNodeWithContentDescription("Contents").performClick()
        waitForIdle()
        val panel = onNodeWithTag("book-toc").fetchSemanticsNode().boundsInRoot
        onRoot().performTouchInput { click(Offset(600f, 400f)) }
        waitFor { shows("book-status-bar") }
        assertTrue(onNodeWithTag("book-status-bar").fetchSemanticsNode().boundsInRoot.right <= panel.left)
        onRoot().performTouchInput { longClick(Offset(200f, 300f)) }
        waitFor { shows("book-selection-actions") }
        val actions = onNodeWithTag("book-selection-actions").fetchSemanticsNode().boundsInRoot
        assertEquals(panel.left / 2, actions.center.x, absoluteTolerance = 12f)
    }

    @Test fun aChapterNamedByItsNumberIsNamedOnce() = runComposeUiTest(1280, 800) {
        setContent { TestHost(testGraph()) { BookTopBar("Work", "Chapter 4", {}, entryLabel = "Chapter 4") } }
        onNodeWithText("Chapter 4").assertIsDisplayed()
    }

    @Test fun theBarsTargetsDoNotOverlap() {
        for (width in listOf(360, 600, 1280)) {
            runComposeUiTest(width, 800) {
                open()
                for (bar in listOf("book-top-bar", "book-bottom-bar")) {
                    val targets = onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(bar))).fetchSemanticsNodes().map { it.touchBoundsInRoot }
                    assertTrue(targets.size >= 4, "$bar at $width")
                    targets.forEachIndexed { i, a ->
                        assertTrue(a.width >= 48f && a.height >= 48f && a.left >= 0f && a.right <= width, "$bar at $width: $a")
                        targets.drop(i + 1).forEach { b -> assertTrue(a.intersect(b).let { it.width <= 0.5f || it.height <= 0.5f }, "$bar at $width: $a over $b") }
                    }
                }
            }
        }
    }

    @Test fun theContentsAndTheSettingsTakeTurnsBesideThePage() = runComposeUiTest(1280, 800) {
        open()
        onNodeWithContentDescription("Contents").performClick()
        waitForIdle()
        val panel = onNodeWithTag("book-toc").fetchSemanticsNode().boundsInRoot
        assertTrue(panel.width <= 400f && panel.right > 1240f, "$panel")
        assertTrue(onNodeWithTag("book-bottom-bar").fetchSemanticsNode().boundsInRoot.right <= panel.left)
        onNodeWithContentDescription("Reading settings").performClick()
        waitFor { shows("book-settings") }
        onNodeWithTag("book-toc").assertDoesNotExist()
        onNodeWithTag("book-find").performClick()
        waitFor { shows("book-search-input") }
        onNodeWithTag("book-settings").assertDoesNotExist()
    }

    @Test fun aNarrowWindowHoldsTheSettingsInASheet() = runComposeUiTest(400, 800) {
        open()
        onNodeWithContentDescription("Reading settings").performClick()
        waitFor { shows("book-settings") }
        assertTrue(onNodeWithTag("book-settings").fetchSemanticsNode().boundsInRoot.width >= 390f)
        onNodeWithContentDescription("Close reading settings").performClick()
        waitFor { !shows("book-settings") }
    }

    @Test fun aPlaceInTheContentsOpensAndThePanelCloses() = runComposeUiTest(1280, 800) {
        open()
        onNodeWithContentDescription("Next chapter").performClick()
        waitFor { shows("book-jump-back") }
        onNodeWithContentDescription("Contents").performClick()
        waitForIdle()
        onNodeWithContentDescription("Close contents").performClick()
        waitFor { !shows("book-toc") }
        onNodeWithTag("book-jump-back").performClick()
        waitFor { !shows("book-jump-back") }
    }
}
