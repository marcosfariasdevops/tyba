package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.windowInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The list-detail module's invariant: on one pane the selection is null iff the list shows (ADR 0014 and docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class ListDetailTest : UiTest() {
    private var systemBack: () -> Unit = {}
    private var selection: String? = null
    private var detailKey: String? = "unset"
    private val backs = mutableListOf<(() -> Unit)?>()

    @Composable
    private fun SystemBack(content: @Composable () -> Unit) {
        val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
        val input = remember { DirectNavigationEventInput() }
        DisposableEffect(dispatcher) {
            dispatcher?.addInput(input)
            onDispose { dispatcher?.removeInput(input) }
        }
        systemBack = { input.backCompleted() }
        content()
    }

    @Composable
    private fun Host(start: String? = null, backOnTwoPanes: Boolean = false) = MaterialTheme {
        SystemBack {
            var selected by rememberSaveable { mutableStateOf(start) }
            selection = selected
            ListDetail(
                selected = selected,
                onSelect = { selected = it },
                tag = "t",
                listWidth = 300.dp,
                anchors = emptyList(),
                backOnTwoPanes = backOnTwoPanes,
                list = { Text("pick-a", Modifier.testTag("pick-a").clickable { selected = "a" }) },
                detail = { key, pane ->
                    detailKey = key
                    backs += pane.back
                    Text(key ?: "none", Modifier.testTag("detail-text"))
                    if (pane.back != null) Text("back", Modifier.testTag("detail-back"))
                },
            )
        }
    }

    private val list = hasTestTag("t-list-pane")
    private val detail = hasTestTag("t-detail-pane")

    @Test fun onePaneShowsTheListIffNothingIsPicked() = runComposeUiTest(400, 800) {
        setContent { Host() }
        waitUntilAtLeastOneExists(list)
        waitUntilDoesNotExist(detail)
        onNodeWithTag("pick-a").performClick()
        waitUntilAtLeastOneExists(detail)
        waitUntilDoesNotExist(list)
        onNode(hasTestTag("detail-text") and hasText("a")).assertExists()
        runOnIdle { systemBack() }
        waitUntilAtLeastOneExists(list)
        waitUntilDoesNotExist(detail)
        assertNull(selection)
    }

    @Test fun onePaneDetailBackClearsTheSelection() = runComposeUiTest(400, 800) {
        setContent { Host(start = "a") }
        waitUntilAtLeastOneExists(hasTestTag("detail-back"))
        runOnIdle { assertNotNull(backs.last())() }
        waitUntilAtLeastOneExists(list)
        assertNull(selection)
    }

    @Test fun aSelectionMadeBeforeShowsTheDetailFirst() = runComposeUiTest(400, 800) {
        setContent { Host(start = "a") }
        waitUntilAtLeastOneExists(detail)
        waitUntilDoesNotExist(list)
    }

    // why: a menu or a file being picked in the list must outlive a window that turns or folds
    @Test fun aResizeAcrossTheBreakpointKeepsWhatTheListHolds() = runComposeUiTest(1200, 800) {
        var wide by mutableStateOf(true)
        var twoPane: Boolean? = null
        val made = mutableListOf<Any>()
        setContent {
            MaterialTheme {
                ListDetail<String>(
                    selected = null,
                    onSelect = {},
                    tag = "t",
                    listWidth = 300.dp,
                    anchors = emptyList(),
                    info = if (wide) windowInfo(1200, 800) else windowInfo(400, 800),
                    cardGap = 8.dp,
                    listOnChrome = true,
                    list = { pane ->
                        twoPane = pane.twoPane
                        val held = remember { Any() }
                        if (made.lastOrNull() !== held) made += held
                        Text("list")
                    },
                    detail = { _, _ -> },
                )
            }
        }
        for (next in listOf(false, true)) {
            waitUntil { twoPane == !next }
            runOnIdle { wide = next }
            // why: Robolectric's paused main looper composes the resize only in waitForIdle, as for the back below
            waitForIdle()
            waitUntil { twoPane == next }
        }
        assertEquals(1, made.size)
    }

    @Test fun twoPanesShowBothAndLeaveBackAlone() = runComposeUiTest(1200, 800) {
        setContent { Host(start = "a") }
        waitUntilAtLeastOneExists(list)
        waitUntilAtLeastOneExists(detail)
        onNodeWithTag("t-pane-handle").assertExists()
        assertNull(backs.last())
        runOnIdle { systemBack() }
        waitForIdle()
        assertEquals("a", selection)
    }

    @Test fun twoPanesBackClearsWhenAsked() = runComposeUiTest(1200, 800) {
        setContent { Host(start = "a", backOnTwoPanes = true) }
        waitUntilAtLeastOneExists(detail)
        runOnIdle { systemBack() }
        // why: on Robolectric the back's recomposition waits on the paused main looper, which waitForIdle runs and waitUntil alone does not
        waitForIdle()
        waitUntil { selection == null && detailKey == null }
        assertNull(detailKey)
    }

    @Test fun twoPanesWithNothingPickedGiveNull() = runComposeUiTest(1200, 800) {
        setContent { Host() }
        waitUntilAtLeastOneExists(detail)
        waitUntil { detailKey == null }
        assertNull(selection)
    }
}
