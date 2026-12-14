package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.library.StartSectionPref
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class LibraryPanesTest {
    private fun androidx.compose.ui.test.ComposeUiTest.sections(wide: Boolean) {
        val library = testLibrary()
        runBlocking { library.prefs.set(StartSectionPref, LibrarySection.UPDATES) }
        setContent { TestHost(library, shell = testShell(rail = wide, large = wide)) { LibraryScreen(library, onPlay = {}) } }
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
        onNode(hasText("Downloads")).performScrollTo().performClick()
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

    private fun androidx.compose.ui.test.ComposeUiTest.queue(wide: Boolean) {
        val library = testLibrary()
        runBlocking { library.prefs.set(StartSectionPref, LibrarySection.QUEUE) }
        setContent {
            TestHost(library, shell = testShell(rail = wide, large = wide)) {
                val ui = LocalPlayerUi.current
                androidx.compose.runtime.DisposableEffect(Unit) {
                    ui.controller.open(PlayItem(RSS_SOURCE, "q", ContentType.VIDEO, "Queued now", "https://x/q.mp4"))
                    ui.platform.engine.pause()
                    onDispose {}
                }
                LibraryScreen(library, onPlay = {})
            }
        }
        waitForIdle()
    }

    @Test fun onAOnePaneWindowNowPlayingIsARowInTheQueue() = runDesktopComposeUiTest(400, 800) {
        queue(wide = false)
        onNodeWithTag("queue-now-playing-pane").assertDoesNotExist()
        onNode(hasContentDescription("Queued now", substring = true)).assertExists()
    }

    @Test fun onAWideWindowNowPlayingIsASupportingPaneBesideTheQueue() = runDesktopComposeUiTest(1600, 900) {
        queue(wide = true)
        onNodeWithTag("queue-main-pane").assertExists()
        onNodeWithTag("queue-now-playing-pane").assertExists()
        onNodeWithTag("queue-pane-handle").assertExists()
        onNode(hasContentDescription("Queued now", substring = true)).assertExists()
    }

    @Test fun onATwoPaneWindowTooNarrowForThreeColumnsNowPlayingStaysARow() = runDesktopComposeUiTest(1000, 800) {
        queue(wide = true)
        onNodeWithTag("queue-now-playing-pane").assertDoesNotExist()
        onNode(hasContentDescription("Queued now", substring = true)).assertExists()
    }
}
