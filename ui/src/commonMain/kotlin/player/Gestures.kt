package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.Gesture
import io.gitlab.marcosfariasdev.tyba.core.library.GestureSettings

internal enum class DragKind { ENTER_FULLSCREEN, EXIT_FULLSCREEN, VOLUME }

// why: null leaves the drag unconsumed, so outside fullscreen a downward drag still scrolls the page under the video
internal fun dragKind(g: GestureSettings, fullscreen: Boolean, startX: Float, width: Float, upwardDy: Float): DragKind? = when {
    !fullscreen -> if (upwardDy < 0 && g.on(Gesture.SWIPE_UP_FULLSCREEN)) DragKind.ENTER_FULLSCREEN else null
    startX > width / 2 && g.on(Gesture.DRAG_VOLUME) -> DragKind.VOLUME
    upwardDy > 0 && g.on(Gesture.SWIPE_DOWN_EXIT_FULLSCREEN) -> DragKind.EXIT_FULLSCREEN
    else -> null
}

private val SWIPE_DISTANCE = 48.dp

// why: touch only, so a mouse drag on the desktop video keeps doing nothing
@Composable
internal fun Modifier.playerGestures(
    settings: GestureSettings,
    fullscreen: Boolean,
    setFullscreen: (Boolean) -> Unit,
    onVolumeByHeightFraction: (Float) -> Unit,
    onVolumeEnd: () -> Unit,
): Modifier {
    val s by rememberUpdatedState(settings)
    val full by rememberUpdatedState(fullscreen)
    val toggle by rememberUpdatedState(setFullscreen)
    val volume by rememberUpdatedState(onVolumeByHeightFraction)
    val volumeEnd by rememberUpdatedState(onVolumeEnd)
    if (!settings.enabled) return this
    return pointerInput(Unit) {
        val swipe = SWIPE_DISTANCE.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type != PointerType.Touch) return@awaitEachGesture
            var kind: DragKind? = null
            val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                kind = dragKind(s, full, down.position.x, size.width.toFloat(), over)
                if (kind != null) change.consume()
            } ?: return@awaitEachGesture
            var total = start.position.y - down.position.y
            if (kind == DragKind.VOLUME) volume(-total / size.height)
            verticalDrag(start.id) { c ->
                val dy = c.position.y - c.previousPosition.y
                total += dy
                if (kind == DragKind.VOLUME) volume(-dy / size.height)
                c.consume()
            }
            when (kind) {
                DragKind.ENTER_FULLSCREEN -> if (total < -swipe) toggle(true)
                DragKind.EXIT_FULLSCREEN -> if (total > swipe) toggle(false)
                DragKind.VOLUME -> volumeEnd()
                null -> {}
            }
        }
    }
}
