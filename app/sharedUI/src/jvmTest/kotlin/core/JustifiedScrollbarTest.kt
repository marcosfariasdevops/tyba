package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val CARDS = 400
private const val HEIGHT = 600

// why: on the desktop only, as Android's `ListScrollbar` draws nothing, so there is no thumb to drag

/** The scrollbar of a justified grid, whose pixel slots Compose's own adapter would count as one line (docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class JustifiedScrollbarTest : UiTest() {
    private val state = LazyGridState()
    private val layout = GridLayout(FeedDensity(), 800.dp)
    private val plan = justifiedPlan(List(CARDS) { CardShape.LANDSCAPE.aspect }, 768.dp, rowRule(layout, 768.dp, compactWindow = false))

    /** The row at the top of the grid. */
    private val row: Int get() = plan.rowStarts.indexOf(state.firstVisibleItemIndex)

    private fun ComposeUiTest.showGrid() = setContent {
        TestHost(testGraph()) {
            MediaGrid(layout, state, 16.dp, plan) {
                items(CARDS, span = { GridItemSpan(plan.span(maxLineSpan, it)) }) { Box(Modifier.fillMaxWidth().height(plan.cells[it].height)) }
            }
        }
    }

    /** Drags the thumb, by its top at [from], to [to]. */
    private fun ComposeUiTest.drag(from: Float, to: Float) {
        onRoot().performMouseInput {
            moveTo(Offset(width - 4f, from))
            press()
            moveTo(Offset(width - 4f, to))
            release()
        }
        waitForIdle()
    }

    @Test fun draggingTheThumbFarLandsOnTheRowAtThatShareOfTheGrid() = runComposeUiTest(800, HEIGHT) {
        showGrid()
        assertTrue(plan.rowStarts.size > 100)

        drag(4f, HEIGHT / 2f)
        val middle = plan.rowStarts.size / 2
        assertTrue(row in middle - 5..middle + 5, "row $row of ${plan.rowStarts.size}")

        // why: the last row has one card and is taller than the others, which the size guessed from the rows in view leaves out
        drag(HEIGHT / 2f, HEIGHT - 1f)
        assertFalse(state.canScrollForward)
        assertEquals(CARDS - 1, state.layoutInfo.visibleItemsInfo.last().index)

        drag(HEIGHT - 4f, 0f)
        assertEquals(0, state.firstVisibleItemIndex)
        assertEquals(0, state.firstVisibleItemScrollOffset)
    }

    @Test fun aShortDragMovesByLessThanAScreen() = runComposeUiTest(800, HEIGHT) {
        showGrid()
        // why: a pixel of the track is about 30 of the grid here
        drag(4f, 14f)
        val moved = row * plan.cells.first().height.value + state.firstVisibleItemScrollOffset
        assertTrue(moved > 150 && moved < HEIGHT, "moved by $moved")
    }
}
