package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberLazyReorder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reorderHandle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reorderShift
import io.gitlab.marcosfariasdev.tyba.sharedui.core.slots
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ReorderTest {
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
        onNodeWithTag("row-b").fetchSemanticsNode().config[SemanticsActions.CustomActions].forEach { it.action() }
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
