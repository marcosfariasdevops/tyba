package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListDetail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePane
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneAnchors
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** docs/ui.md: the side pane's own width decides, one pane under medium-expanded and two from expanded, with the panes and handle tagged. */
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

    @OptIn(ExperimentalMaterial3AdaptiveApi::class)
    @Test
    fun sidePaneScaffoldRestoresAnchoredWidthAfterShrink() = runDesktopComposeUiTest(1300, 800) {
        var widthDp by mutableIntStateOf(1300)
        setContent {
            Box(Modifier.width(widthDp.dp).fillMaxHeight()) {
                val directive = calculatePaneScaffoldDirective(windowInfo(widthDp, 800))
                val expansion = rememberPaneExpansionState(keyProvider = SidePaneBeside, anchors = SidePaneAnchors, initialAnchoredIndex = 1)
                SidePaneScaffold(
                    directive = directive,
                    value = SidePaneBeside,
                    tag = "t",
                    sideTag = "t-side-pane",
                    expansion = expansion,
                    preferredAnchor = SidePaneAnchors[1],
                    main = { Text("main") },
                    side = { Text("side") },
                )
            }
        }
        waitForIdle()
        val initialMain = onNodeWithTag("t-main-pane").fetchSemanticsNode().boundsInRoot
        val initialSide = onNodeWithTag("t-side-pane").fetchSemanticsNode().boundsInRoot
        widthDp = 900
        waitForIdle()
        widthDp = 1300
        waitForIdle()
        val restoredMain = onNodeWithTag("t-main-pane").fetchSemanticsNode().boundsInRoot
        val restoredSide = onNodeWithTag("t-side-pane").fetchSemanticsNode().boundsInRoot
        assertTrue(abs(restoredMain.width - initialMain.width) <= 4f, "main width ${restoredMain.width}, expected ${initialMain.width}")
        assertTrue(abs(restoredSide.width - initialSide.width) <= 4f, "side width ${restoredSide.width}, expected ${initialSide.width}")
    }

    @Test fun sidePaneRestoresTwoPanesAndWidthAfterCrossingBreakpoint() = runDesktopComposeUiTest(1300, 800) {
        var widthDp by mutableIntStateOf(1300)
        setContent {
            Box(Modifier.width(widthDp.dp).fillMaxHeight()) {
                SidePane(
                    widthDp.dp,
                    "t",
                    "t-side-pane",
                    fallback = { Text("one", Modifier.testTag("t-fallback")) },
                    main = { Text("main") },
                    side = { Text("side") },
                )
            }
        }
        waitForIdle()
        val initialSide = onNodeWithTag("t-side-pane").fetchSemanticsNode().boundsInRoot
        widthDp = 700
        waitForIdle()
        onNodeWithTag("t-fallback").assertExists()
        onNodeWithTag("t-side-pane").assertDoesNotExist()
        widthDp = 1300
        waitForIdle()
        onNodeWithTag("t-side-pane").assertExists()
        onNodeWithTag("t-fallback").assertDoesNotExist()
        val restoredSide = onNodeWithTag("t-side-pane").fetchSemanticsNode().boundsInRoot
        assertTrue(abs(restoredSide.width - initialSide.width) <= 4f, "side width ${restoredSide.width}, expected ${initialSide.width}")
    }

    @OptIn(ExperimentalMaterial3AdaptiveApi::class)
    @Test
    fun listDetailRestoresAnchoredWidthAfterShrinkAndBreakpoint() = runDesktopComposeUiTest(1300, 800) {
        val anchors = listOf(PaneExpansionAnchor.Offset.fromStart(240.dp), PaneExpansionAnchor.Offset.fromStart(340.dp))
        var widthDp by mutableIntStateOf(1300)
        setContent {
            Box(Modifier.width(widthDp.dp).fillMaxHeight()) {
                ListDetail<String>(
                    selected = "item",
                    onSelect = {},
                    tag = "ld",
                    listWidth = 240.dp,
                    anchors = anchors,
                    info = windowInfo(widthDp, 800),
                    list = { Text("list") },
                    detail = { _, _ -> Text("detail") },
                )
            }
        }
        waitForIdle()
        val initialList = onNodeWithTag("ld-list-pane").fetchSemanticsNode().boundsInRoot
        val initialDetail = onNodeWithTag("ld-detail-pane").fetchSemanticsNode().boundsInRoot
        widthDp = 900
        waitForIdle()
        widthDp = 700
        waitForIdle()
        widthDp = 1300
        waitForIdle()
        val restoredList = onNodeWithTag("ld-list-pane").fetchSemanticsNode().boundsInRoot
        val restoredDetail = onNodeWithTag("ld-detail-pane").fetchSemanticsNode().boundsInRoot
        assertTrue(abs(restoredList.width - initialList.width) <= 4f, "list width ${restoredList.width}, expected ${initialList.width}")
        assertTrue(abs(restoredDetail.width - initialDetail.width) <= 4f, "detail width ${restoredDetail.width}, expected ${initialDetail.width}")
    }
}
