package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import kotlin.math.abs

private const val MAX_ZOOM = 5f
private const val TAP_ZOOM = 2.5f
internal const val ZOOM_STEP: Float = 1.25f

/** How far one picture is zoomed and where it was moved to; its middle stays in the middle until it is larger than its place. */
@Stable
internal class MediaZoom {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    internal var size by mutableStateOf(IntSize.Zero)

    val zoomed: Boolean get() = scale > 1f

    /** Zooms by [factor] around [at], from the middle, and moves by [pan]; false when nothing moved sideways, at an edge or unzoomed. */
    fun transform(factor: Float, pan: Offset = Offset.Zero, at: Offset = Offset.Zero): Boolean {
        val before = offset
        val next = (scale * factor).coerceIn(1f, MAX_ZOOM)
        val wanted = at - (at - offset) * (next / scale) + pan
        val room = size.toSize() * ((next - 1f) / 2)
        scale = next
        offset = Offset(wanted.x.coerceIn(-room.width, room.width), wanted.y.coerceIn(-room.height, room.height))
        return factor != 1f || offset.x != before.x
    }

    /** Zooms the middle by [factor], for a key or an assistive action; true, as either wants for what it has done. */
    fun step(factor: Float): Boolean {
        transform(factor)
        return true
    }

    fun toggle(at: Offset) {
        if (zoomed) reset() else transform(TAP_ZOOM, at = at)
    }

    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }
}

/**
 * Pinch, a double tap or the wheel zooms the picture under [zoom], and a drag moves it. What it has no use for, as a drag past its edge, is left to
 * the pager around it, which then turns to the next.
 */
internal fun Modifier.mediaZoom(zoom: MediaZoom, onTap: () -> Unit): Modifier = onSizeChanged { zoom.size = it }
    .pointerInput(zoom) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            do {
                val event = awaitPointerEvent()
                val fingers = event.changes.count { it.pressed }
                if (fingers > 1 || zoom.zoomed) {
                    val pan = event.calculatePan()
                    val moved = zoom.transform(event.calculateZoom(), pan, event.calculateCentroid().let { if (it == Offset.Unspecified) Offset.Zero else it - size.toSize().center })
                    // why: a drag up or down a zoomed picture must not turn the page either
                    if (moved || fingers > 1 || abs(pan.y) > abs(pan.x)) event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }
    .pointerInput(zoom) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.first()
                if (event.type != PointerEventType.Scroll || change.scrollDelta.y == 0f) continue
                zoom.transform(if (change.scrollDelta.y < 0) ZOOM_STEP else 1 / ZOOM_STEP, at = change.position - size.toSize().center)
                change.consume()
            }
        }
    }
    .pointerInput(zoom, onTap) { detectTapGestures(onDoubleTap = { zoom.toggle(it - size.toSize().center) }) { onTap() } }
    .graphicsLayer {
        scaleX = zoom.scale
        scaleY = zoom.scale
        translationX = zoom.offset.x
        translationY = zoom.offset.y
    }
