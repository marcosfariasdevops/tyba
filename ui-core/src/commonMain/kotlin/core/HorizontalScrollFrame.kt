package io.gitlab.marcosfariasdev.tyba.sharedui.core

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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.row_scroll_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.row_scroll_forward
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

val WheelStep: Dp = 64.dp

// why: a horizontal delta (trackpad swipe, tilt wheel) always goes to the row, a vertical one only with Shift; else the event belongs to the page.
fun horizontalWheelDelta(delta: Offset, shift: Boolean, stepPx: Float): Float? = when {
    abs(delta.x) > abs(delta.y) -> delta.x * stepPx
    shift && delta.y != 0f -> delta.y * stepPx
    else -> null
}

fun edgeButtons(hovered: Boolean, canBack: Boolean, canForward: Boolean): Pair<Boolean, Boolean> = Pair(hovered && canBack, hovered && canForward)

// why: one viewport, so the next unseen card lands at the start.
fun pageDistance(viewportPx: Int): Float = viewportPx.toFloat()

/** Lets a mouse scroll the row [content] of [state] by wheel, drag and, unless [buttons] is false because they would cover a short row, the buttons at its edges. */
@Composable
fun HorizontalScrollFrame(state: ScrollableState, modifier: Modifier = Modifier, buttons: Boolean = true, content: @Composable () -> Unit) {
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
        val (back, forward) = edgeButtons(hovered && buttons, state.canScrollBackward, state.canScrollForward)
        if (back) {
            Box(Modifier.align(Alignment.CenterStart).padding(horizontal = Spacing.xs)) {
                Tip(stringResource(CoreRes.string.row_scroll_back)) {
                    FilledTonalIconButton({ scope.launch { state.animateScrollBy(-pageDistance(width)) } }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(CoreRes.string.row_scroll_back))
                    }
                }
            }
        }
        if (forward) {
            Box(Modifier.align(Alignment.CenterEnd).padding(horizontal = Spacing.xs)) {
                Tip(stringResource(CoreRes.string.row_scroll_forward)) {
                    FilledTonalIconButton({ scope.launch { state.animateScrollBy(pageDistance(width)) } }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(CoreRes.string.row_scroll_forward))
                    }
                }
            }
        }
    }
}
