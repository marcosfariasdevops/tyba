package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.core.library.set
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class LibraryPanesTest {
    private fun androidx.compose.ui.test.ComposeUiTest.sections(wide: Boolean) {
        val library = testLibrary()
        runBlocking { library.set(StartSectionPref, LibrarySection.UPDATES) }
        setContent { TestHost(library, shell = testShell(rail = wide, large = wide)) { LibraryScreen(library, onPlay = {}) } }
        waitForIdle()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.back() = onNode(hasContentDescription("Back")).performClick()

    @Test fun onAOnePaneWindowLibraryOpensOnItsSectionWithTheListOneBackAway() = runDesktopComposeUiTest(400, 800) {
        sections(wide = false)
        onNodeWithTag("library-detail-pane").assertExists()
        onNodeWithTag("library-list-pane").assertDoesNotExist()
        back()
        waitForIdle()
        onNodeWithTag("library-list-pane").assertExists()
        onNodeWithTag("library-detail-pane").assertDoesNotExist()
        onNode(hasText("Downloads")).performClick()
        waitForIdle()
        onNodeWithTag("library-detail-pane").assertExists()
        onNodeWithTag("library-list-pane").assertDoesNotExist()
        back()
        waitForIdle()
        onNodeWithTag("library-list-pane").assertExists()
    }

    @Test fun onATwoPaneWindowTheSectionsAndTheChosenSectionShowSideBySide() = runDesktopComposeUiTest(1300, 900) {
        sections(wide = true)
        onNodeWithTag("library-list-pane").assertExists()
        onNodeWithTag("library-detail-pane").assertExists()
        onNodeWithTag("library-pane-handle").assertExists()
        onNode(hasContentDescription("Back")).assertDoesNotExist()
        onNode(hasText("Downloads")).performClick()
        waitForIdle()
        onNodeWithTag("library-list-pane").assertExists()
        onNodeWithTag("library-detail-pane").assertExists()
    }
}
