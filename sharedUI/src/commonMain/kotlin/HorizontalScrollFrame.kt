package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.row_scroll_back
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.row_scroll_forward
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/** The step one wheel notch moves a row, as a desktop list scrolls by. */
internal val WheelStep: Dp = 64.dp

/**
 * The row's share of a wheel event, in pixels (positive scrolls forward), or null when the event belongs to the page: a horizontal delta
 * (trackpad swipe, tilt wheel) always goes to the row, a vertical one only with Shift held. [delta] is the event's scrollDelta, [stepPx] one notch.
 */
internal fun horizontalWheelDelta(delta: Offset, shift: Boolean, stepPx: Float): Float? = when {
    abs(delta.x) > abs(delta.y) -> delta.x * stepPx
    shift && delta.y != 0f -> delta.y * stepPx
    else -> null
}

/** Which edge buttons show: none without a hovering mouse; back only when the row can scroll backward, forward only when it can scroll forward. */
internal fun edgeButtons(hovered: Boolean, canBack: Boolean, canForward: Boolean): Pair<Boolean, Boolean> = Pair(hovered && canBack, hovered && canForward)

/** How far an edge button pages: one viewport, so the next unseen card lands at the start. */
internal fun pageDistance(viewportPx: Int): Float = viewportPx.toFloat()

/**
 * A horizontal lazy row ([content], built on [state]) that a mouse can scroll: wheel and trackpad per [horizontalWheelDelta], click-and-drag,
 * and on hover round back/forward buttons at its edges. Touch input goes to the row untouched.
 */
@Composable
internal fun HorizontalScrollFrame(state: ScrollableState, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var width by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val stepPx = with(LocalDensity.current) { WheelStep.toPx() }
    val slop = LocalViewConfiguration.current.touchSlop
    Box(
        modifier.fillMaxWidth().onSizeChanged { width = it.width }.hoverable(interaction).pointerInput(state, stepPx, slop) {
            awaitPointerEventScope {
                var dragging = false
                var travelled = 0f
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val first = event.changes.firstOrNull() ?: continue
                    when (event.type) {
                        PointerEventType.Scroll -> {
                            val px = horizontalWheelDelta(first.scrollDelta, event.keyboardModifiers.isShiftPressed, stepPx)
                            val moves = px != null && if (px > 0f) state.canScrollForward else state.canScrollBackward
                            if (px != null && moves) {
                                state.dispatchRawDelta(px)
                                event.changes.forEach(PointerInputChange::consume)
                            }
                        }

                        PointerEventType.Press -> {
                            dragging = false
                            travelled = 0f
                        }

                        PointerEventType.Move -> if (first.type == PointerType.Mouse && event.buttons.isPrimaryPressed && first.pressed) {
                            val dx = first.positionChange().x
                            if (dragging) {
                                state.dispatchRawDelta(-dx)
                                first.consume()
                            } else {
                                travelled += dx
                                if (abs(travelled) > slop) {
                                    dragging = true
                                    state.dispatchRawDelta(-dx)
                                    first.consume()
                                }
                            }
                        }

                        PointerEventType.Release -> {
                            if (dragging) first.consume()
                            dragging = false
                        }
                    }
                }
            }
        },
    ) {
        content()
        val (back, forward) = edgeButtons(hovered, state.canScrollBackward, state.canScrollForward)
        if (back) {
            FilledTonalIconButton({ scope.launch { state.animateScrollBy(-pageDistance(width)) } }, Modifier.align(Alignment.CenterStart).padding(horizontal = Spacing.xs)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(Res.string.row_scroll_back))
            }
        }
        if (forward) {
            FilledTonalIconButton({ scope.launch { state.animateScrollBy(pageDistance(width)) } }, Modifier.align(Alignment.CenterEnd).padding(horizontal = Spacing.xs)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(Res.string.row_scroll_forward))
            }
        }
    }
}
