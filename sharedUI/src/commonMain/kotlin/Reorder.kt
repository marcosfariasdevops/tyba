package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/** What one row of [ReorderableItems] is given: the [handle] to put on its grip, and [move] for the same change from the keyboard or an accessibility action. */
internal class RowReorder(val handle: Modifier, val index: Int, val last: Int, val dragging: Boolean, val move: (Int) -> Unit)

/**
 * The [items] as rows that are reordered by dragging each one's grip ([DragHandle]) and, for people who cannot drag, by [RowReorder.move].
 * Emits into the caller's group so the rows stay its tiles. [onCommit] gets the new order once a drag ends or a move is made.
 * why: written with plain Compose on a Column, not a LazyColumn: it sits inside the settings page's own scroll, where a lazy list has no height, and a settings list is a handful of rows.
 */
@Composable
internal fun <T : Any> ReorderableItems(items: List<T>, onCommit: (List<T>) -> Unit, row: @Composable (T, RowReorder) -> Unit) {
    var order by remember(items) { mutableStateOf(items) }
    var dragged by remember { mutableStateOf<T?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableMapOf<T, Int>() }
    val gap = with(LocalDensity.current) { ListItemDefaults.SegmentedGap.toPx() }

    fun swap(from: Int, to: Int) {
        order = order.toMutableList().apply { add(to, removeAt(from)) }
    }

    order.forEachIndexed { index, item ->
        key(item) {
            val handle = Modifier.pointerInput(item) {
                detectVerticalDragGestures(
                    onDragStart = {
                        dragged = item
                        offset = 0f
                    },
                    onDragEnd = {
                        dragged = null
                        offset = 0f
                        onCommit(order)
                    },
                    onDragCancel = {
                        dragged = null
                        offset = 0f
                        order = items
                    },
                ) { change, dy ->
                    change.consume()
                    offset += dy
                    val at = order.indexOf(item)
                    // why: the row swaps with a neighbour once it is half past it, and the offset gives that distance back so the row stays under the finger
                    val below = order.getOrNull(at + 1)
                    val above = order.getOrNull(at - 1)
                    if (below != null && offset > (heights[below] ?: 0) / 2f) {
                        offset -= (heights[below] ?: 0) + gap
                        swap(at, at + 1)
                    } else if (above != null && offset < -(heights[above] ?: 0) / 2f) {
                        offset += (heights[above] ?: 0) + gap
                        swap(at, at - 1)
                    }
                }
            }
            val isDragged = dragged == item
            Box(
                Modifier.onSizeChanged { heights[item] = it.height }.zIndex(if (isDragged) 1f else 0f)
                    .graphicsLayer { translationY = if (isDragged) offset else 0f },
            ) {
                row(
                    item,
                    RowReorder(handle, index, order.lastIndex, isDragged) { by ->
                        val to = (index + by).coerceIn(0, order.lastIndex)
                        if (to != index) {
                            swap(index, to)
                            onCommit(order)
                        }
                    },
                )
            }
        }
    }
}

/** The grip of a [ReorderableItems] row. */
@Composable
internal fun DragGrip(reorder: RowReorder) = Box(reorder.handle.size(48.dp), contentAlignment = Alignment.Center) {
    Icon(Icons.Default.DragHandle, null, Modifier.alpha(if (reorder.dragging) 1f else 0.8f), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}
