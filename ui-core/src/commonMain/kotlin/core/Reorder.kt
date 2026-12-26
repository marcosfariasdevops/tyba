package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_move_down
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_move_up
import org.jetbrains.compose.resources.stringResource

/** What one row of [ReorderableItems] is given: the [handle] to put on its grip, and [move] for the same change from the keyboard or an accessibility action. */
class RowReorder(val handle: Modifier, val index: Int, val last: Int, val dragging: Boolean, val move: (Int) -> Unit)

/**
 * The [items] as rows that are reordered by dragging each one's grip ([DragHandle]) and, for people who cannot drag, by [RowReorder.move].
 * Emits into the caller's group so the rows stay its tiles. [onCommit] gets the new order once a drag ends or a move is made.
 * why: written with plain Compose on a Column, not a LazyColumn: it sits inside the settings page's own scroll, where a lazy list has no height, and a settings list is a handful of rows.
 */
@Composable
fun <T : Any> ReorderableItems(items: List<T>, onCommit: (List<T>) -> Unit, row: @Composable (T, RowReorder) -> Unit) {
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
            // why: a running handler keeps what it was started with, while the list behind `order` is a new state for every new `items` (#1521)
            val start by rememberUpdatedState {
                dragged = item
                offset = 0f
            }
            val end by rememberUpdatedState {
                dragged = null
                offset = 0f
                onCommit(order)
            }
            val cancel by rememberUpdatedState {
                dragged = null
                offset = 0f
                order = items
            }
            val drag by rememberUpdatedState<(Float) -> Unit> { dy ->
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
            val handle = Modifier.pointerInput(item) {
                detectVerticalDragGestures(onDragStart = { start() }, onDragEnd = { end() }, onDragCancel = { cancel() }) { change, dy ->
                    change.consume()
                    drag(dy)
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
fun DragGrip(reorder: RowReorder) = DragGrip(reorder.dragging, reorder.handle)

/** A 48dp grip that carries the drag handle [modifier]; it is a picture, since the move is also an action of the row ([moveActions]). */
@Composable
fun DragGrip(dragging: Boolean, modifier: Modifier = Modifier) = Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
    Icon(Icons.Default.DragHandle, null, Modifier.alpha(if (dragging) 1f else 0.8f), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Where one row of a lazy list or grid sits, in the list's own pixels. */
class RowSlot(val key: Any, val bounds: Rect)

fun LazyListState.slots(): List<RowSlot> {
    val width = layoutInfo.viewportSize.width.toFloat()
    return layoutInfo.visibleItemsInfo.map { RowSlot(it.key, Rect(0f, it.offset.toFloat(), width, (it.offset + it.size).toFloat())) }
}

fun LazyGridState.slots(): List<RowSlot> = layoutInfo.visibleItemsInfo.map {
    RowSlot(it.key, Rect(Offset(it.offset.x.toFloat(), it.offset.y.toFloat()), Size(it.size.width.toFloat(), it.size.height.toFloat())))
}

/**
 * Drag-to-reorder for the rows of a lazy list or grid, which [ReorderableItems] cannot serve (it is a plain Column).
 * A row follows the finger by [shift]; when the grip is let go over another row, [onDrop] gets the two keys and the owner moves the row there.
 * why: the other rows stay put while one is dragged, so a drag only needs the rows' bounds at its end and nothing is measured on the way.
 */
@Stable
class LazyReorder(private val slots: () -> List<RowSlot>, private val onDrop: (from: Any, onto: Any) -> Unit) {
    var dragged by mutableStateOf<Any?>(null)
        private set
    private var offset by mutableStateOf(Offset.Zero)

    fun start(key: Any) {
        dragged = key
        offset = Offset.Zero
    }

    fun dragBy(delta: Offset) {
        offset += delta
    }

    fun translation(key: Any): Offset? = if (dragged == key) offset else null

    fun end() = drop()

    fun cancel() = reset()

    private fun drop() {
        val from = dragged
        val all = slots()
        val centre = all.firstOrNull { it.key == from }?.let { it.bounds.center + offset }
        val onto = centre?.let { c -> all.firstOrNull { it.key != from && c in it.bounds } }
        reset()
        if (from != null && onto != null) onDrop(from, onto.key)
    }

    private fun reset() {
        dragged = null
        offset = Offset.Zero
    }
}

/** The grip of the row [key] of [reorder]; [lockX] keeps a single-column list's row in its column. */
fun Modifier.reorderHandle(reorder: LazyReorder, key: Any, lockX: Boolean): Modifier = pointerInput(key, lockX) {
    detectDragGestures(
        onDragStart = { reorder.start(key) },
        onDragEnd = reorder::end,
        onDragCancel = reorder::cancel,
    ) { change, delta ->
        change.consume()
        reorder.dragBy(if (lockX) Offset(0f, delta.y) else delta)
    }
}

/** Lifts the row [key] over the others while [reorder] drags it, and moves it with the grip. */
fun Modifier.reorderShift(reorder: LazyReorder, key: Any): Modifier = if (reorder.dragged == key) {
    zIndex(1f).graphicsLayer {
        val t = reorder.translation(key) ?: Offset.Zero
        translationX = t.x
        translationY = t.y
    }
} else {
    this
}

@Composable
fun rememberLazyReorder(slots: () -> List<RowSlot>, onDrop: (from: Any, onto: Any) -> Unit): LazyReorder {
    val drop by rememberUpdatedState(onDrop)
    return remember { LazyReorder(slots) { from, onto -> drop(from, onto) } }
}

/**
 * The row's move up and move down for people who cannot drag: accessibility actions ([customActions], to be set on the row's own semantics) and, on the row itself, Alt+Up and Alt+Down.
 * [move] gets -1 or 1; a direction the row cannot go is left out.
 */
@Composable
fun moveActions(canUp: Boolean, canDown: Boolean, move: (Int) -> Unit): List<CustomAccessibilityAction> {
    val up = stringResource(CoreRes.string.common_move_up)
    val down = stringResource(CoreRes.string.common_move_down)
    return listOfNotNull(
        if (canUp) CustomAccessibilityAction(up) { move(-1).let { true } } else null,
        if (canDown) CustomAccessibilityAction(down) { move(1).let { true } } else null,
    )
}

fun Modifier.moveKeys(canUp: Boolean, canDown: Boolean, move: (Int) -> Unit): Modifier = onPreviewKeyEvent { e ->
    val by = when (e.key) {
        Key.DirectionUp -> -1
        Key.DirectionDown -> 1
        else -> 0
    }
    val can = if (by < 0) canUp else canDown
    if (e.type == KeyEventType.KeyDown && e.isAltPressed && by != 0 && can) move(by).let { true } else false
}
