package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PlayerTitleBarTest {
    private object Controls : WindowControls {
        override val maximized = false
        override fun minimize() {}
        override fun toggleMaximize() {}
        override fun close() {}
        @Composable override fun DragArea(modifier: Modifier, content: @Composable () -> Unit) { Box(modifier) { content() } }
    }

    private fun SkikoComposeUiTest.player() {
        val library = testLibrary()
        setContent {
            TestHost(library, desktop = true) {
                val ui = LocalPlayerUi.current
                CompositionLocalProvider(LocalWindowControls provides Controls) {
                    LaunchedEffect(Unit) { ui.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u")) }
                    ExpandedPlayer(ui, titleBar = true)
                }
            }
        }
        waitForIdle()
    }

    @Test fun wideWindowPutsTheWindowButtonsOverTheSidePanel() = runDesktopComposeUiTest(1600, 900) {
        player()
        val close = onNodeWithContentDescription("Close").fetchSemanticsNode().boundsInRoot
        // why: the side panel is the supporting pane at its preferred width (360dp); the video's pane holds the rest
        assertTrue(close.left >= 1600 - Sizes.sidePanel.value, "close button at ${close.left}, expected over the side panel")
    }

    @Test fun onePaneWindowShowsTheTitleBarOnlyAtTheTopEdge() = runDesktopComposeUiTest(800, 800) {
        player()
        onNodeWithContentDescription("Close").assertDoesNotExist()
        onRoot().performMouseInput { moveTo(Offset(400f, 2f)) }
        waitForIdle()
        onNodeWithContentDescription("Close").assertExists()
        onRoot().performMouseInput { moveTo(Offset(400f, 500f)) }
        mainClock.advanceTimeBy(1500)
        waitForIdle()
        onNodeWithContentDescription("Close").assertDoesNotExist()
    }
}
