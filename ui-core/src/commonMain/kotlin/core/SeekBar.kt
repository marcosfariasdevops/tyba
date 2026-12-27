package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentMoment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SeekPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.commentMoments
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.heatCurve
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_sr_seek_state
import io.gitlab.marcosfariasdev.tyba.uicore.resources.seekbar_description
import io.gitlab.marcosfariasdev.tyba.uicore.resources.seekbar_moment
import io.gitlab.marcosfariasdev.tyba.uicore.resources.segment_filler
import io.gitlab.marcosfariasdev.tyba.uicore.resources.segment_interaction
import io.gitlab.marcosfariasdev.tyba.uicore.resources.segment_intro
import io.gitlab.marcosfariasdev.tyba.uicore.resources.segment_outro
import io.gitlab.marcosfariasdev.tyba.uicore.resources.segment_preview
import io.gitlab.marcosfariasdev.tyba.uicore.resources.segment_recap
import io.gitlab.marcosfariasdev.tyba.uicore.resources.segment_selfpromo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.segment_sponsor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Instant

private val HEAT_HEIGHT = 38.dp
private val HEAT_REACH = 12.dp
private const val HEAT_BINS = 160
private const val HEAT_SLOTS = 120
private const val HEAT_MILLIS = 150
private const val HEAT_PLAYED_ALPHA = 0.55f
private val CARD_MAX_WIDTH = 320.dp
private val FRAME_WIDTH = 160.dp
private val FRAME_MAX_HEIGHT = 120.dp

// why: the time label is about 20 dp tall and ends 4 dp above the bar, so the frame stands 4 dp above it
private val FRAME_LIFT = 28.dp

/** The track, and the span of it under the pointer. */
private val TRACK_HEIGHT = 6.dp
private val TRACK_HEIGHT_HOVERED = 10.dp
private val HANDLE = DpSize(4.dp, 28.dp)

/** The chapter playing, or the whole track without chapters, and the space the track leaves around the handle. */
private val TRACK_HEIGHT_PLAYING = 12.dp
private val HANDLE_GAP = 4.dp

/** The same on a [SeekBar] that is large. */
private val TRACK_HEIGHT_LARGE = 8.dp
private val HANDLE_LARGE = DpSize(4.dp, 24.dp)

/** The size [frame] takes above the bar: [FRAME_WIDTH] wide, or [FRAME_MAX_HEIGHT] tall for a portrait video, at the frame's own aspect. */
fun frameSize(width: Int, height: Int): DpSize {
    val ratio = width.toFloat() / height.coerceAtLeast(1)
    return if (ratio >= FRAME_WIDTH / FRAME_MAX_HEIGHT) DpSize(FRAME_WIDTH, FRAME_WIDTH / ratio) else DpSize(FRAME_MAX_HEIGHT * ratio, FRAME_MAX_HEIGHT)
}

/** The pointed time's frame, above the time label, centred on the pointer but kept inside the bar like the label. */
@Composable
private fun FrameCard(frame: ImageBitmap, fraction: Float, widthPx: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier.testTag("seek-frame").layout { measurable, constraints ->
            val card = measurable.measure(constraints.copy(minWidth = 0, maxWidth = widthPx, minHeight = 0, maxHeight = Constraints.Infinity))
            layout(widthPx, 0) {
                val x = (fraction * widthPx - card.width / 2f).roundToInt().coerceIn(0, (widthPx - card.width).coerceAtLeast(0))
                card.place(x, -card.height - FRAME_LIFT.roundToPx())
            }
        },
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
    ) {
        Image(frame, null, Modifier.size(frameSize(frame.width, frame.height)).testTag("seek-frame-image"), contentScale = ContentScale.Crop)
    }
}

/** The moment whose place on the bar (of [widthPx]) is within [reachPx] of [fraction], the closest one; [frac] gives a time's fraction of the bar. */
fun nearestMoment(moments: List<CommentMoment>, fraction: Float, widthPx: Float, reachPx: Float, frac: (Long) -> Float): CommentMoment? = moments.minByOrNull { abs(frac(it.ms) - fraction) * widthPx }?.takeIf { abs(frac(it.ms) - fraction) * widthPx <= reachPx }

