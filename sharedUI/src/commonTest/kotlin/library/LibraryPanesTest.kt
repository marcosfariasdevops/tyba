package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StartSectionPref
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class LibraryPanesTest : UiTest() {
    private fun androidx.compose.ui.test.ComposeUiTest.sections(wide: Boolean) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(StartSectionPref, LibrarySection.UPDATES) }
        setContent { TestHost(graph, shell = testShell(rail = wide, large = wide)) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.back() = onNode(hasContentDescription("Back")).performClick()

    @Test fun onAOnePaneWindowLibraryOpensOnItsSectionWithTheListOneBackAway() = runComposeUiTest(400, 800) {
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

    @Test fun onATwoPaneWindowTheSectionsAndTheChosenSectionShowSideBySide() = runComposeUiTest(1300, 900) {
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
        val graph = testGraph()
        runBlocking { graph.prefs.set(StartSectionPref, LibrarySection.QUEUE) }
        setContent {
            PlayerTestHost(graph, shell = testShell(rail = wide, large = wide)) { ui ->
                androidx.compose.runtime.DisposableEffect(Unit) {
                    ui.controller.open(PlayItem(RSS_SOURCE, "q", ContentType.VIDEO, "Queued now", "https://x/q.mp4"))
                    ui.platform.engine.pause()
                    onDispose {}
                }
                LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {})
            }
        }
        waitForIdle()
    }

    @Test fun onAOnePaneWindowNowPlayingIsARowInTheQueue() = runComposeUiTest(400, 800) {
        queue(wide = false)
        onNodeWithTag("queue-now-playing-pane").assertDoesNotExist()
        onNode(hasContentDescription("Queued now", substring = true)).assertExists()
    }

    @Test fun onAWideWindowNowPlayingIsASupportingPaneBesideTheQueue() = runComposeUiTest(1600, 900) {
        queue(wide = true)
        onNodeWithTag("queue-main-pane").assertExists()
        onNodeWithTag("queue-now-playing-pane").assertExists()
        onNodeWithTag("queue-pane-handle").assertExists()
        onNode(hasContentDescription("Queued now", substring = true)).assertExists()
    }

    @Test fun onATwoPaneWindowTooNarrowForThreeColumnsNowPlayingStaysARow() = runComposeUiTest(1000, 800) {
        queue(wide = true)
        onNodeWithTag("queue-now-playing-pane").assertDoesNotExist()
        onNode(hasContentDescription("Queued now", substring = true)).assertExists()
    }
}
