package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test

/** ADR 0051, 0059: the side pane's own width decides, one pane under medium-expanded and two from expanded, with the panes and handle tagged. */
@OptIn(ExperimentalTestApi::class)
class SidePaneTest {
    private fun androidx.compose.ui.test.ComposeUiTest.host(width: Int) = setContent {
        Box(Modifier.fillMaxSize()) {
            SidePane(
                width.dp,
                "t",
                "t-side-pane",
                fallback = { Text("one", Modifier.testTag("t-fallback")) },
                main = { Text("main") },
                side = { Text("side") },
            )
        }
    }

    @Test fun belowExpandedThereIsOnePane() = runDesktopComposeUiTest(800, 800) {
        host(700)
        onNodeWithTag("t-fallback").assertExists()
        onNodeWithTag("t-main-pane").assertDoesNotExist()
        onNodeWithTag("t-side-pane").assertDoesNotExist()
    }

    @Test fun fromExpandedTheSidePaneIsBesideTheMainPane() = runDesktopComposeUiTest(1200, 800) {
        host(1200)
        onNodeWithTag("t-main-pane").assertExists()
        onNodeWithTag("t-side-pane").assertExists()
        onNodeWithTag("t-pane-handle").assertExists()
        onNodeWithTag("t-fallback").assertDoesNotExist()
    }
}