/** What [moment]'s comments say, above the bar in place of the time label: its time and count, then up to 3 comments. */
@Composable
private fun MomentCard(moment: CommentMoment, fraction: Float, widthPx: Int, modifier: Modifier = Modifier, source: String? = null) {
    val density = LocalDensity.current
    val maxWidth = with(density) { CARD_MAX_WIDTH.roundToPx() }
    val lift = with(density) { (HEAT_HEIGHT - 10.dp).roundToPx() }
    Surface(
        modifier.testTag("seek-moment").layout { measurable, constraints ->
            // why: the bar is 32 dp tall; the card opens above it and takes the height its comments need
            val card = measurable.measure(constraints.copy(minWidth = 0, maxWidth = minOf(maxWidth, widthPx), minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
            layout(widthPx, 0) {
                val x = (fraction * widthPx - card.width / 2f).roundToInt().coerceIn(0, (widthPx - card.width).coerceAtLeast(0))
                card.place(x, -card.height - lift)
            }
        },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                pluralStringResource(CoreRes.plurals.seekbar_moment, moment.comments.size, formatTime(moment.ms), moment.comments.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            moment.comments.take(3).forEach { c ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Avatar(c.author?.name.orEmpty(), c.author?.avatar, 20.dp, source = source)
                    Column {
                        Text(c.author?.name.orEmpty(), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

fun formatRemainingTime(positionMillis: Long, durationMillis: Long?): String = "-${formatTime(((durationMillis ?: 0L) - positionMillis).coerceAtLeast(0L))}"

fun formatEndsAt(
    positionMillis: Long,
    durationMillis: Long?,
    speed: Float,
    nowWallClockMillis: Long = Clock.System.now().toEpochMilliseconds(),
    offsetMillis: Int = TimeZone.currentSystemDefault().offsetAt(Instant.fromEpochMilliseconds(nowWallClockMillis)).totalSeconds * 1000,
): String? {
    if (durationMillis == null || durationMillis <= 0L) return null
    val remainingMediaMs = (durationMillis - positionMillis).coerceAtLeast(0L)
    val safeSpeed = speed.coerceAtLeast(0.25f)
    val remainingRealMs = (remainingMediaMs / safeSpeed).toLong()
    val endLocalMillis = nowWallClockMillis + remainingRealMs + offsetMillis
    val totalMinutes = endLocalMillis.floorDiv(60_000L).mod(24 * 60)
    val hour = totalMinutes / 60
    val minute = totalMinutes % 60
    return "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
}

/** [chapters] must be sorted by start. */
fun chapterAt(positionMillis: Long, chapters: List<Chapter>): Chapter? = chapters.lastOrNull { it.startSeconds * 1000 <= positionMillis }

/** The chapters' [starts] (fractions of the bar, any order) as contiguous (from, to) spans covering 0..1; starts at or past an end are dropped. */
fun chapterSpans(starts: List<Float>): List<Pair<Float, Float>> {
    val cuts = (listOf(0f, 1f) + starts.filter { it > 0f && it < 1f }).distinct().sorted()
    return cuts.zipWithNext()
}

fun segmentAt(positionMillis: Long, segments: List<Segment>): Segment? = segments.firstOrNull { positionMillis >= it.startSeconds * 1000 && positionMillis < it.endSeconds * 1000 }

// why: SponsorBlock's own category colours, so the bar reads the same as its site and browser extension
fun segmentColor(c: SegmentCategory): Color = Color(
    when (c) {
        SegmentCategory.SPONSOR -> 0xFF00D400
        SegmentCategory.INTRO -> 0xFF00FFFF
        SegmentCategory.OUTRO -> 0xFF0202ED
        SegmentCategory.SELFPROMO -> 0xFFFFFF00
        SegmentCategory.INTERACTION -> 0xFFCC00FF
        SegmentCategory.PREVIEW -> 0xFF008FD6
        SegmentCategory.FILLER -> 0xFF7300FF
        SegmentCategory.RECAP -> 0xFFFF7F50
    },
)

fun segmentLabel(c: SegmentCategory): StringResource = when (c) {
    SegmentCategory.SPONSOR -> CoreRes.string.segment_sponsor
    SegmentCategory.INTRO -> CoreRes.string.segment_intro
    SegmentCategory.OUTRO -> CoreRes.string.segment_outro
    SegmentCategory.SELFPROMO -> CoreRes.string.segment_selfpromo
    SegmentCategory.INTERACTION -> CoreRes.string.segment_interaction
    SegmentCategory.PREVIEW -> CoreRes.string.segment_preview
    SegmentCategory.FILLER -> CoreRes.string.segment_filler
    SegmentCategory.RECAP -> CoreRes.string.segment_recap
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
    /** The item's comments: while the bar is hovered or dragged, the times they name rise out of the track as a heat curve. Ignored when [compact]. */
    comments: List<Comment> = emptyList(),
    /** Frames of the buffered part: hovering or dragging over a buffered time shows its frame above the label. Ignored when [compact]. */
    preview: SeekPreview<ImageBitmap>? = null,
    loopStartMillis: Long? = null,
    loopEndMillis: Long? = null,
    /** The owning extension source of the item whose comments are shown, so comment avatars carry session headers. */
    source: String? = null,
    /** A thicker track and a taller handle, for a page whose main control the bar is. */
    large: Boolean = false,
) {
    val trackHeight = if (large) TRACK_HEIGHT_LARGE else TRACK_HEIGHT
    val end = durationMillis ?: 0
    val range = (end - seekableStartMillis).coerceAtLeast(0)
    val enabled = range > 0
    fun frac(ms: Long) = if (enabled) ((ms - seekableStartMillis).toFloat() / range).coerceIn(0f, 1f) else 0f
    fun msAt(f: Float) = seekableStartMillis + (f.coerceIn(0f, 1f) * range).toLong()

    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var hoverFraction by remember { mutableStateOf<Float?>(null) }
    var widthPx by remember { mutableIntStateOf(0) }
    val shown = dragFraction ?: frac(positionMillis)

    val inactive = LocalContentColor.current.copy(alpha = 0.28f)
    val buffered = LocalContentColor.current.copy(alpha = 0.52f)
    val played = MaterialTheme.colorScheme.primary
    val markColor = MaterialTheme.colorScheme.tertiary
    val loopColor = MaterialTheme.colorScheme.secondary
    val desc = stringResource(CoreRes.string.seekbar_description)
    val state = stringResource(CoreRes.string.a11y_sr_seek_state, formatTime(positionMillis - seekableStartMillis), formatTime(range))

    val accessibility = LocalAccessibility.current
    val density = LocalDensity.current
    val reachPx = with(density) { HEAT_REACH.toPx() }
    val heat = remember(comments, end, compact, enabled) {
        if (compact || !enabled) null else heatCurve(comments, end, HEAT_BINS)
    }
    val moments = remember(comments, end, compact, enabled) { if (compact || !enabled) emptyList() else commentMoments(comments, end, HEAT_SLOTS) }
    val using = dragFraction != null || hoverFraction != null
    val rise by animateFloatAsState(if (using && (heat != null || moments.isNotEmpty())) 1f else 0f, tween(if (accessibility.reduceMotion) 0 else HEAT_MILLIS), label = "seek heat")
    fun near(f: Float, widthPx: Float) = nearestMoment(moments, f, widthPx, reachPx, ::frac)

    val gestures = if (compact) {
        Modifier
    } else {
        Modifier.semantics {
            contentDescription = desc
            stateDescription = state
            progressBarRangeInfo = ProgressBarRangeInfo(
                (positionMillis - seekableStartMillis).coerceIn(0, range).toFloat(),
                0f..range.toFloat().coerceAtLeast(1f),
            )
            setProgress { target ->
                if (enabled) onSeek(seekableStartMillis + target.toLong().coerceIn(0, range))
                enabled
            }
        }
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .pointerInput(enabled, moments) {
                // why: a mouse that sees the heat clicks near a peak to land on it; a touch tap has no heat shown, so it lands where it hit
                if (enabled) {
                    detectTapGestures {
                        val f = it.x / size.width
                        onSeek((if (hoverFraction != null) near(f, size.width.toFloat())?.ms else null) ?: msAt(f))
                    }
                }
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
            .pointerInput(enabled, moments) {
                if (enabled) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragFraction = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragFraction?.let { f -> onSeek(near(f, size.width.toFloat())?.ms ?: msAt(f)) }
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    ) { change, delta ->
                        change.consume()
                        dragFraction = ((dragFraction ?: 0f) + delta / size.width).coerceIn(0f, 1f)
                    }
                }
            }
    }

    // why: the width the cards and the label are placed by comes from layout, not from the draw pass, which a host test does not run
    Box(modifier.fillMaxWidth().height(if (compact) 4.dp else 32.dp).onSizeChanged { widthPx = it.width }.then(gestures)) {
        Canvas(Modifier.fillMaxWidth().height(if (compact) 4.dp else 32.dp)) {
            val w = size.width
            val hover = dragFraction ?: hoverFraction
            val spans = if (enabled) chapterSpans(chapters.map { frac((it.startSeconds * 1000).toLong()) }) else listOf(0f to 1f)
            val gapPx = 4.dp.toPx()
            // why: the curve stands on the track's resting top edge and is drawn first, so the track covers its foot and the heat grows out of it
            if (heat != null && rise > 0.001f) {
                val top = maxOf(1f, heat.max())
                val step = w / (heat.size - 1)
                val base = size.height / 2 - trackHeight.toPx() / 2
                val amp = HEAT_HEIGHT.toPx() * rise
                val curve = Path().apply {
                    moveTo(0f, base)
                    // why: each bin is a control point and the midpoints are the knots, so the curve is smooth with no corner per bin
                    for (i in heat.indices) {
                        val x = i * step
                        val y = base - heat[i] / top * amp
                        if (i == heat.size - 1) {
                            quadraticTo(x, y, x, y)
                        } else {
                            quadraticTo(x, y, (x + (i + 1) * step) / 2, (y + base - heat[i + 1] / top * amp) / 2)
                        }
                    }
                    lineTo(w, base)
                    close()
                }
                drawPath(curve, inactive.copy(alpha = inactive.alpha * rise))
                clipRect(0f, -HEAT_HEIGHT.toPx() - 2.dp.toPx(), shown * w, size.height) { drawPath(curve, played.copy(alpha = HEAT_PLAYED_ALPHA * rise)) }
            }
            val drawTrack: DrawScope.() -> Unit = {
                spans.forEachIndexed { i, (a, b) ->
                    // why: the chapter playing stands out from the others, and the hovered one grows, so the span a click lands in is plain before it is clicked
                    val h = (
                        if (compact) {
                            2.dp
                        } else if (!large && shown >= a && (shown < b || i == spans.lastIndex)) {
                            TRACK_HEIGHT_PLAYING
                        } else if (hover != null && hover >= a && hover <= b) {
                            TRACK_HEIGHT_HOVERED
                        } else {
                            trackHeight
                        }
                        ).toPx()
                    val y = (size.height - h) / 2
                    val x0 = a * w + if (i > 0) gapPx / 2 else 0f
                    val x1 = b * w - if (i < spans.lastIndex) gapPx / 2 else 0f
                    if (x1 <= x0) return@forEachIndexed
                    val track = Path().apply { addRoundRect(RoundRect(x0, y, x1, y + h, CornerRadius(h / 2))) }
                    clipPath(track) {
                        fun bar(from: Float, to: Float, c: Color) {
                            val l = maxOf(from * w, x0)
                            val r = minOf(to * w, x1)
                            if (r > l) drawRect(c, Offset(l, y), Size(r - l, h))
                        }
                        bar(0f, 1f, inactive)
                        if (enabled) {
                            bar(0f, frac(bufferedMillis), buffered)
                            bar(0f, shown, played)
                            // why: a segment that crosses a chapter boundary is drawn in each span it covers, so its colour, not a gap, marks it
                            if (durationMillis != null) {
                                segments.forEach {
                                    bar(frac((it.startSeconds * 1000).toLong()), frac((it.endSeconds * 1000).toLong()), segmentColors[it.category]?.let(::Color) ?: accessibility.correct(segmentColor(it.category)))
                                }
                            }
                        }
                    }
                }
            }
            if (compact || large || !enabled) {
                drawTrack()
            } else {
                // why: Material's slider keeps its track clear of the handle, so the handle reads on the played colour too
                val clear = (HANDLE.width / 2 + HANDLE_GAP).toPx()
                clipRect(shown * w - clear, 0f, shown * w + clear, size.height, ClipOp.Difference) { drawTrack() }
            }
            // why: a bookmark is a thin tick taller than the track, so it reads on any chapter span and under the played colour
            if (enabled && !compact) {
                if (loopStartMillis != null && loopEndMillis != null && loopEndMillis > loopStartMillis) {
                    val xA = frac(loopStartMillis) * w
                    val xB = frac(loopEndMillis) * w
                    val bandH = TRACK_HEIGHT_HOVERED.toPx()
                    drawRoundRect(
                        loopColor.copy(alpha = 0.55f),
                        Offset(xA, size.height / 2 - bandH / 2),
                        Size((xB - xA).coerceAtLeast(2.dp.toPx()), bandH),
                        CornerRadius(bandH / 2),
                    )
                }
                listOfNotNull(loopStartMillis, loopEndMillis?.takeIf { loopStartMillis == null || it > loopStartMillis }).forEach { pos ->
                    val x = frac(pos) * w
                    drawRoundRect(loopColor, Offset(x - 1.5.dp.toPx(), size.height / 2 - 7.dp.toPx()), Size(3.dp.toPx(), 14.dp.toPx()), CornerRadius(1.5.dp.toPx()))
                }
                marks.forEach {
                    val x = frac(it) * w
                    drawRoundRect(markColor, Offset(x - 1.5.dp.toPx(), size.height / 2 - 7.dp.toPx()), Size(3.dp.toPx(), 14.dp.toPx()), CornerRadius(1.5.dp.toPx()))
                }
            }
            if (enabled && !compact) {
                val handle = (if (large) HANDLE_LARGE else HANDLE).toSize()
                // why: kept whole at both ends of the bar
                val x = (shown * w - handle.width / 2).coerceIn(0f, (w - handle.width).coerceAtLeast(0f))
                drawRoundRect(played, Offset(x, (size.height - handle.height) / 2), handle, CornerRadius(handle.width / 2))
            }
        }
        val d = dragFraction ?: hoverFraction
        val pointed = d?.takeIf { enabled && !compact }?.let(::msAt)
        // why: show and hide only set state, and repeating them with the same time changes nothing
        SideEffect {
            if (pointed == null) preview?.hide() else preview?.show(pointed, seekableStartMillis, bufferedMillis)
        }
        val noFrame = remember { MutableStateFlow<ImageBitmap?>(null) }
        val frame by (preview?.frame ?: noFrame).collectAsStateWithLifecycle()
        val card = if (d != null && rise > 0.5f) near(d, widthPx.toFloat()) else null
        if (card != null && widthPx > 0) {
            MomentCard(card, frac(card.ms), widthPx, Modifier.align(Alignment.TopStart), source)
        } else if (d != null && widthPx > 0) {
            frame?.takeIf { pointed != null }?.let { FrameCard(it, d, widthPx, Modifier.align(Alignment.TopStart)) }
            val ms = msAt(d)
            val parts = listOfNotNull(
                formatTime(ms),
                chapterAt(ms, chapters)?.title,
                segmentAt(ms, segments)?.let { stringResource(segmentLabel(it.category)) },
            )
            // why: the label stands over the picture and, on a phone, over the time, so it has a ground of its own as the cards above it do
            Surface(
                Modifier.align(Alignment.TopStart).testTag("seek-label").layout { measurable, constraints ->
                    val label = measurable.measure(constraints.copy(minWidth = 0, maxWidth = widthPx, minHeight = 0, maxHeight = Constraints.Infinity))
                    // why: centred on the pointer but kept inside the bar, so long chapter names and the last chapter never spill past the player
                    layout(widthPx, 0) { label.place((d * widthPx - label.width / 2f).roundToInt().coerceIn(0, widthPx - label.width), -label.height - 4.dp.roundToPx()) }
                },
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Text(parts.joinToString(" · "), Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
