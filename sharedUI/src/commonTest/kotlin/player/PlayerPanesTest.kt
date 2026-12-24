package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerPanelWidthPref
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The player page is Material's supporting-pane layout: the video and its details are the main pane, the side panel the supporting one. */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class PlayerPanesTest : UiTest() {
    private lateinit var ui: PlayerUi
    private var systemBack: () -> Unit = {}

    /** The expanded player as the App hosts it: its own Back collapses the player, and a system back event drives both. */
    private fun ComposeUiTest.player(queued: List<PlayItem> = emptyList()) {
        val graph = testGraph()
        runBlocking { queued.forEach { graph.queueRepository.enqueue(it) } }
        setContent {
            PlayerTestHost(graph, desktop = true) { player ->
                ui = player
                val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
                val input = remember { DirectNavigationEventInput() }
                DisposableEffect(dispatcher) {
                    dispatcher?.addInput(input)
                    onDispose { dispatcher?.removeInput(input) }
                }
                systemBack = { input.backCompleted() }
                DisposableEffect(Unit) {
                    ui.controller.open(PlayItem(RSS_SOURCE, "p", ContentType.VIDEO, "Tp", "https://x/p.mp4"))
                    ui.platform.engine.pause()
                    ui.expanded = true
                    onDispose {}
                }
                BackHandler(enabled = true) { ui.expanded = false }
                ExpandedPlayer(ui, titleBar = false, together = WatchControls.None)
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.resizablePlayer(widthState: () -> Int, heightDp: Int = 900, panelWidthIndex: Int = 1): TestGraph {
        val graph = testGraph()
        runBlocking { graph.prefs.set(PlayerPanelWidthPref, panelWidthIndex) }
        setContent {
            val baseWindow = LocalWindowInfo.current
            val density = LocalDensity.current.density
            val w = widthState()
            val resizedWindow = remember(baseWindow, w, heightDp, density) {
                object : WindowInfo by baseWindow {
                    override val containerSize: IntSize = IntSize((w * density).roundToInt(), (heightDp * density).roundToInt())
                    override val containerDpSize: DpSize = DpSize(w.dp, heightDp.dp)
                }
            }
            CompositionLocalProvider(LocalWindowInfo provides resizedWindow) {
                Box(Modifier.width(w.dp).height(heightDp.dp)) {
                    PlayerTestHost(graph, desktop = true) { player ->
                        ui = player
                        DisposableEffect(Unit) {
                            ui.controller.open(PlayItem(RSS_SOURCE, "p", ContentType.VIDEO, "Tp", "https://x/p.mp4"))
                            ui.platform.engine.pause()
                            ui.expanded = true
                            onDispose {}
                        }
                        ExpandedPlayer(ui, titleBar = false, together = WatchControls.None)
                    }
                }
            }
        }
        waitForIdle()
        return graph
    }

    private fun ComposeUiTest.panelButton(open: Boolean) = onNodeWithContentDescription(if (open) "Hide panel" else "Show panel")

    @Test fun onAOnePaneWindowThePanelIsASheetThatBackClosesBeforeThePlayer() = runComposeUiTest(400, 800) {
        player()
        onNodeWithTag("player-main-pane").assertExists()
        onNodeWithTag("player-panel").assertDoesNotExist()
        panelButton(open = false).performClick()
        waitForIdle()
        onNodeWithTag("player-panel").assertExists()
        onNodeWithTag("player-panel-sheet-handle", useUnmergedTree = true).assertExists()
        onNodeWithTag("player-pane-handle").assertDoesNotExist()
        runOnIdle { systemBack() }
        waitForIdle()
        onNodeWithTag("player-panel").assertDoesNotExist()
        assertTrue(ui.expanded, "the first Back closes the sheet and leaves the player open")
        runOnIdle { systemBack() }
        waitForIdle()
        assertFalse(ui.expanded)
    }

    @Test fun onATwoPaneWindowThePanelSitsBesideTheVideoWithADragHandle() = runComposeUiTest(1300, 900) {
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

    @Test fun theaterHidesThePanelAndLeavingItBringsItBack() = runComposeUiTest(1300, 900) {
        player()
        onNodeWithTag("player-panel").assertExists()
        // Theater is a switch in the options menu (docs/player.md), which stays open after a switch flips
        fun theater() {
            if (onAllNodesWithText("Theater").fetchSemanticsNodes().isEmpty()) onNodeWithContentDescription("Settings").performClick()
            waitForIdle()
            onNodeWithText("Theater").performClick()
            waitForIdle()
        }
        theater()
        onNodeWithTag("player-panel").assertDoesNotExist()
        onNodeWithTag("player-pane-handle").assertDoesNotExist()
        theater()
        onNodeWithTag("player-panel").assertExists()
    }

    @Test fun restoresAnchoredPanelWidthAndPrefAfterTwoPaneClamp() = runComposeUiTest(1400, 900) {
        var widthDp by mutableIntStateOf(1400)
        val graph = resizablePlayer({ widthDp })
        val initialMain = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot
        val initialPanel = onNodeWithTag("player-panel").fetchSemanticsNode().boundsInRoot
        widthDp = 900
        waitForIdle()
        widthDp = 1400
        waitForIdle()
        val restoredMain = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot
        val restoredPanel = onNodeWithTag("player-panel").fetchSemanticsNode().boundsInRoot
        assertTrue(abs(restoredMain.width - initialMain.width) <= 4f, "main width ${restoredMain.width}, expected ${initialMain.width}")
        assertTrue(abs(restoredPanel.width - initialPanel.width) <= 4f, "panel width ${restoredPanel.width}, expected ${initialPanel.width}")
        assertEquals(1, runBlocking { graph.prefs.pref(PlayerPanelWidthPref).first() })
    }

    @Test fun restoresSidePanelAfterCrossingBelowTwoPaneBreakpoint() = runComposeUiTest(1300, 900) {
        var widthDp by mutableIntStateOf(1300)
        val graph = resizablePlayer({ widthDp })
        val initialMain = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot
        val initialPanel = onNodeWithTag("player-panel").fetchSemanticsNode().boundsInRoot
        widthDp = 600
        waitForIdle()
        onNodeWithTag("player-panel").assertDoesNotExist()
        widthDp = 1300
        waitForIdle()
        onNodeWithTag("player-panel").assertExists()
        val restoredMain = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot
        val restoredPanel = onNodeWithTag("player-panel").fetchSemanticsNode().boundsInRoot
        assertTrue(restoredPanel.left >= restoredMain.right, "panel at ${restoredPanel.left}, expected right of ${restoredMain.right}")
        assertTrue(abs(restoredMain.width - initialMain.width) <= 4f, "main width ${restoredMain.width}, expected ${initialMain.width}")
        assertTrue(abs(restoredPanel.width - initialPanel.width) <= 4f, "panel width ${restoredPanel.width}, expected ${initialPanel.width}")
        assertEquals(1, runBlocking { graph.prefs.pref(PlayerPanelWidthPref).first() })
    }

    private val series = NowPlaying(
        PlayItem("s", "e2", ContentType.VIDEO, "Two", "u"),
        entryRef = EntryRef("sr", "Show", "s1", 1, 2.0),
        entries = List(4) { Item("e${it + 1}", ContentType.VIDEO, "Entry ${it + 1}", "u", entry = EntryRef("sr", "Show", "s1", 1, it + 1.0)) },
    )

    @Test fun onOnePaneThePageListsWhatPlaysNextAndItsLinkOpensThePanel() = runComposeUiTest(400, 1600) {
        val graph = testGraph()
        val all = mutableListOf<PanelTab>()
        setContent {
            PlayerTestHost(graph, desktop = true) { player ->
                PlayerActionsTestHost(graph) { UpNextBelow(player, series, emptyQueue(), PartsDone(emptyMap(), emptyMap()) { _, _, _ -> }, 16.dp) { all += it } }
            }
        }
        onNodeWithText("2. Entry 2").assertDoesNotExist()
        onNodeWithText("3. Entry 3").assertExists()
        onNodeWithText("4. Entry 4").assertExists()
        onNodeWithText("See all").performClick()
        assertEquals(listOf(PanelTab.PARTS), all)
    }

    @Test fun theQueueIsWhatPlaysNextAndSeeAllOpensItInTheSheet() = runComposeUiTest(400, 1600) {
        player(listOf(PlayItem(RSS_SOURCE, "q", ContentType.VIDEO, "Waiting", "https://x/q.mp4")))
        waitUntil { runCatching { onNodeWithTag("up-next-below").assertExists() }.isSuccess }
        onNodeWithTag("player-panel").assertDoesNotExist()
        onNodeWithText("See all").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("player-panel").assertExists()
        panelButton(open = true).assertExists()
    }

    @Test fun besideThePanelThePageDoesNotRepeatWhatPlaysNext() = runComposeUiTest(1300, 900) {
        player(listOf(PlayItem(RSS_SOURCE, "q", ContentType.VIDEO, "Waiting", "https://x/q.mp4")))
        onNodeWithTag("player-panel").assertExists()
        onNodeWithTag("up-next-below").assertDoesNotExist()
    }

    @Test fun nothingNextLeavesTheListOut() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        setContent {
            PlayerTestHost(graph, desktop = true) { player ->
                PlayerActionsTestHost(graph) { UpNextBelow(player, series.copy(entries = emptyList()), emptyQueue(), PartsDone(emptyMap(), emptyMap()) { _, _, _ -> }, 16.dp) {} }
            }
        }
        onNodeWithTag("up-next-below").assertDoesNotExist()
    }
}
