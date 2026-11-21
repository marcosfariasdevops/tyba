package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.ui.LocalAccessibility
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal fun formatTime(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000)
    val h = s / 3600
    val m = (s / 60) % 60
    val sec = s % 60
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
    else "$m:${sec.toString().padStart(2, '0')}"
}

/** [chapters] must be sorted by start. */
internal fun chapterAt(positionMillis: Long, chapters: List<Chapter>): Chapter? =
    chapters.lastOrNull { it.startSeconds * 1000 <= positionMillis }

/** The chapters' [starts] (fractions of the bar, any order) as contiguous (from, to) spans covering 0..1; starts at or past an end are dropped. */
internal fun chapterSpans(starts: List<Float>): List<Pair<Float, Float>> {
    val cuts = (listOf(0f, 1f) + starts.filter { it > 0f && it < 1f }).distinct().sorted()
    return cuts.zipWithNext()
}

internal fun segmentAt(positionMillis: Long, segments: List<Segment>): Segment? =
    segments.firstOrNull { positionMillis >= it.startSeconds * 1000 && positionMillis < it.endSeconds * 1000 }

internal fun segmentColor(c: SegmentCategory): Color = when (c) {
    SegmentCategory.SPONSOR -> Color(0xFF00D400)
    SegmentCategory.INTRO -> Color(0xFF00FFFF)
    SegmentCategory.OUTRO -> Color(0xFF0202ED)
    SegmentCategory.SELFPROMO -> Color(0xFFFFFF00)
    SegmentCategory.INTERACTION -> Color(0xFFCC00FF)
    SegmentCategory.PREVIEW -> Color(0xFF008FD6)
    SegmentCategory.FILLER -> Color(0xFF7300FF)
}

internal fun segmentLabel(c: SegmentCategory): StringResource = when (c) {
    SegmentCategory.SPONSOR -> Res.string.segment_sponsor
    SegmentCategory.INTRO -> Res.string.segment_intro
    SegmentCategory.OUTRO -> Res.string.segment_outro
    SegmentCategory.SELFPROMO -> Res.string.segment_selfpromo
    SegmentCategory.INTERACTION -> Res.string.segment_interaction
    SegmentCategory.PREVIEW -> Res.string.segment_preview
    SegmentCategory.FILLER -> Res.string.segment_filler
}

