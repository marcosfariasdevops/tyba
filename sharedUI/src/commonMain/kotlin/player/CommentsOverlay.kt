package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.DanmakuItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.DanmakuLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.TimedCommentsTrack
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.toDanmaku
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

@Stable
private class DanmakuClock {
    var now by mutableLongStateOf(0L)
    var fed = 0L
    var started = false
}

/**
 * Bilibili-style comments drawn over the picture. Exactly one of [track] (VOD) and [chat] (live) is set.
 * Pointer-transparent and hidden from screen readers (the side panel list serves them); frozen while paused.
 */
@Composable
internal fun CommentsOverlay(track: TimedCommentsTrack?, chat: ChatState?, es: EngineState, modifier: Modifier = Modifier) {
    if (reduceMotion()) {
        LatestComments(track, chat, es, modifier)
        return
    }
    val density = LocalDensity.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    val fontSp = max(14f, size.height / density.density / 20f)
    val style = MaterialTheme.typography.titleMedium.copy(
        fontSize = fontSp.sp,
        color = Color.White,
        shadow = Shadow(Color.Black, Offset(1f, 1f), 3f),
    )
    val measurer = rememberTextMeasurer(cacheSize = 128)
    val lineHeight = with(density) { (fontSp * 1.4f).sp.toPx() }
    val lanes = floor(size.height * 0.75f / lineHeight).toInt()
    val layout = remember(lanes, size.width) { DanmakuLayout(max(lanes, 1), size.width.toFloat()) }
    val clock = remember(layout) { DanmakuClock() }
    val engine by rememberUpdatedState(es)
    val live = chat != null
    // why: a pause or a seek while paused must move the clock, but the frame loop below only runs while playing
    val syncKey = if (es.playing) -1L else es.positionMillis

    fun width(text: String) = measurer.measure(text, style).size.width.toFloat()
    fun resync(position: Long) {
        layout.reset()
        clock.now = position
        clock.fed = position
        clock.started = true
    }

    LaunchedEffect(layout, track, es.playing, syncKey) {
        if (track != null) {
            val pos = engine.positionMillis
            if (!clock.started || abs(pos - clock.now) > 2_000) {
                resync(pos)
            } else if (!engine.playing) {
                clock.now = pos
            }
        }
        if (!engine.playing || size.width == 0) return@LaunchedEffect
        var prev = withFrameMillis { it }
        while (true) {
            val frame = withFrameMillis { it }
            val s = engine
            if (track != null) {
                if (abs(s.positionMillis - clock.now) > 2_000) {
                    resync(s.positionMillis)
                } // shortcut: the clock free-runs between engine reports (no drift correction under 2 s), fine for comments
                else if (!s.buffering) {
                    clock.now += ((frame - prev) * s.speed).toLong()
                }
                track.between(clock.fed / 1000.0, clock.now / 1000.0).forEach {
                    val ms = (it.atSeconds * 1000).toLong()
                    layout.place(DanmakuItem(it.id, it.text, ms, it.color, it.position, width(it.text)))
                }
                clock.fed = clock.now
            } else {
                clock.now = frame
            }
            prev = frame
        }
    }
    if (chat != null) {
        LaunchedEffect(layout, chat) {
            var seen = chat.messages.lastOrNull()?.id
            snapshotFlow { chat.messages }.collect { all ->
                val i = all.indexOfLast { it.id == seen }
                val fresh = if (seen == null || i < 0) all else all.drop(i + 1)
                seen = all.lastOrNull()?.id
                fresh.takeLast(20).forEach { m ->
                    val d = m.toDanmaku(clock.now, 0f)
                    layout.place(d.copy(widthPx = width(d.text)))
                }
            }
        }
    }

    Canvas(modifier.fillMaxSize().clipToBounds().onSizeChanged { size = it }.clearAndSetSemantics {}) {
        val now = clock.now
        layout.visible(now).forEach { p ->
            val lr = measurer.measure(p.item.text, style)
            val x = if (p.item.position == CommentPosition.SCROLL) layout.xOf(p, now) else (size.width - lr.size.width) / 2f
            drawText(lr, parseChatColor(p.item.color) ?: Color.White, Offset(x, p.lane * lineHeight), alpha = 0.9f)
        }
    }
}

/** Reduce motion: the latest 3 comments as still lines at the top, gone after 4 s. */
@Composable
private fun LatestComments(track: TimedCommentsTrack?, chat: ChatState?, es: EngineState, modifier: Modifier) {
    var lines by remember { mutableStateOf(emptyList<Pair<String, Color>>()) }
    if (track != null) {
        DisposableEffect(track, es.positionMillis / 1000) {
            val t = es.positionMillis / 1000.0
            lines = track.upTo(t, 3).filter { t - it.atSeconds <= 4 }.map { it.text to (parseChatColor(it.color) ?: Color.White) }
            onDispose {}
        }
    }
    if (chat != null) {
        LaunchedEffect(chat.messages.lastOrNull()?.id) {
            lines = chat.messages.takeLast(3).map { m -> m.toDanmaku(0, 0f).let { it.text to (parseChatColor(it.color) ?: Color.White) } }
            delay(4_000)
            lines = emptyList()
        }
    }
    Box(modifier.fillMaxSize().clearAndSetSemantics {}) {
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
            lines.forEach { (t, c) ->
                Text(t, color = c, style = MaterialTheme.typography.titleMedium.copy(shadow = Shadow(Color.Black, Offset(1f, 1f), 3f)), maxLines = 1)
            }
        }
    }
}
