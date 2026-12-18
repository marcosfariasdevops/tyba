package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.EpubDrm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.testEpub
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.library.importBookFile
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** docs/reader.md: opening a book file from Library, and the series page of a book on this device. */
@OptIn(ExperimentalTestApi::class)
class LocalBookUiTest : UiTest() {
    private fun import(lib: TestGraph, bytes: ByteArray = testEpub()) = runBlocking { importBookFile(lib.localBooks, bytes) }

    private fun ComposeUiTest.open(lib: TestGraph, hash: String) {
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute(LOCAL_SOURCE, hash), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute(LOCAL_SOURCE, hash)) }) } }
    }

    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)
    private fun ComposeUiTest.hasNo(m: SemanticsMatcher) = onAllNodes(m).fetchSemanticsNodes().isEmpty()

    @Test fun anImportedBookOpensItsPageWithoutFollowAndWithItsOneEntry() = runComposeUiTest(420, 2000) {
        val lib = testGraph()
        val hash = assertNotNull(import(lib).hash)
        open(lib, hash)
        waitFor(hasText("A Test Book", substring = true))
        assertTrue(hasNo(hasText("Follow", substring = true)))
        assertTrue(hasNo(hasText("Not on this device")))
    }

    @Test fun aMissingCopyShowsNotOnThisDevice() = runComposeUiTest(420, 2000) {
        val lib = testGraph()
        val hash = assertNotNull(import(lib).hash)
        runBlocking { lib.localBooks.removeCopy(hash) }
        open(lib, hash)
        waitFor(hasText("Not on this device"))
        waitFor(hasText("Open a book file") and hasClickAction())
    }

    @Test fun removingFromThisDeviceAsksThenShowsNotOnThisDevice() = runComposeUiTest(420, 2000) {
        val lib = testGraph()
        val hash = assertNotNull(import(lib).hash)
        open(lib, hash)
        waitFor(hasContentDescription("More options"))
        onNode(hasContentDescription("More options")).performClick()
        onNode(hasText("Remove from this device")).performClick()
        waitFor(hasText("Remove the file of", substring = true))
        assertTrue(lib.localBooks.hasCopy(hash), "nothing is deleted before the user confirms")
        onNode(hasText("Remove from this device") and hasClickAction()).performClick()
        waitFor(hasText("Not on this device"))
        assertTrue(!lib.localBooks.hasCopy(hash))
    }

    @Test fun aDrmBookIsRefusedWithItsReasonAndLeavesNothing() {
        val lib = testGraph()
        val result = import(lib, testEpub(drm = EpubDrm.ENCRYPTED))
        assertNull(result.hash)
        assertEquals("This book has DRM, so it cannot be opened", result.message)
    }

    @Test fun importingTheSameBookAgainSaysItIsAlreadyThere() {
        val lib = testGraph()
        import(lib)
        assertEquals("“A Test Book” is already on this device", import(lib).message)
    }

    @Test fun libraryOverflowHasOpenABookFile() = runComposeUiTest(1400, 900) {
        val lib = testGraph()
        setContent { TestHost(lib, shell = testShell(rail = true, large = true)) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        val more = hasContentDescription("More options") and hasAnyAncestor(hasTestTag("library-list-pane"))
        waitFor(more)
        onNode(more).performClick()
        waitFor(hasText("Open a book file"))
    }
}
