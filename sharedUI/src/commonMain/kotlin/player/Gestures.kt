package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.GestureSettings
import kotlin.math.abs

internal enum class DragKind { ENTER_FULLSCREEN, EXIT_FULLSCREEN, MINIMIZE, BRIGHTNESS, VOLUME }

// why: in fullscreen each third of the width has one drag, so a third whose gesture is off does nothing rather than turning into its neighbour's
// why: null leaves the drag unconsumed, so with minimize off a downward drag still scrolls the page under the video
internal fun dragKind(g: GestureSettings, fullscreen: Boolean, startX: Float, width: Float, dy: Float): DragKind? = when {
    !fullscreen -> when {
        dy < 0 && g.on(Gesture.SWIPE_UP_FULLSCREEN) -> DragKind.ENTER_FULLSCREEN
        dy > 0 && g.on(Gesture.SWIPE_DOWN_MINIMIZE) -> DragKind.MINIMIZE
        else -> null
    }

    startX < width / 3 -> if (g.on(Gesture.DRAG_BRIGHTNESS)) DragKind.BRIGHTNESS else null

    startX > width * 2 / 3 -> if (g.on(Gesture.DRAG_VOLUME)) DragKind.VOLUME else null

    dy > 0 && g.on(Gesture.SWIPE_DOWN_EXIT_FULLSCREEN) -> DragKind.EXIT_FULLSCREEN

    else -> null
}

private val SWIPE_DISTANCE = 48.dp
private const val PINCH_IN_THRESHOLD = 1.18f
private const val PINCH_OUT_THRESHOLD = 0.85f

// why: touch only, so a mouse drag on the desktop video keeps doing nothing
@Composable
internal fun Modifier.playerGestures(
    settings: GestureSettings,
    fullscreen: Boolean,
    setFullscreen: (Boolean) -> Unit,
    onMinimize: () -> Unit,
    onVolumeByHeightFraction: (Float) -> Unit,
    onBrightnessByHeightFraction: (Float) -> Unit,
    onLevelEnd: () -> Unit,
    locked: Boolean = false,
): Modifier {
    val s by rememberUpdatedState(settings)
    val full by rememberUpdatedState(fullscreen)
    val isLocked by rememberUpdatedState(locked)
    val toggle by rememberUpdatedState(setFullscreen)
    val minimize by rememberUpdatedState(onMinimize)
    val volume by rememberUpdatedState(onVolumeByHeightFraction)
    val brightness by rememberUpdatedState(onBrightnessByHeightFraction)
    val levelEnd by rememberUpdatedState(onLevelEnd)
    if (!settings.enabled || locked) return this
    return pointerInput(Unit) {
        val swipe = SWIPE_DISTANCE.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type != PointerType.Touch || isLocked) return@awaitEachGesture
            var kind: DragKind? = null
            val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                kind = dragKind(s, full, down.position.x, size.width.toFloat(), over)
                if (kind != null) change.consume()
            } ?: return@awaitEachGesture
            val level = when (kind) {
                DragKind.VOLUME -> volume
                DragKind.BRIGHTNESS -> brightness
                else -> null
            }
            var total = start.position.y - down.position.y
            level?.invoke(-total / size.height)
            verticalDrag(start.id) { c ->
                val dy = c.position.y - c.previousPosition.y
                total += dy
                level?.invoke(-dy / size.height)
                c.consume()
            }
            when (kind) {
                DragKind.ENTER_FULLSCREEN -> if (total < -swipe) toggle(true)
                DragKind.EXIT_FULLSCREEN -> if (total > swipe) toggle(false)
                DragKind.MINIMIZE -> if (total > swipe) minimize()
                DragKind.VOLUME, DragKind.BRIGHTNESS -> levelEnd()
                null -> {}
            }
        }
    }
}

/** Pinch gesture on touch to switch between Fit and Fill. */
@Composable
internal fun Modifier.playerPinchZoom(
    enabled: Boolean,
    locked: Boolean,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
): Modifier {
    val isEnabled by rememberUpdatedState(enabled)
    val isLocked by rememberUpdatedState(locked)
    val zoomIn by rememberUpdatedState(onZoomIn)
    val zoomOut by rememberUpdatedState(onZoomOut)
    if (!enabled || locked) return this
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type != PointerType.Touch || !isEnabled || isLocked) return@awaitEachGesture
            var zoom = 1f
            var fired = false
            do {
                val event = awaitPointerEvent()
                val touchCount = event.changes.count { it.pressed && it.type == PointerType.Touch }
                if (touchCount >= 2) {
                    val step = event.calculateZoom()
                    if (step != 1f) {
                        zoom *= step
                        event.changes.forEach { it.consume() }
                        if (!fired && zoom >= PINCH_IN_THRESHOLD) {
                            fired = true
                            zoomIn()
                        } else if (!fired && zoom <= PINCH_OUT_THRESHOLD) {
                            fired = true
                            zoomOut()
                        }
                    }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}

/** Press-and-hold gesture on touch to speed up temporarily until released. */
@Composable
internal fun Modifier.playerHoldSpeed(
    enabled: Boolean,
    locked: Boolean,
    onStart: () -> Unit,
    onEnd: () -> Unit,
): Modifier {
    val isEnabled by rememberUpdatedState(enabled)
    val isLocked by rememberUpdatedState(locked)
    val start by rememberUpdatedState(onStart)
    val end by rememberUpdatedState(onEnd)
    if (!enabled || locked) return this
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type != PointerType.Touch || !isEnabled || isLocked) return@awaitEachGesture
            val slop = viewConfiguration.touchSlop
            var active = false
            try {
                val releasedBeforeHold = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    var cancelled = false
                    while (!cancelled) {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } > 1) {
                            cancelled = true
                        } else {
                            val primary = event.changes.firstOrNull { it.id == down.id }
                            if (primary == null || !primary.pressed || primary.isConsumed) {
                                cancelled = true
                            } else {
                                val dx = abs(primary.position.x - down.position.x)
                                val dy = abs(primary.position.y - down.position.y)
                                if (dx > slop || dy > slop) cancelled = true
                            }
                        }
                    }
                    true
                }
                if (releasedBeforeHold == null && isEnabled && !isLocked) {
                    active = true
                    start()
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            } finally {
                if (active) end()
            }
        }
    }
}
