package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The player page is Material's supporting-pane layout: the video and its details are the main pane, the side panel the supporting one. */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class PlayerPanesTest {
    private lateinit var ui: PlayerUi
    private var systemBack: () -> Unit = {}

    /** The expanded player as the App hosts it: its own Back collapses the player, and a system back event drives both. */
    private fun SkikoComposeUiTest.player() {
        val library = testLibrary()
        setContent {
            TestHost(library, desktop = true) {
                ui = LocalPlayerUi.current
                val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
                val input = remember { DirectNavigationEventInput() }
                DisposableEffect(dispatcher) {
                    dispatcher?.addInput(input)
                    onDispose { dispatcher?.removeInput(input) }
                }
                systemBack = { input.backCompleted() }
                LaunchedEffect(Unit) {
                    ui.controller.open(PlayItem(RSS_SOURCE, "p", ContentType.VIDEO, "Tp", "https://x/p.mp4"))
                    ui.platform.engine.pause()
                    ui.expanded = true
                }
                BackHandler(enabled = true) { ui.expanded = false }
                ExpandedPlayer(ui, titleBar = false)
            }
        }
        waitForIdle()
    }

    private fun SkikoComposeUiTest.panelButton(open: Boolean) =
        onNodeWithContentDescription(if (open) "Hide panel" else "Show panel")

    @Test fun onAOnePaneWindowThePanelIsASheetThatBackClosesBeforeThePlayer() = runDesktopComposeUiTest(400, 800) {
        player()
        onNodeWithTag("player-main-pane").assertExists()
        onNodeWithTag("player-panel").assertDoesNotExist()
        panelButton(open = false).performClick()
        waitForIdle()
        onNodeWithTag("player-panel").assertExists()
        onNodeWithTag("player-panel-sheet-handle", useUnmergedTree = true).assertExists()
        onNodeWithTag("player-pane-handle").assertIsNotDisplayed()
        runOnIdle { systemBack() }
        waitForIdle()
        onNodeWithTag("player-panel").assertDoesNotExist()
        assertTrue(ui.expanded, "the first Back closes the sheet and leaves the player open")
        runOnIdle { systemBack() }
        waitForIdle()
        assertFalse(ui.expanded)
    }

    @Test fun onATwoPaneWindowThePanelSitsBesideTheVideoWithADragHandle() = runDesktopComposeUiTest(1300, 900) {
        player()
        val main = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot
        val panel = onNodeWithTag("player-panel").fetchSemanticsNode().boundsInRoot
        assertTrue(panel.left >= main.right, "panel at ${panel.left}, expected right of the video's pane ending at ${main.right}")
        onNodeWithTag("player-pane-handle").assertExists()
        onNodeWithTag("player-panel-sheet-handle", useUnmergedTree = true).assertDoesNotExist()
        panelButton(open = true).performClick()
        waitForIdle()
        onNodeWithTag("player-panel").assertDoesNotExist()
        panelButton(open = false).performClick()
        waitForIdle()
        onNodeWithTag("player-panel").assertExists()
    }

    @Test fun theaterHidesThePanelAndLeavingItBringsItBack() = runDesktopComposeUiTest(1300, 900) {
        player()
        onNodeWithTag("player-panel").assertExists()
        // Theater is a switch in the options menu (ADR 0056), which stays open after a switch flips
        fun theater() {
            if (onAllNodesWithText("Theater").fetchSemanticsNodes().isEmpty()) onNodeWithContentDescription("Settings").performClick()
            waitForIdle()
            onNodeWithText("Theater").performClick()
            waitForIdle()
        }
        theater()
        onNodeWithTag("player-panel").assertDoesNotExist()
        onNodeWithTag("player-pane-handle").assertIsNotDisplayed()
        theater()
        onNodeWithTag("player-panel").assertExists()
    }
}
