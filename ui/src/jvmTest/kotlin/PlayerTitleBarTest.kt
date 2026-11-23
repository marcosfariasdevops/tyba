package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import kotlin.test.Test
import kotlin.test.assertTrue

/** ADR 0057: the expanded player keeps the Feed's frame, window buttons above, a back arrow in a column as wide as the rail. */
@OptIn(ExperimentalTestApi::class)
class PlayerTitleBarTest {
    private object Controls : WindowControls {
        override val maximized = false
        override fun minimize() {}
        override fun toggleMaximize() {}
        override fun close() {}
        @Composable override fun DragArea(modifier: Modifier, content: @Composable () -> Unit) { Box(modifier) { content() } }
    }

    private fun SkikoComposeUiTest.player(railWidth: Dp = 0.dp) {
        val library = testLibrary()
        setContent {
            TestHost(library, desktop = true) {
                val ui = LocalPlayerUi.current
                CompositionLocalProvider(LocalWindowControls provides Controls) {
                    LaunchedEffect(Unit) { ui.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u")) }
                    ExpandedPlayer(ui, titleBar = true, railWidth = railWidth)
                }
            }
        }
        waitForIdle()
    }

    @Test fun theWindowButtonsSitAboveThePanesWithNoWordmark() = runDesktopComposeUiTest(1600, 900) {
        player(railWidth = 200.dp)
        val close = onNodeWithContentDescription("Close").fetchSemanticsNode().boundsInRoot
        val main = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot
        assertTrue(main.top >= close.bottom, "the video's pane starts at ${main.top}, under the window buttons ending at ${close.bottom}")
        onNodeWithText("tyba").assertDoesNotExist()
    }

    @Test fun withARailTheBackArrowSitsInAColumnAsWideAsTheRail() = runDesktopComposeUiTest(1600, 900) {
        player(railWidth = 200.dp)
        val back = onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInRoot
        val main = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot
        assertTrue(back.right <= 200f, "back arrow ends at ${back.right}, expected inside the 200dp rail column")
        assertTrue(main.left >= 200f, "the video's pane starts at ${main.left}, expected where the content card starts (200)")
    }

    @Test fun withoutARailTheBackArrowSitsAboveTheVideo() = runDesktopComposeUiTest(800, 800) {
        player()
        val back = onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInRoot
        val main = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot
        assertTrue(main.top >= back.bottom, "the video's pane starts at ${main.top}, under the back arrow ending at ${back.bottom}")
        onNodeWithContentDescription("Collapse player").assertDoesNotExist()
    }
}
