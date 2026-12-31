package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The desktop scroll frame for horizontal rows: its pure wheel and button rules, then a real row under a mouse. */
@OptIn(ExperimentalTestApi::class)
class HorizontalScrollFrameTest : UiTest() {
    @Test
    fun wheelDelta() {
        assertNull(horizontalWheelDelta(Offset(0f, 2f), false, 10f))
        assertEquals(20f, horizontalWheelDelta(Offset(0f, 2f), true, 10f))
        assertEquals(30f, horizontalWheelDelta(Offset(3f, 0f), false, 10f))
        assertEquals(30f, horizontalWheelDelta(Offset(3f, 0f), true, 10f))
        assertNull(horizontalWheelDelta(Offset.Zero, true, 10f))
    }

    @Test
    fun buttons() {
        assertEquals(false to false, edgeButtons(false, true, true))
        assertEquals(false to true, edgeButtons(true, false, true))
        assertEquals(true to true, edgeButtons(true, true, true))
        assertEquals(true to false, edgeButtons(true, true, false))
        assertEquals(500f, pageDistance(500))
    }

    @Test
    fun theWheelScrollsTheRowUnderTheMouse() = runComposeUiTest(400, 300) {
        lateinit var state: LazyListState
        setContent {
            state = rememberLazyListState()
            HorizontalScrollFrame(state) {
                LazyRow(state = state) { items((0 until 30).toList()) { Box(Modifier.size(100.dp)) } }
            }
        }
        onRoot().performMouseInput { scroll(3f, ScrollWheel.Horizontal) }
        waitForIdle()
        assertTrue(state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0)
    }

    // why: apart from the wheel's test, since on Android a wheel event injected before the pointer entered leaves the row unhovered for the move that follows
    @Test
    fun theButtonsOverTheRowUnderTheMousePageIt() = runComposeUiTest(400, 300) {
        lateinit var state: LazyListState
        setContent {
            state = rememberLazyListState()
            HorizontalScrollFrame(state) {
                LazyRow(state = state) { items((0 until 30).toList()) { Box(Modifier.size(100.dp)) } }
            }
        }
        onRoot().performMouseInput { moveTo(center) }
        waitForIdle()
        onNodeWithContentDescription("Scroll forward").assertExists()
        assertTrue(onAllNodes(hasContentDescription("Scroll back")).fetchSemanticsNodes().isEmpty())
        // why: the mouse's own click, since a touch on Android ends the hover that keeps the button there
        onNodeWithContentDescription("Scroll forward").performMouseInput { click() }
        mainClock.advanceTimeBy(2000)
        waitForIdle()
        assertTrue(state.firstVisibleItemIndex >= 3, "index ${state.firstVisibleItemIndex}")
    }

    @Test
    fun aShortRowKeepsTheWheelWithoutButtonsOverIt() = runComposeUiTest(400, 300) {
        lateinit var state: LazyListState
        setContent {
            state = rememberLazyListState()
            HorizontalScrollFrame(state, buttons = false) {
                LazyRow(state = state) { items((0 until 30).toList()) { Box(Modifier.size(100.dp)) } }
            }
        }
        onRoot().performMouseInput { moveTo(center) }
        waitForIdle()
        assertTrue(onAllNodes(hasContentDescription("Scroll forward")).fetchSemanticsNodes().isEmpty())
        onRoot().performMouseInput { scroll(3f, ScrollWheel.Horizontal) }
        waitForIdle()
        assertTrue(state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0)
    }
}
