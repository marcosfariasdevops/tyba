package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import kotlinx.coroutines.delay

/** How long the player waits with the plain spinner before the logo starts bouncing. */
internal const val BOUNCE_AFTER_MILLIS = 3_000L

// why: the waiting logo changes to the next of these fixed hues at each wall it hits, a toy that stays the same in every theme
internal val BounceColors = listOf(Color(0xFF8B7BFF), Color(0xFFFF5252), Color(0xFF4CAF50), Color(0xFFFFC107), Color(0xFF29B6F6), Color(0xFFEC407A))

/** A bouncing box: top-left corner [x], [y] and velocity [vx], [vy] in px/s, plus the index of its colour. */
internal data class Bounce(val x: Float, val y: Float, val vx: Float, val vy: Float, val color: Int = 0)

/** Moves [s] for [dt] seconds inside a [w] by [h] area for a [bw] by [bh] box, reflecting off each edge it reaches and stepping the colour once per step that hit one. */
internal fun stepBounce(s: Bounce, dt: Float, w: Float, h: Float, bw: Float, bh: Float, colors: Int): Bounce {
    val maxX = (w - bw).coerceAtLeast(0f)
    val maxY = (h - bh).coerceAtLeast(0f)
    var x = s.x + s.vx * dt
    var y = s.y + s.vy * dt
    var vx = s.vx
    var vy = s.vy
    var hit = false
    if (x < 0f) {
        x = 0f
        vx = -vx
        hit = true
    } else if (x > maxX) {
        x = maxX
        vx = -vx
        hit = true
    }
    if (y < 0f) {
        y = 0f
        vy = -vy
        hit = true
    } else if (y > maxY) {
        y = maxY
        vy = -vy
        hit = true
    }
    return Bounce(x, y, vx, vy, if (hit) (s.color + 1) % colors else s.color)
}

/**
 * The player's wait indicator: the spinner, replaced by the tyba logo bouncing around the video area once the wait passes [BOUNCE_AFTER_MILLIS].
 * Leaving the composition resets the wait, and reduce motion keeps the spinner.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlayerLoading(modifier: Modifier = Modifier) {
    val reduce = reduceMotion()
    var bouncing by remember { mutableStateOf(false) }
    LaunchedEffect(reduce) {
        if (!reduce) {
            delay(BOUNCE_AFTER_MILLIS)
            bouncing = true
        }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (!bouncing || reduce) {
            LoadingIndicator(Modifier.align(Alignment.Center).testTag("player-spinner"))
            return@BoxWithConstraints
        }
        val density = LocalDensity.current
        val side = with(density) { 56.dp.toPx() }
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        val speed = with(density) { Offset(150.dp.toPx(), 110.dp.toPx()) }
        var state by remember { mutableStateOf(Bounce(w * 0.3f, h * 0.3f, speed.x, speed.y)) }
        LaunchedEffect(w, h) {
            var last = 0L
            while (true) {
                withFrameNanos { now ->
                    // why: a long frame (window drag, GC) would otherwise throw the logo across the area in one step
                    val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                    last = now
                    state = stepBounce(state, dt, w, h, side, side, BounceColors.size)
                }
            }
        }
        val color = BounceColors[state.color]
        Canvas(Modifier.fillMaxSize().testTag("player-bounce")) {
            val at = Offset(state.x, state.y)
            drawRoundRect(color, at, Size(side, side), CornerRadius(side * 0.23f))
            val p = Path().apply {
                moveTo(at.x + side * 0.41f, at.y + side * 0.33f)
                lineTo(at.x + side * 0.68f, at.y + side * 0.5f)
                lineTo(at.x + side * 0.41f, at.y + side * 0.67f)
                close()
            }
            drawPath(p, Color.White)
        }
    }
}
