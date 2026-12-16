package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchControls
import kotlin.test.Test

/** docs/ui.md: under the title, Watch later is a toggle of its own and Save opens the playlist picker straight away. */
@OptIn(ExperimentalTestApi::class)
class PlayerActionBarTest : UiTest() {
    private fun ComposeUiTest.player() {
        val graph = testGraph()
        setContent {
            PlayerTestHost(graph, desktop = true) { ui ->
                DisposableEffect(Unit) {
                    ui.controller.open(PlayItem(RSS_SOURCE, "p", ContentType.VIDEO, "Tp", "https://x/p.mp4"))
                    ui.platform.engine.pause()
                    onDispose {}
                }
                ExpandedPlayer(ui, titleBar = false, together = WatchControls.None)
            }
        }
        waitForIdle()
    }

    @Test fun watchLaterTogglesOnItsOwn() = runComposeUiTest(1300, 900) {
        player()
        onNodeWithContentDescription("Save to Watch later").performClick()
        waitForIdle()
        onNodeWithContentDescription("Remove from Watch later").assertExists()
        onNodeWithText("New playlist").assertDoesNotExist()
    }

    @Test fun saveOpensThePlaylistPicker() = runComposeUiTest(1300, 900) {
        player()
        onAllNodes(hasText("Save") and hasClickAction()).onFirst().performClick()
        waitForIdle()
        onNodeWithText("New playlist").assertExists()
    }

    @Test fun watchLaterLeavesTheBarBelowExpandedWidthButStaysInTheMenu() = runComposeUiTest(700, 900) {
        player()
        onNodeWithContentDescription("Save to Watch later").assertDoesNotExist()
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        onNodeWithContentDescription("Save to Watch later").assertExists()
    }

    @Test fun watchLaterIsInTheBarAtExpandedWidthAndInTheMenuToo() = runComposeUiTest(1300, 900) {
        player()
        onAllNodesWithContentDescription("Save to Watch later").assertCountEquals(1)
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        // why: the bar's own button and the menu's quick action
        onAllNodesWithContentDescription("Save to Watch later").assertCountEquals(2)
    }
}
