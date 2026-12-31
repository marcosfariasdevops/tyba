package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ReorderTest : UiTest() {
    private val drops = mutableListOf<Pair<Any, Any>>()
    private val moves = mutableListOf<Pair<String, Int>>()
    private val rows = listOf("a", "b", "c")

    private fun ComposeUiTest.list() {
        setContent {
            TestHost(testGraph()) {
                val state = rememberLazyListState()
                val reorder = rememberLazyReorder(state::slots) { from, onto -> drops += from to onto }
                LazyColumn(Modifier.fillMaxWidth(), state) {
                    items(rows, key = { it }) { r ->
                        val i = rows.indexOf(r)
                        val move: (Int) -> Unit = { moves += r to it }
                        val actions = moveActions(i > 0, i < rows.lastIndex, move)
                        Box(
                            Modifier.reorderShift(reorder, r).fillMaxWidth().height(100.dp).testTag("row-$r")
                                .semantics { customActions = actions }
                                .moveKeys(i > 0, i < rows.lastIndex, move).focusable(),
                        ) { Box(Modifier.reorderHandle(reorder, r, lockX = true).height(48.dp).fillMaxWidth().testTag("grip-$r")) }
                    }
                }
            }
        }
        waitForIdle()
    }

    private val commits = mutableListOf<List<String>>()

    private fun ComposeUiTest.settingsList() {
        setContent {
            TestHost(testGraph()) {
                var items by remember { mutableStateOf(rows) }
                Column(Modifier.fillMaxWidth()) {
                    ReorderableItems(items, onCommit = {
                        commits += it
                        items = it
                    }) { r, reorder ->
                        val actions = moveActions(reorder.index > 0, reorder.index < reorder.last, reorder.move)
                        Box(Modifier.fillMaxWidth().height(100.dp).testTag("row-$r").semantics { customActions = actions }) {
                            Box(reorder.handle.height(48.dp).fillMaxWidth().testTag("grip-$r"))
                        }
                    }
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.top(row: String) = onNodeWithTag("row-$row").fetchSemanticsNode().positionInRoot.y

    @Test fun aSecondDragOfARowMovesTheOtherRowsAsTheFirstDid() = runComposeUiTest {
        settingsList()
        onNodeWithTag("grip-a").performTouchInput { swipeDown(startY = 10f, endY = 110f) }
        waitForIdle()
        onNodeWithTag("grip-a").performTouchInput {
            down(Offset(centerX, 10f))
            moveTo(Offset(centerX, 110f))
        }
        waitForIdle()
        assertTrue(top("c") < 150f * density.density, "c did not move up while a was dragged over it")
        onNodeWithTag("grip-a").performTouchInput { up() }
        waitForIdle()
        assertEquals(listOf(listOf("b", "a", "c"), listOf("b", "c", "a")), commits)
    }

    @Test fun aDragAfterAnotherMoveStartsFromTheNewOrder() = runComposeUiTest {
        settingsList()
        onNodeWithTag("grip-a").performTouchInput { swipeDown(startY = 10f, endY = 110f) }
        waitForIdle()
        val _ = onNodeWithTag("row-a").fetchSemanticsNode().config[SemanticsActions.CustomActions].last().action()
        waitForIdle()
        onNodeWithTag("grip-a").performTouchInput { swipeUp(startY = 10f, endY = -90f) }
        waitForIdle()
        assertEquals(listOf(listOf("b", "a", "c"), listOf("b", "c", "a"), listOf("b", "a", "c")), commits)
    }

    private fun ComposeUiTest.labels(row: String) = onNodeWithTag("row-$row").fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }

    @Test fun draggingTheFirstRowOverTheSecondDropsItThere() = runComposeUiTest {
        list()
        onNodeWithTag("grip-a").performTouchInput { swipeDown(startY = 10f, endY = 110f) }
        waitForIdle()
        assertEquals(listOf<Pair<Any, Any>>("a" to "b"), drops)
    }

    @Test fun draggingTheLastRowUpOverTheSecondDropsItThere() = runComposeUiTest {
        list()
        onNodeWithTag("grip-c").performTouchInput { swipeUp(startY = 10f, endY = -90f) }
        waitForIdle()
        assertEquals(listOf<Pair<Any, Any>>("c" to "b"), drops)
    }

    @Test fun aDropOutsideEveryRowMovesNothing() = runComposeUiTest {
        list()
        onNodeWithTag("grip-a").performTouchInput { swipeUp(startY = 10f, endY = -400f) }
        onNodeWithTag("grip-c").performTouchInput { swipeDown(startY = 10f, endY = 900f) }
        waitForIdle()
        assertEquals(emptyList(), drops)
    }

    @Test fun theMoveActionsLeaveOutTheDirectionAnEndRowCannotGo() = runComposeUiTest {
        list()
        assertEquals(listOf("Move down"), labels("a"))
        assertEquals(listOf("Move up", "Move down"), labels("b"))
        assertEquals(listOf("Move up"), labels("c"))
    }

    @Test fun theMoveActionsMoveByOne() = runComposeUiTest {
        list()
        onNodeWithTag("row-b").fetchSemanticsNode().config[SemanticsActions.CustomActions].forEach { val _ = it.action() }
        assertEquals(listOf("b" to -1, "b" to 1), moves)
    }

    @Test fun altArrowsMoveTheFocusedRowAndEndRowsIgnoreThePastEnd() = runComposeUiTest {
        list()
        fun alt(row: String, key: Key) {
            onNodeWithTag("row-$row").performSemanticsAction(SemanticsActions.RequestFocus)
            onNodeWithTag("row-$row").performKeyInput {
                keyDown(Key.AltLeft)
                pressKey(key)
                keyUp(Key.AltLeft)
            }
        }
        alt("b", Key.DirectionUp)
        alt("b", Key.DirectionDown)
        alt("a", Key.DirectionUp)
        alt("c", Key.DirectionDown)
        onNodeWithTag("row-b").performSemanticsAction(SemanticsActions.RequestFocus)
        onNodeWithTag("row-b").performKeyInput { pressKey(Key.DirectionDown) }
        assertEquals(listOf("b" to -1, "b" to 1), moves)
    }
}
