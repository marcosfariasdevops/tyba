package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertTrue

/** docs/player.md: Like, Dislike, Save, Download and More by the title; the menu has what the bar has no button for. */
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

    @Test fun theBarHasItsFiveActionsAndNoOther() = runComposeUiTest(1300, 900) {
        player()
        listOf("Like", "Dislike", "Save", "Download", "More options").forEach { onNodeWithContentDescription(it).assertExists() }
        onNodeWithContentDescription("Save to Watch later").assertDoesNotExist()
        listOf("Like", "Dislike", "Save", "Download", "More options").map { onNodeWithContentDescription(it).getBoundsInRoot() }.let { all ->
            all.forEach { assertTrue(it.height >= 48.dp && it.width >= 48.dp, "$it is under the touch target") }
            all.zipWithNext().forEach { (a, b) -> assertTrue(a.right <= b.left, "$a covers $b") }
        }
    }

    @Test fun likeTogglesOnItsOwn() = runComposeUiTest(1300, 900) {
        player()
        onNodeWithContentDescription("Like").performClick()
        waitForIdle()
        onNodeWithContentDescription("Liked").assertExists()
    }

    @Test fun saveOpensThePlaylistPicker() = runComposeUiTest(1300, 900) {
        player()
        onNodeWithContentDescription("Save").performClick()
        waitForIdle()
        onNodeWithText("New playlist").assertExists()
    }

    @Test fun watchLaterTogglesInTheMenu() = runComposeUiTest(700, 900) {
        player()
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        onNodeWithContentDescription("Save to Watch later").assertExists()
    }

    @Test fun onAWidePageTheActionsAreBesideTheTitle() = runComposeUiTest(1300, 900) {
        player()
        val title = onAllNodes(isHeading() and hasText("Tp")).fetchSemanticsNodes().maxBy { it.boundsInRoot.top }.boundsInRoot
        val actions = onNodeWithTag("details-actions").fetchSemanticsNode().boundsInRoot
        assertTrue(actions.left >= title.right && actions.top < title.bottom, "the actions at $actions, expected beside the title at $title")
    }
}