@Composable
fun SeekBar(
    positionMillis: Long,
    durationMillis: Long?,
    bufferedMillis: Long,
    chapters: List<Chapter>,
    segments: List<Segment>,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    seekableStartMillis: Long = 0,
    compact: Boolean = false,
    segmentColors: Map<SegmentCategory, Long> = emptyMap(),
    marks: List<Long> = emptyList(),
) {
    val end = durationMillis ?: 0
    val range = (end - seekableStartMillis).coerceAtLeast(0)
    val enabled = range > 0
    fun frac(ms: Long) = if (enabled) ((ms - seekableStartMillis).toFloat() / range).coerceIn(0f, 1f) else 0f
    fun msAt(f: Float) = seekableStartMillis + (f.coerceIn(0f, 1f) * range).toLong()

    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var hoverFraction by remember { mutableStateOf<Float?>(null) }
    var widthPx by remember { mutableStateOf(0) }
    val shown = dragFraction ?: frac(positionMillis)

    val inactive = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
    val buffered = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f)
    val played = MaterialTheme.colorScheme.primary
    val markColor = MaterialTheme.colorScheme.tertiary
    val accessibility = LocalAccessibility.current
    val desc = stringResource(Res.string.seekbar_description)
    val state = stringResource(Res.string.a11y_sr_seek_state, formatTime(positionMillis - seekableStartMillis), formatTime(range))

    var m = modifier.fillMaxWidth().height(if (compact) 4.dp else 32.dp)
    if (!compact) {
        m = m.semantics {
            contentDescription = desc
            stateDescription = state
            progressBarRangeInfo = ProgressBarRangeInfo(
                (positionMillis - seekableStartMillis).coerceIn(0, range).toFloat(), 0f..range.toFloat().coerceAtLeast(1f),
            )
            setProgress { target -> if (enabled) onSeek(seekableStartMillis + target.toLong().coerceIn(0, range)); enabled }
        }
            .pointerInput(enabled) {
                if (enabled) detectTapGestures { onSeek(msAt(it.x / size.width)) }
            }
            // why: desktop has no drag to preview with, so hovering shows the same time and chapter label
            .pointerInput(enabled) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        hoverFraction = when (e.type) {
                            PointerEventType.Exit -> null
                            PointerEventType.Enter, PointerEventType.Move ->
                                if (enabled && e.changes.first().type == PointerType.Mouse) (e.changes.first().position.x / size.width).coerceIn(0f, 1f) else null
                            else -> hoverFraction
                        }
                    }
                }
            }
            .pointerInput(enabled) {
                if (enabled) detectHorizontalDragGestures(
                    onDragStart = { dragFraction = (it.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { dragFraction?.let { f -> onSeek(msAt(f)) }; dragFraction = null },
                    onDragCancel = { dragFraction = null },
                ) { change, delta ->
                    change.consume()
                    dragFraction = ((dragFraction ?: 0f) + delta / size.width).coerceIn(0f, 1f)
                }
            }
    }

    Box(m) {
        Canvas(Modifier.fillMaxWidth().height(if (compact) 4.dp else 32.dp)) {
            widthPx = size.width.toInt()
            val w = size.width
            val hover = dragFraction ?: hoverFraction
            val spans = if (enabled) chapterSpans(chapters.map { frac((it.startSeconds * 1000).toLong()) }) else listOf(0f to 1f)
            val gapPx = 4.dp.toPx()
            spans.forEachIndexed { i, (a, b) ->
                // why: the hovered chapter grows, so the span a click lands in is plain before it is clicked
                val h = (if (compact) 2.dp else if (hover != null && hover >= a && hover <= b) 8.dp else 4.dp).toPx()
                val y = (size.height - h) / 2
                val x0 = a * w + if (i > 0) gapPx / 2 else 0f
                val x1 = b * w - if (i < spans.lastIndex) gapPx / 2 else 0f
                if (x1 <= x0) return@forEachIndexed
                val track = Path().apply { addRoundRect(RoundRect(x0, y, x1, y + h, CornerRadius(h / 2))) }
                clipPath(track) {
                    fun bar(from: Float, to: Float, c: Color) {
                        val l = maxOf(from * w, x0); val r = minOf(to * w, x1)
                        if (r > l) drawRect(c, Offset(l, y), Size(r - l, h))
                    }
                    bar(0f, 1f, inactive)
                    if (enabled) {
                        bar(0f, frac(bufferedMillis), buffered)
                        bar(0f, shown, played)
                        // why: a segment that crosses a chapter boundary is drawn in each span it covers, so its colour, not a gap, marks it
                        if (durationMillis != null) segments.forEach {
                            bar(frac((it.startSeconds * 1000).toLong()), frac((it.endSeconds * 1000).toLong()), segmentColors[it.category]?.let(::Color) ?: accessibility.correct(segmentColor(it.category)))
                        }
                    }
                }
            }
            // why: a bookmark is a thin tick taller than the track, so it reads on any chapter span and under the played colour
            if (enabled && !compact) marks.forEach {
                val x = frac(it) * w
                drawRoundRect(markColor, Offset(x - 1.5.dp.toPx(), size.height / 2 - 7.dp.toPx()), Size(3.dp.toPx(), 14.dp.toPx()), CornerRadius(1.5.dp.toPx()))
            }
            if (enabled && !compact) drawCircle(played, 6.dp.toPx(), Offset(shown * w, size.height / 2))
        }
        val d = dragFraction ?: hoverFraction
        if (d != null && widthPx > 0) {
            val ms = msAt(d)
            val parts = listOfNotNull(
                formatTime(ms),
                chapterAt(ms, chapters)?.title,
                segmentAt(ms, segments)?.let { stringResource(segmentLabel(it.category)) },
            )
            Text(
                parts.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // why: centred on the pointer but kept inside the bar, so long chapter names and the last chapter never spill past the player
                modifier = Modifier.align(Alignment.TopStart).layout { measurable, constraints ->
                    val label = measurable.measure(constraints.copy(minWidth = 0, maxWidth = widthPx))
                    layout(widthPx, label.height) {
                        val x = (d * widthPx - label.width / 2f).roundToInt().coerceIn(0, widthPx - label.width)
                        label.place(x, (-20).dp.roundToPx())
                    }
                },
            )
        }
    }
}
