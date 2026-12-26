package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.testEpub
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlightColor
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
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SELECT = "Select paragraph"

private const val EXTEND = "Extend selection here"

private fun paragraphs(count: Int): String = (1..count).joinToString("") { n ->
    "<p>P${n.toString().padStart(3, '0')} " + "lorem ipsum dolor sit amet ".repeat(8) + "</p>"
}

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class BookHighlightsTest : UiTest() {
    private fun item(hash: String) = PlayItem(LOCAL_SOURCE, hash, ContentType.BOOK, "Row title", "u")

    /** Opens the book with the chrome hidden, so no bar covers the text the tests press on. */
    private fun ComposeUiTest.openBook(graph: TestGraph, hash: String, ready: String, vararg chapters: Pair<String, String>): PlayItem {
        graph.localBooks.file(hash).toFile().writeBytes(testEpub(chapters = chapters.toList()))
        runBlocking { graph.prefs.setAndShow(TapZonesSeenPref, true) }
        val book = item(hash)
        lateinit var ui: PlayerUi
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                CompositionLocalProvider(LocalBookMeasureDispatcher provides UnconfinedTestDispatcher()) { BookReaderScreen(ui, WatchControls.None) }
            }
        }
        waitForIdle()
        runOnIdle { ui.readingBook = book }
        // why: the book opens on the IO dispatcher, so the text arrives on a real thread, not on the test clock
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithText(ready, substring = true).fetchSemanticsNodes().isNotEmpty() }
        onRoot().performKeyInput { pressKey(Key.M) }
        waitForIdle()
        return book
    }

    private fun ComposeUiTest.labelsOf(text: String): List<String> = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().first().config[SemanticsActions.CustomActions].map { it.label }

    private fun ComposeUiTest.act(text: String, label: String) {
        val action = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().first().config[SemanticsActions.CustomActions].first { it.label == label }
        runOnIdle { action.action() }
        waitForIdle()
    }

    private fun ComposeUiTest.pointIn(text: String, dx: Float = 4f, dy: Float = 4f): Offset {
        val bounds = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().first().boundsInRoot
        return Offset(bounds.left + dx, bounds.top + dy)
    }

    private fun ComposeUiTest.saveWith(color: String, menu: String = "Highlight") {
        onNodeWithText(menu).performClick()
        waitForIdle()
        onNodeWithText(color).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.stored(graph: TestGraph, book: PlayItem, expected: Int): List<BookHighlight> {
        // why: the write runs on the library's own IO scope, so the row lands after the test clock has idled
        waitUntil(timeoutMillis = 10_000) { runBlocking { graph.bookmarkRepository.highlightsOf(book).first() }.size == expected }
        return runBlocking { graph.bookmarkRepository.highlightsOf(book).first() }
    }

    @Test fun aHighlightAddedFromTheSelectionActionsIsStoredEvenThoughTheActionsLeaveTheScreen() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        val book = openBook(graph, "hl1", "P001", "c1.xhtml" to paragraphs(20))
        act("P001", SELECT)
        saveWith("Yellow")
        val rows = stored(graph, book, 1)
        assertEquals(BookHighlightColor.YELLOW, rows.single().color)
        assertTrue(rows.single().quote.startsWith("P001"))
    }

    @Test fun tappingASavedHighlightRecolorsItAndThenRemovesIt() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        val book = openBook(graph, "hl2", "P001", "c1.xhtml" to paragraphs(20))
        runBlocking { graph.bookmarkRepository.addHighlight(book, 0, 20, "P001 lorem ipsum dol", BookHighlightColor.YELLOW) }
        onRoot().performMouseInput { click(pointIn("P001")) }
        waitForIdle()
        saveWith("Green", menu = "Change color")
        waitUntil(timeoutMillis = 10_000) { runBlocking { graph.bookmarkRepository.highlightsOf(book).first() }.singleOrNull()?.color == BookHighlightColor.GREEN }
        onRoot().performMouseInput { click(pointIn("P001")) }
        waitForIdle()
        onNodeWithText("Remove highlight").performClick()
        stored(graph, book, 0)
    }

    @Test fun aMouseDragIntoALaterParagraphSelectsTheTextUnderThePointer() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        val book = openBook(graph, "hl3", "P001", "c1.xhtml" to paragraphs(20))
        val from = pointIn("P001")
        val to = pointIn("P003", dx = 120f)
        onRoot().performMouseInput {
            moveTo(from)
            press()
            // why: a real drag passes through the paragraph between the two, so the pointer moves in steps and not in one jump
            for (step in 1..8) moveTo(Offset(from.x + (to.x - from.x) * step / 8, from.y + (to.y - from.y) * step / 8))
            release()
        }
        waitForIdle()
        saveWith("Blue")
        val quote = stored(graph, book, 1).single().quote
        assertTrue(quote.startsWith("P001") && "P002" in quote && "P003" in quote, "the range runs from the first paragraph into the third: $quote")
    }

    @Test fun aParagraphSplitOverPagesOffersOnlyTheTextOfThePageAndExtendsOnlyWithAnAnchor() = runComposeUiTest(400, 300) {
        val graph = testGraph()
        val words = (1..300).joinToString(" ") { "w${it.toString().padStart(3, '0')}" }
        val book = openBook(graph, "hl4", "w001", "c1.xhtml" to "<p>$words</p>")
        assertEquals(listOf(SELECT), labelsOf("w001"), "extending needs an anchor first")
        act("w001", SELECT)
        assertEquals(listOf(SELECT, EXTEND), labelsOf("w001"))
        saveWith("Pink")
        val row = stored(graph, book, 1).single()
        assertTrue("w300" !in row.quote, "the other page's text is not in the selection: ${row.quote}")
        assertTrue(row.endOffset < words.length, "the range ends where the page ends")
    }

    @Test fun aTapOnALinkStillFollowsItButWithASelectionItExtendsTheSelectionInstead() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        val book = openBook(
            graph,
            "hl5",
            "go on",
            "c1.xhtml" to "<p><a href=\"c2.xhtml\">go on please</a></p><p>Beta paragraph here</p>",
            "c2.xhtml" to "<p>Second chapter text</p>",
        )
        act("Beta paragraph", SELECT)
        onRoot().performMouseInput { click(pointIn("go on")) }
        waitForIdle()
        assertTrue(onAllNodesWithText("Second chapter text", substring = true).fetchSemanticsNodes().isEmpty(), "the tap extended the selection, not the link")
        saveWith("Yellow")
        assertEquals(0, stored(graph, book, 1).single().startOffset)
    }

    @Test fun aTapOnALinkWithoutASelectionFollowsIt() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        openBook(
            graph,
            "hl6",
            "go on",
            "c1.xhtml" to "<p><a href=\"c2.xhtml\">go on please</a></p>",
            "c2.xhtml" to "<p>Second chapter text</p>",
        )
        onRoot().performMouseInput { click(pointIn("go on")) }
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Second chapter text", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }
}
