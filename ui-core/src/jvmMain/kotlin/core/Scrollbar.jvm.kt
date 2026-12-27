package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import kotlin.math.abs

@Composable
actual fun ListScrollbar(state: LazyGridState, modifier: Modifier, rowStarts: List<Int>?) {
    val adapter = if (rowStarts == null) rememberScrollbarAdapter(state) else remember(state, rowStarts) { RowsScrollbarAdapter(state, rowStarts) }
    VerticalScrollbar(adapter, modifier, style = themedScrollbar())
}

// why: Compose's own adapter takes a grid's line count from its slots, which would make a justified grid of pixel slots one line long
private class RowsScrollbarAdapter(private val state: LazyGridState, private val rowStarts: List<Int>) : ScrollbarAdapter {
    /** The rows' average height, over the ones in view. */
    private val rowSize by derivedStateOf {
        val items = state.layoutInfo.visibleItemsInfo
        if (items.isEmpty()) 0.0 else (items.maxOf { it.offset.y + it.size.height } - items.first().offset.y).toDouble() / (items.last().row - items.first().row + 1)
    }

    override val scrollOffset: Double get() = state.layoutInfo.visibleItemsInfo.firstOrNull()?.let { it.row * rowSize - it.offset.y } ?: 0.0
    override val contentSize: Double get() = rowStarts.size * rowSize + state.layoutInfo.beforeContentPadding + state.layoutInfo.afterContentPadding
    override val viewportSize: Double get() = state.layoutInfo.viewportSize.height.toDouble()

    override suspend fun scrollTo(scrollOffset: Double) {
        val by = scrollOffset - this.scrollOffset
        when {
            // why: the size is a guess from the rows in view, and a last row taller than them would stay out of reach of a thumb at the track's end
            scrollOffset >= contentSize - viewportSize - 1 -> state.scrollToItem(maxOf(0, state.layoutInfo.totalItemsCount - 1))

            abs(by) <= viewportSize -> state.scrollBy(by.toFloat())

            else -> {
                val to = scrollOffset.coerceAtLeast(0.0)
                val row = (to / rowSize).toInt().coerceIn(rowStarts.indices)
                state.scrollToItem(rowStarts[row], (to - row * rowSize).toInt().coerceAtLeast(0))
            }
        }
    }
}

@Composable
actual fun ListScrollbar(state: LazyListState, modifier: Modifier) {
    VerticalScrollbar(rememberScrollbarAdapter(state), modifier, style = themedScrollbar())
}

@Composable
actual fun ListScrollbar(state: ScrollState, modifier: Modifier) {
    VerticalScrollbar(rememberScrollbarAdapter(state), modifier, style = themedScrollbar())
}

// why: the default thumb is black at 12% and 50%, which vanishes on a dark surface; the theme's onSurface shows on both
@Composable
@ReadOnlyComposable
private fun themedScrollbar(): ScrollbarStyle {
    val ink = MaterialTheme.colorScheme.onSurface
    return defaultScrollbarStyle().copy(shape = MaterialTheme.shapes.extraSmall, unhoverColor = ink.copy(alpha = 0.24f), hoverColor = ink.copy(alpha = 0.5f))
}
