package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowControls
import io.gitlab.marcosfariasdev.tyba.sharedui.player.WindowMode
import java.awt.Cursor
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle

class DesktopWindowControls(
    private val scope: FrameWindowScope,
    private val state: WindowState,
    private val onClose: () -> Unit,
    private val windowMode: WindowMode,
) : WindowControls {
    override val maximized: Boolean get() = state.placement == WindowPlacement.Maximized
    override fun minimize() {
        state.isMinimized = true
    }
    override fun toggleMaximize() {
        if (windowMode.inPictureInPicture.value) return windowMode.exitPictureInPicture()
        state.placement = if (maximized) WindowPlacement.Floating else WindowPlacement.Maximized
    }
    override fun close() = onClose()

    @Composable
    override fun DragArea(modifier: Modifier, content: @Composable () -> Unit) {
        with(scope) {
            WindowDraggableArea(modifier.pointerInput(Unit) { detectTapGestures(onDoubleTap = { toggleMaximize() }) }) { content() }
        }
    }
}

private enum class Edge(val horizontal: Side, val vertical: Side, val cursor: Int, val align: Alignment) {
    N(Side.None, Side.Start, Cursor.N_RESIZE_CURSOR, Alignment.TopCenter),
    S(Side.None, Side.End, Cursor.S_RESIZE_CURSOR, Alignment.BottomCenter),
    W(Side.Start, Side.None, Cursor.W_RESIZE_CURSOR, Alignment.CenterStart),
    E(Side.End, Side.None, Cursor.E_RESIZE_CURSOR, Alignment.CenterEnd),
    NW(Side.Start, Side.Start, Cursor.NW_RESIZE_CURSOR, Alignment.TopStart),
    NE(Side.End, Side.Start, Cursor.NE_RESIZE_CURSOR, Alignment.TopEnd),
    SW(Side.Start, Side.End, Cursor.SW_RESIZE_CURSOR, Alignment.BottomStart),
    SE(Side.End, Side.End, Cursor.SE_RESIZE_CURSOR, Alignment.BottomEnd),
}

private enum class Side { None, Start, End }

private val EDGE = 5.dp
private val CORNER = 12.dp

// why: an undecorated window has no system resize border; the caller draws this last so it sits on top
@Composable
fun FrameWindowScope.ResizeEdges(state: WindowState) {
    if (state.placement != WindowPlacement.Floating) return
    Box(Modifier.fillMaxSize()) {
        for (edge in Edge.entries) ResizeHandle(edge, window)
    }
}

private fun resize(side: Side, pos: Int, len: Int, delta: Int, min: Int): Pair<Int, Int> = when (side) {
    Side.None -> pos to len
    Side.End -> pos to maxOf(min, len + delta)
    Side.Start -> maxOf(min, len - delta).let { pos + len - it to it }
}

@Composable
private fun BoxScope.ResizeHandle(edge: Edge, window: ComposeWindow) {
    val shape = when {
        edge.horizontal != Side.None && edge.vertical != Side.None -> Modifier.size(CORNER)
        edge.horizontal != Side.None -> Modifier.padding(vertical = CORNER).width(EDGE).fillMaxHeight()
        else -> Modifier.padding(horizontal = CORNER).height(EDGE).fillMaxWidth()
    }
    Box(
        Modifier.align(edge.align).then(shape)
            .pointerHoverIcon(PointerIcon(Cursor(edge.cursor)))
            .pointerInput(edge) {
                var start = Point()
                var bounds = Rectangle()
                detectDragGestures(onDragStart = {
                    start = MouseInfo.getPointerInfo().location
                    bounds = window.bounds
                }) { change, _ ->
                    change.consume()
                    // why: screen coordinates against the drag start, so the window moving under the pointer causes no feedback
                    val now = MouseInfo.getPointerInfo()?.location ?: return@detectDragGestures
                    val min = window.minimumSize
                    val (x, w) = resize(edge.horizontal, bounds.x, bounds.width, now.x - start.x, min.width)
                    val (y, h) = resize(edge.vertical, bounds.y, bounds.height, now.y - start.y, min.height)
                    window.setBounds(x, y, w, h)
                }
            },
    )
}
