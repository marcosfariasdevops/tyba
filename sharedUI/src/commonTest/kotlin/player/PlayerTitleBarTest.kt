package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalWindowControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchControls
import kotlin.test.Test
import kotlin.test.assertTrue

/** ADR 0019: the expanded player sits on the chrome under the window buttons, with no rail column; the back arrow sits before the title on the video's bar. */
@OptIn(ExperimentalTestApi::class)
class PlayerTitleBarTest : UiTest() {
    private object Controls : WindowControls {
        override val maximized = false
        override fun minimize() {}
        override fun toggleMaximize() {}
        override fun close() {}

        @Composable override fun DragArea(modifier: Modifier, content: @Composable () -> Unit) {
            Box(modifier) { content() }
        }
    }

    private fun ComposeUiTest.player() {
        val graph = testGraph()
        setContent {
            PlayerTestHost(graph, desktop = true) { ui ->
                CompositionLocalProvider(LocalWindowControls provides Controls) {
                    DisposableEffect(Unit) {
                        ui.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u"))
                        onDispose {}
                    }
                    ExpandedPlayer(ui, titleBar = true, together = WatchControls.None)
                }
            }
        }
        waitForIdle()
    }

    @Test fun theWindowButtonsSitAboveThePanesWithNoWordmark() = runComposeUiTest(1600, 900) {
        player()
        val close = onNodeWithContentDescription("Close").fetchSemanticsNode().boundsInRoot
        val main = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot
        assertTrue(main.top >= close.bottom, "the video's pane starts at ${main.top}, under the window buttons ending at ${close.bottom}")
        onNodeWithText("tyba").assertDoesNotExist()
    }

    @Test fun theBackArrowSitsBeforeTheTitleOnTheVideosBar() = runComposeUiTest(1600, 900) {
        player()
        val back = onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInRoot
        // why: the details under the video repeat the title as a heading; the bar's is the higher one
        val title = onAllNodes(hasText("t") and isHeading()).fetchSemanticsNodes().minBy { it.boundsInRoot.top }.boundsInRoot
        val main = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot
        assertTrue(back.left >= main.left, "back arrow starts at ${back.left}, expected inside the video's pane starting at ${main.left}")
        assertTrue(back.right <= title.left, "back arrow ends at ${back.right}, expected before the title at ${title.left}")
        assertTrue(back.top < title.bottom && title.top < back.bottom, "back arrow and title share a row")
        onNodeWithContentDescription("Collapse player").assertDoesNotExist()
    }

    @Test fun withoutARailThePanesStartAtTheWindowsEdge() = runComposeUiTest(800, 800) {
        player()
        val main = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot
        assertTrue(main.left < 40f, "the video's pane starts at ${main.left}, expected near the window's edge")
    }

    @Test fun theDescriptionArrowShowsBeforeTheDetailLoads() = runComposeUiTest(1600, 900) {
        player()
        onNodeWithTag("details-expand").assertExists()
    }
}
