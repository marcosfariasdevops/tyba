package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ShortcutsDialogTest {
    @Test fun listsAppAndPlayerShortcutsAndLeavesWithClose() = runDesktopComposeUiTest(1000, 900) {
        var open by mutableStateOf(true)
        setContent { TestHost(testGraph(), desktop = true) { if (open) ShortcutsDialog { open = false } } }
        waitForIdle()
        onNodeWithText("Keyboard shortcuts").assertExists()
        onNodeWithText("Quit").assertExists()
        onNodeWithText("Play or pause").assertExists()
        onNodeWithText("Close").performClick()
        waitForIdle()
        onNodeWithText("Keyboard shortcuts").assertDoesNotExist()
    }
}
