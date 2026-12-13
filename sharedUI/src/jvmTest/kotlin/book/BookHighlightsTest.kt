package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.localBookFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.testEpub
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookHighlightColor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addBookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.bookHighlightsOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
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
class BookHighlightsTest {
    private fun item(hash: String) = PlayItem(LOCAL_SOURCE, hash, ContentType.BOOK, "Row title", "u")

    /** Opens the book with the chrome hidden, so no bar covers the text the tests press on. */
    private fun SkikoComposeUiTest.openBook(library: Library, hash: String, ready: String, vararg chapters: Pair<String, String>): PlayItem {
        library.localBookFile(hash).toFile().writeBytes(testEpub(chapters = chapters.toList()))
        runBlocking { library.set(TapZonesSeenPref, true) }
        val book = item(hash)
        lateinit var ui: PlayerUi
        setContent {
            TestHost(library) {
                ui = LocalPlayerUi.current
                CompositionLocalProvider(LocalBookMeasureDispatcher provides UnconfinedTestDispatcher()) { BookReaderScreen(ui) }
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

    private fun SkikoComposeUiTest.labelsOf(text: String): List<String> = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().first().config[SemanticsActions.CustomActions].map { it.label }

    private fun SkikoComposeUiTest.act(text: String, label: String) {
        val action = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().first().config[SemanticsActions.CustomActions].first { it.label == label }
        runOnIdle { action.action() }
        waitForIdle()
    }

    private fun SkikoComposeUiTest.pointIn(text: String, dx: Float = 4f, dy: Float = 4f): Offset {
        val bounds = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().first().boundsInRoot
        return Offset(bounds.left + dx, bounds.top + dy)
    }

    private fun SkikoComposeUiTest.saveWith(color: String, menu: String = "Highlight") {
        onNodeWithText(menu).performClick()
        waitForIdle()
        onNodeWithText(color).performClick()
        waitForIdle()
    }

    private fun SkikoComposeUiTest.stored(library: Library, book: PlayItem, expected: Int): List<BookHighlight> {
        // why: the write runs on the library's own IO scope, so the row lands after the test clock has idled
        waitUntil(timeoutMillis = 10_000) { runBlocking { library.bookHighlightsOf(book).first() }.size == expected }
        return runBlocking { library.bookHighlightsOf(book).first() }
    }

    @Test fun aHighlightAddedFromTheSelectionActionsIsStoredEvenThoughTheActionsLeaveTheScreen() = runDesktopComposeUiTest(400, 800) {
        val library = testLibrary()
        val book = openBook(library, "hl1", "P001", "c1.xhtml" to paragraphs(20))
        act("P001", SELECT)
        saveWith("Yellow")
        val rows = stored(library, book, 1)
        assertEquals(BookHighlightColor.YELLOW, rows.single().color)
        assertTrue(rows.single().quote.startsWith("P001"))
    }

    @Test fun tappingASavedHighlightRecolorsItAndThenRemovesIt() = runDesktopComposeUiTest(400, 800) {
        val library = testLibrary()
        val book = openBook(library, "hl2", "P001", "c1.xhtml" to paragraphs(20))
        runBlocking { library.addBookHighlight(book, 0, 20, "P001 lorem ipsum dol", BookHighlightColor.YELLOW) }
        onRoot().performMouseInput { click(pointIn("P001")) }
        waitForIdle()
        saveWith("Green", menu = "Change color")
        waitUntil(timeoutMillis = 10_000) { runBlocking { library.bookHighlightsOf(book).first() }.singleOrNull()?.color == BookHighlightColor.GREEN }
        onRoot().performMouseInput { click(pointIn("P001")) }
        waitForIdle()
        onNodeWithText("Remove highlight").performClick()
        stored(library, book, 0)
    }

    @Test fun aMouseDragIntoALaterParagraphSelectsTheTextUnderThePointer() = runDesktopComposeUiTest(400, 800) {
        val library = testLibrary()
        val book = openBook(library, "hl3", "P001", "c1.xhtml" to paragraphs(20))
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
        val quote = stored(library, book, 1).single().quote
        assertTrue(quote.startsWith("P001") && "P002" in quote && "P003" in quote, "the range runs from the first paragraph into the third: $quote")
    }

    @Test fun aParagraphSplitOverPagesOffersOnlyTheTextOfThePageAndExtendsOnlyWithAnAnchor() = runDesktopComposeUiTest(400, 300) {
        val library = testLibrary()
        val words = (1..300).joinToString(" ") { "w${it.toString().padStart(3, '0')}" }
        val book = openBook(library, "hl4", "w001", "c1.xhtml" to "<p>$words</p>")
        assertEquals(listOf(SELECT), labelsOf("w001"), "extending needs an anchor first")
        act("w001", SELECT)
        assertEquals(listOf(SELECT, EXTEND), labelsOf("w001"))
        saveWith("Pink")
        val row = stored(library, book, 1).single()
        assertTrue("w300" !in row.quote, "the other page's text is not in the selection: ${row.quote}")
        assertTrue(row.endOffset < words.length, "the range ends where the page ends")
    }

    @Test fun aTapOnALinkStillFollowsItButWithASelectionItExtendsTheSelectionInstead() = runDesktopComposeUiTest(400, 800) {
        val library = testLibrary()
        val book = openBook(
            library,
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
        assertEquals(0, stored(library, book, 1).single().startOffset)
    }

    @Test fun aTapOnALinkWithoutASelectionFollowsIt() = runDesktopComposeUiTest(400, 800) {
        val library = testLibrary()
        openBook(
            library,
            "hl6",
            "go on",
            "c1.xhtml" to "<p><a href=\"c2.xhtml\">go on please</a></p>",
            "c2.xhtml" to "<p>Second chapter text</p>",
        )
        onRoot().performMouseInput { click(pointIn("go on")) }
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Second chapter text", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }
}
