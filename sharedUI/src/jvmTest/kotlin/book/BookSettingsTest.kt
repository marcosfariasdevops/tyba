package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextSizePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTheme
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookThemePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.TocEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.localBookFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.testEpub
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedui.ReaderDefaultsSettings
import io.gitlab.marcosfariasdev.tyba.sharedui.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class BookSettingsTest {
    private val inWork = PlayItem("s", "e1", ContentType.BOOK, "Entry 1", "u", entry = EntryRef("w", "Work"))
    private val loose = PlayItem("s", "e2", ContentType.BOOK, "Entry", "u")

    private fun ComposeUiTest.pickLargeSize() {
        onNodeWithTag("book-size").performSemanticsAction(SemanticsActions.SetProgress) { it(20f) }
    }

    @Test fun aChangeInTheSheetIsSavedForTheWorkAndUseDefaultsDropsIt() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { BookSettingsSheet(library, inWork, {}) {} } }
        onNodeWithTag("book-use-defaults").assertIsNotEnabled()
        pickLargeSize()
        waitUntil { runBlocking { library.pref(workReaderPref(BookTextSizePref, "s", "w")).first() } == 20 }
        assertEquals(18, runBlocking { library.pref(BookTextSizePref).first() }, "the default is untouched")
        assertNull(runBlocking { library.pref(workReaderPref(BookTextSizePref, "s", "other")).first() }, "another work keeps the default")

        onNodeWithTag("book-font-LITERATA").performClick()
        waitUntil { runBlocking { library.pref(workReaderPref(BookFontPref, "s", "w")).first() } == BookFont.LITERATA }

        onNodeWithTag("book-tab-LAYOUT").performClick()
        onNodeWithText("Two").performClick()
        waitUntil { runBlocking { library.pref(workReaderPref(BookPagesPerScreenPref, "s", "w")).first() } == PagesPerScreen.TWO }

        onNodeWithTag("book-tab-READING").performClick()
        onNodeWithTag("book-theme-SEPIA").performClick()
        waitUntil { runBlocking { library.pref(workReaderPref(BookThemePref, "s", "w")).first() } == BookTheme.SEPIA }

        onNodeWithTag("book-use-defaults").performScrollTo().assertIsEnabled().performClick()
        // why: resetWorkReader deletes every per-work key on the IO dispatcher
        waitUntil(timeoutMillis = 5_000) { runBlocking { library.pref(workReaderPref(BookTextSizePref, "s", "w")).first() } == null }
        assertNull(runBlocking { library.pref(workReaderPref(BookFontPref, "s", "w")).first() })
    }

    @Test fun aBookOutsideAWorkChangesTheDefault() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { BookSettingsSheet(library, loose, {}) {} } }
        pickLargeSize()
        waitUntil { runBlocking { library.pref(BookTextSizePref).first() } == 20 }
    }

    @Test fun settingsReaderBooksChangesTheDefault() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { Column(Modifier.verticalScroll(rememberScrollState())) { ReaderDefaultsSettings(library, SettingsSection.READER_BOOKS) } } }
        onNodeWithText("Theme").performClick()
        onNodeWithText("Dark").performClick()
        waitUntil { runBlocking { library.pref(BookThemePref).first() } == BookTheme.DARK }
    }

    @Test fun theEntryBeingReadIsTheLastOneThatStartsBeforeIt() {
        val toc = listOf(TocEntry("One", 0), TocEntry("Two", 1), TocEntry("Two b", 1, block = 4, depth = 1))
        assertEquals(-1, currentTocEntry(emptyList(), BookPosition(0, 0)))
        assertEquals(0, currentTocEntry(toc, BookPosition(0, 9)))
        assertEquals(1, currentTocEntry(toc, BookPosition(1, 3)))
        assertEquals(2, currentTocEntry(toc, BookPosition(1, 4)))
    }

    @Test fun aTapInTheContentsOpensThatChapter() = runDesktopComposeUiTest(400, 800) {
        val library = testLibrary()
        library.localBookFile("t1").toFile().writeBytes(testEpub(chapters = listOf("c1.xhtml" to "<h1>First</h1><p>Opening words</p>", "c2.xhtml" to "<h1>Second</h1><p>Later words</p>")))
        mountReader(library, PlayItem(LOCAL_SOURCE, "t1", ContentType.BOOK, "Book", "u"))
        // why: the book opens on the IO dispatcher, so the text arrives on a real thread, not on the test clock
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("Opening words").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Contents").performClick()
        waitForIdle()
        onNodeWithText("Second").performClick()
        waitForIdle()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Later words").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun SkikoComposeUiTest.mountReader(library: Library, item: PlayItem) {
        // why: the overlay of the tap zones would cover the first book a device opens
        runBlocking { library.set(TapZonesSeenPref, true) }
        setContent {
            TestHost(library) {
                val ui = LocalPlayerUi.current
                ui.readingBook = item
                CompositionLocalProvider(LocalBookMeasureDispatcher provides UnconfinedTestDispatcher()) { BookReaderScreen(ui) }
            }
        }
        waitForIdle()
    }
}
