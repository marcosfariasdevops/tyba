package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaptionOff
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_pending
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_range
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_aspect_ratio
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_collapse
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_exit_fullscreen
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_fullscreen
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_hold_speed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_live
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_lock
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_mute
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_next
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_open_chapters
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_options
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_pause
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_pip
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_previous
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_queue_hide
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_queue_show
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_skip_back_10
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_skip_forward_10
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_speed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_time_duration
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_time_ends_at
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_time_remaining
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_time_show_duration
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_time_show_remaining
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_unlock
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_unmute
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume_boost_value
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AbLoop
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ControlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SeekPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SleepState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.speedLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguageFlag
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAccessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeekBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaDark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaHighContrast
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchSessionChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chapterAt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.corrected
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatEndsAt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatRemainingTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPlayingNames
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sliderAt
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
@ReadOnlyComposable
fun hudDarkColorScheme(): ColorScheme {
    val a = LocalAccessibility.current
    return when {
        a.highContrast -> TybaHighContrast
        MaterialTheme.colorScheme.surface.luminance() < 0.5f -> MaterialTheme.colorScheme
        else -> a.matrix?.let(TybaDark::corrected) ?: TybaDark
    }
}

/** The space between the video's edge and what floats over it: on the page, and in fullscreen. */
internal val HUD_INSET = 12.dp
internal val HUD_INSET_FULLSCREEN = 24.dp

/** The control bar's height until it is measured. */
internal val HUD_BAR = 112.dp
private val HUD_BAR_MAX = 1040.dp
private const val GROUND_ALPHA = 0.92f

/** The ground of everything that floats over the picture: nearly opaque, so it reads the same over any frame; solid in high contrast. */
@Composable
@ReadOnlyComposable
internal fun hudGround(): Color = MaterialTheme.colorScheme.surfaceContainer.let { if (LocalAccessibility.current.highContrast) it else it.copy(alpha = GROUND_ALPHA) }

// why: a Surface would clip the seek bar's frames and moment cards, which draw above the bar
@Composable
internal fun Modifier.floats(shape: Shape): Modifier = background(hudGround(), shape).pointerHoverIcon(PointerIcon.Default).pointerInput(Unit) { detectTapGestures {} }

/** The line under the title: an entry's work and section, else the creator. */
@Composable
private fun hudSubtitle(item: PlayItem): String? {
    val entry = item.entry ?: return item.creatorName
    return listOfNotNull(entry.seriesTitle.ifBlank { null }, entry.section?.let { sectionName(Terms.of(item.type).section, it) }).joinToString(" · ").ifEmpty { null }
}

/** What the video's top controls do. */
class HudTopActions(val onCollapse: () -> Unit, val onLock: () -> Unit, val onCycleScale: () -> Unit, val onPip: () -> Unit, val onPanel: () -> Unit)

/** The two pills at the video's top: the way back with the title, and the window's tools. A phone has a button for the first, and [pickers] in place of the tools. */
@Composable
fun HudTopChrome(
    n: NowPlaying,
    scale: VideoScaleMode,
    fullscreen: Boolean,
    /** A phone's upright video. */
    narrow: Boolean,
    /** A phone on its side, which has no room for the item's actions and picture-in-picture. */
    sideways: Boolean,
    /** The item's actions fit beside the title. */
    actions: Boolean,
    failed: Boolean,
    showLock: Boolean,
    panelOpen: Boolean,
    on: HudTopActions,
    pickers: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val inset = if (narrow) {
        Spacing.sm
    } else if (fullscreen && !sideways) {
        HUD_INSET_FULLSCREEN
    } else {
        HUD_INSET
    }
    Column(modifier.fillMaxWidth().padding(start = inset, end = inset, top = inset).testTag("player-hud-top"), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
            // why: on a phone the page has the title right under the video, so the bar repeats it only where no page shows
            Box(Modifier.weight(1f)) {
                Row(Modifier.floats(CircleShape), verticalAlignment = Alignment.CenterVertically) {
                    val label = stringResource(if (fullscreen) PlayerRes.string.player_collapse else CoreRes.string.nav_back)
                    BarButton(if (fullscreen) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.ArrowBack, label, on.onCollapse, Modifier.padding(if (narrow) 0.dp else Spacing.xs))
                    if (!narrow || fullscreen) {
                        Column(Modifier.weight(1f, fill = false).padding(end = Spacing.xl)) {
                            val named = rememberPlayingNames(n)
                            Text(numberedTitle(named.entry?.number, named.title), Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            hudSubtitle(named)?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
            val lock = @Composable { BarButton(Icons.Default.Lock, stringResource(PlayerRes.string.player_lock), on.onLock, Modifier.testTag("hud-lock")) }
            val lockShown = !failed && (fullscreen || showLock)
            if (narrow) {
                if (lockShown) Box(Modifier.floats(CircleShape)) { lock() }
                if (!failed) pickers()
            } else if (!failed) {
                Row(Modifier.floats(CircleShape).padding(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    if (fullscreen && actions) PlayerActions(n, compact = true)
                    if (lockShown) lock()
                    if (fullscreen && !n.audioOnly) AspectRatioButton(scale, on.onCycleScale)
                    if (!sideways && !n.audioOnly) BarButton(Icons.Default.PictureInPictureAlt, stringResource(PlayerRes.string.player_pip), on.onPip)
                    PanelButton(panelOpen, on.onPanel)
                }
            }
        }
        WatchSessionChip(LocalPlayerActions.current.together(), Modifier.padding(top = Spacing.xs))
    }
}

private val PLAY_UPRIGHT = DpSize(72.dp, 60.dp)
private val PLAY_JOINED = DpSize(84.dp, 52.dp)
private val JOINED = 52.dp
private val JOINED_GAP = 3.dp
private val PLAY_CORNER = 20.dp

/** What a phone's row under its transport and the seek bar take from the video's bottom edge. */
private val UPRIGHT_BOTTOM = 84.dp
private val UPRIGHT_TOP = 56.dp

/** The transport over a phone's picture: Play in the middle, the 10 s skips beside it, Previous and Next at the ends. */
@Composable
fun HudCenterTransport(playing: Boolean, live: Boolean, controller: PlayerController, modifier: Modifier = Modifier) = BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
    // why: a phone's picture is not much taller than its two rows and Play, so the transport moves up from the lower one as far as the upper one lets it
    val lift = minOf(Sizes.touchTarget / 2 + UPRIGHT_BOTTOM - maxHeight / 2, maxHeight / 2 - PLAY_UPRIGHT.height / 2 - UPRIGHT_TOP).coerceAtLeast(0.dp)
    val beside = if (live) 2 else 4
    val gap = ((maxWidth - PLAY_UPRIGHT.width - Sizes.touchTarget * beside) / beside).coerceIn(Spacing.xs, Spacing.sm)
    Row(Modifier.offset(y = -lift).testTag("player-hud-center-transport"), Arrangement.spacedBy(gap), Alignment.CenterVertically) {
        val round = @Composable { icon: ImageVector, label: String, a: PlayerAction, tag: String ->
            Tip(label) { FilledIconButton({ controller.perform(a) }, Modifier.testTag(tag), colors = IconButtonDefaults.filledIconButtonColors(hudGround(), MaterialTheme.colorScheme.onSurface)) { Icon(icon, label) } }
        }
        round(Icons.Default.SkipPrevious, stringResource(PlayerRes.string.player_previous), PlayerAction.Previous, "hud-previous")
        if (!live) round(Icons.Default.Replay10, stringResource(PlayerRes.string.player_skip_back_10), PlayerAction.SeekBy(-SEEK_STEP_MS), "hud-skip-back")
        PlayButton(playing, PLAY_UPRIGHT, controller::togglePlay)
        if (!live) round(Icons.Default.Forward10, stringResource(PlayerRes.string.player_skip_forward_10), PlayerAction.SeekBy(SEEK_STEP_MS), "hud-skip-forward")
        round(Icons.Default.SkipNext, stringResource(PlayerRes.string.player_next), PlayerAction.Next, "hud-next")
    }
}

/** The transport as one group of joined buttons around a wide Play, on [ground]; the 10 s skips with [skips]. */
@Composable
fun HudJoinedTransport(playing: Boolean, skips: Boolean, ground: Color, controller: PlayerController, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(JOINED_GAP), Alignment.CenterVertically) {
    val outer = CornerSize(50)
    val inner = MaterialTheme.shapes.small
    val part = @Composable { icon: ImageVector, label: String, shape: Shape, a: PlayerAction, tag: String ->
        Tip(label) { FilledIconButton({ controller.perform(a) }, Modifier.size(JOINED).testTag(tag), shape = shape, colors = IconButtonDefaults.filledIconButtonColors(ground, MaterialTheme.colorScheme.onSurface)) { Icon(icon, label) } }
    }
    part(Icons.Default.SkipPrevious, stringResource(PlayerRes.string.player_previous), inner.copy(topStart = outer, bottomStart = outer), PlayerAction.Previous, "hud-previous")
    if (skips) part(Icons.Default.Replay10, stringResource(PlayerRes.string.player_skip_back_10), inner, PlayerAction.SeekBy(-SEEK_STEP_MS), "hud-skip-back")
    PlayButton(playing, PLAY_JOINED, controller::togglePlay)
    if (skips) part(Icons.Default.Forward10, stringResource(PlayerRes.string.player_skip_forward_10), inner, PlayerAction.SeekBy(SEEK_STEP_MS), "hud-skip-forward")
    part(Icons.Default.SkipNext, stringResource(PlayerRes.string.player_next), inner.copy(topEnd = outer, bottomEnd = outer), PlayerAction.Next, "hud-next")
}

/** The ground of a button inside the bar, which already has one. */
@Composable
@ReadOnlyComposable
private fun onBar(): Color = MaterialTheme.colorScheme.surfaceContainerHighest

@Composable
private fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Tip(label) { IconButton(onClick, modifier) { Icon(icon, label) } }

/** Play or Pause: round while paused, square with round corners while it plays. */
@Composable
private fun PlayButton(playing: Boolean, size: DpSize, onClick: () -> Unit) {
    val shape by animateDpAsState(if (playing) PLAY_CORNER else size.height / 2, if (reduceMotion()) snap() else tween(200), label = "play corner")
    val label = stringResource(if (playing) PlayerRes.string.player_pause else CoreRes.string.player_play)
    Tip(label) {
        FilledIconButton(onClick, Modifier.size(size).testTag("hud-play-pause"), shape = RoundedCornerShape(shape)) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, label, Modifier.size(28.dp))
        }
    }
}

/** What the video's seek bar draws besides the time. */
class HudMarks(
    val chapters: List<Chapter>,
    val segmentColors: Map<SegmentCategory, Long>,
    val bookmarks: List<Bookmark>,
    val timedBelow: List<Comment>,
    val preview: SeekPreview<ImageBitmap>?,
    val abLoop: AbLoop,
)

/** What runs beside the item, told on the bar while it is on: the sleep timer's [label] and the A-B loop. */
class HudTimer(val state: SleepState, val label: String, val description: String)

/** What the control bar does apart from the playback itself. */
class HudBarActions(val onToggleTime: () -> Unit, val onChapterSeek: () -> Unit, val onChapters: () -> Unit, val onPanel: () -> Unit, val onFullscreen: () -> Unit)

/** The scrubber over [marks], with one piece for each chapter. */
@Composable
private fun HudSeekBar(n: NowPlaying, es: EngineState, live: Boolean, marks: HudMarks, controller: PlayerController, onChapterSeek: () -> Unit, modifier: Modifier) = SeekBar(
    es.positionMillis,
    es.durationMillis,
    es.bufferedMillis,
    marks.chapters,
    n.segments,
    onSeek = { ms ->
        if (chapterAt(ms, marks.chapters) != chapterAt(es.positionMillis, marks.chapters)) onChapterSeek()
        controller.seekTo(ms)
    },
    modifier = modifier,
    seekableStartMillis = es.seekableStartMillis,
    segmentColors = marks.segmentColors,
    marks = marks.bookmarks.map { it.positionMillis },
    comments = if (live) emptyList() else marks.timedBelow,
    preview = marks.preview.takeIf { !live },
    loopStartMillis = marks.abLoop.startMillis,
    loopEndMillis = marks.abLoop.endMillis,
    source = n.item.source,
)

/** The sleep timer's time left and the A-B loop, while they are on. */
@Composable
private fun HudRunning(timer: HudTimer, loop: AbLoop, onClearLoop: () -> Unit, onPicture: Boolean = false) {
    if (timer.state != SleepState.Off) {
        // why: a phone's upright controls have no bar behind them
        val ground = if (onPicture) Modifier.background(hudGround(), CircleShape).padding(horizontal = Spacing.sm, vertical = Spacing.xs) else Modifier
        Text(timer.label, Modifier.padding(start = Spacing.sm).then(ground).semantics { contentDescription = timer.description }, maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }
    AbLoopChip(loop, onClearLoop, Modifier.padding(start = Spacing.xs))
}

/**
 * The floating control bar: the times at the ends of the seek bar, and under them the volume and the chapter, the transport, and the pickers. [sideways], on
 * a phone on its side, leaves the volume to the phone's keys, and without [transport] the picture has that. [toggled] swaps the time left with the length and when it ends.
 */
@Composable
fun HudBar(
    n: NowPlaying,
    es: EngineState,
    c: ControlState,
    marks: HudMarks,
    timer: HudTimer,
    toggled: Boolean,
    sideways: Boolean,
    transport: Boolean,
    /** A bar from the expanded width class: it has the 10 s skips and the volume's slider. */
    roomy: Boolean,
    /** The last input was a finger, which cannot hover, so the volume's slider stays out. */
    touch: Boolean,
    fullscreen: Boolean,
    controller: PlayerController,
    on: HudBarActions,
    pickers: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) = Column(
    modifier.padding(if (fullscreen && !sideways) HUD_INSET_FULLSCREEN else HUD_INSET).widthIn(max = HUD_BAR_MAX).fillMaxWidth().floats(MaterialTheme.shapes.extraLarge).testTag("player-hud-bottom")
        .padding(start = Spacing.md, end = Spacing.md, bottom = Spacing.sm),
) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.md), Alignment.CenterVertically) {
        val figures = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
        if (!c.live) Text(formatTime(es.positionMillis), Modifier.padding(start = Spacing.sm).testTag("hud-time-current"), style = figures, maxLines = 1)
        HudSeekBar(n, es, c.live, marks, controller, on.onChapterSeek, Modifier.weight(1f))
        if (c.live) {
            LiveChip(es, controller)
        } else {
            val total = formatTime(es.durationMillis ?: 0)
            val ends = formatEndsAt(es.positionMillis, es.durationMillis, es.speed).takeIf { roomy }?.let { stringResource(PlayerRes.string.player_time_ends_at, it) }
            TimeToggle(left = !toggled, on.onToggleTime) { Text(if (toggled) listOfNotNull(total, ends).joinToString(" · ") else formatRemainingTime(es.positionMillis, es.durationMillis), style = figures, softWrap = false, maxLines = 1) }
        }
    }
    ThreeZoneRow(
        left = {
            Row(Modifier.testTag("hud-zone-left"), verticalAlignment = Alignment.CenterVertically) {
                if (!sideways) VolumeControl(c, controller, slider = roomy, touch = touch)
                HudChapter(es, marks.chapters, on.onChapters)
                HudRunning(timer, marks.abLoop, controller::clearAbLoop)
            }
        },
        center = { if (transport) HudJoinedTransport(es.playing, roomy && !c.live, onBar(), controller, Modifier.testTag("hud-zone-center")) },
        right = {
            Row(Modifier.testTag("hud-zone-right"), verticalAlignment = Alignment.CenterVertically) {
                pickers()
                FullscreenButton(fullscreen, on.onFullscreen)
            }
        },
    )
}

/** A phone's upright controls at the picture's bottom edge: the time and fullscreen over the seek bar, which is dark behind so it reads over any frame. */
@Composable
fun HudUprightBar(
    n: NowPlaying,
    es: EngineState,
    c: ControlState,
    marks: HudMarks,
    timer: HudTimer,
    toggled: Boolean,
    fullscreen: Boolean,
    panelOpen: Boolean,
    controller: PlayerController,
    on: HudBarActions,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth().bottomShade().testTag("player-hud-bottom").pointerInput(Unit) { detectTapGestures {} }.padding(horizontal = Spacing.sm)) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.xs), Alignment.CenterVertically) {
        if (c.live) {
            LiveChip(es, controller)
        } else {
            TimeToggle(left = toggled, on.onToggleTime) {
                Row(Modifier.background(hudGround(), CircleShape).padding(horizontal = Spacing.md, vertical = Spacing.sm)) {
                    val figures = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                    Text(formatTime(es.positionMillis), Modifier.testTag("hud-time-current"), style = figures, maxLines = 1)
                    Text(TIME_BREAK, Modifier.clearAndSetSemantics {}, style = figures, maxLines = 1)
                    Text(if (toggled) formatRemainingTime(es.positionMillis, es.durationMillis) else formatTime(es.durationMillis ?: 0), style = figures, softWrap = false, maxLines = 1)
                }
            }
        }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            // why: on the page the chapters are a tap away under the video, in fullscreen nothing else leads to them
            if (fullscreen) HudChapter(es, marks.chapters, on.onChapters)
            HudRunning(timer, marks.abLoop, controller::clearAbLoop, onPicture = true)
        }
        Box(Modifier.floats(CircleShape)) { PanelButton(panelOpen, on.onPanel) }
        Box(Modifier.floats(CircleShape)) { FullscreenButton(fullscreen, on.onFullscreen) }
    }
    HudSeekBar(n, es, c.live, marks, controller, on.onChapterSeek, Modifier.padding(horizontal = Spacing.xs))
}

// why: the seek bar keeps 4.5:1 over a white frame of video only from 54% black, and it reaches 32dp up from the edge
private const val SHADE = 0.62f
private val SHADE_SOLID = 32.dp
private val SHADE_FADE = 48.dp

@Composable
@ReadOnlyComposable
private fun Modifier.bottomShade(): Modifier {
    val ink = if (LocalAccessibility.current.highContrast) 1f else SHADE
    return drawBehind {
        val solid = size.height - SHADE_SOLID.toPx()
        drawRect(Color.Black.copy(alpha = ink), Offset(0f, solid), Size(size.width, size.height - solid))
        val fade = solid - SHADE_FADE.toPx()
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = ink)), fade, solid), Offset(0f, fade), Size(size.width, solid - fade))
    }
}

@Composable
private fun LiveChip(es: EngineState, controller: PlayerController) = FilterChip(es.atLiveEdge, controller::goLive, { Text(stringResource(PlayerRes.string.player_live)) })

/** The chapter playing, where there is room for a readable name. */
@Composable
private fun RowScope.HudChapter(es: EngineState, chapters: List<Chapter>, onChapters: () -> Unit) {
    val playing = chapterAt(es.positionMillis, chapters) ?: return
    BoxWithConstraints(Modifier.weight(1f, fill = false).padding(start = Spacing.xs)) {
        if (maxWidth >= with(LocalDensity.current) { PILL_MIN.toDp() }) HudChapterPill(playing.title, onChapters)
    }
}

// why: a chapter's name cut to a letter or two says nothing, so a bar with less room than this leaves the pill out
private val PILL_MIN = 112.sp

/** A time that a press swaps between the time [left] and the length. */
@Composable
private fun TimeToggle(left: Boolean, onToggle: () -> Unit, text: @Composable () -> Unit) {
    val toggleLabel = stringResource(if (left) PlayerRes.string.player_time_show_duration else PlayerRes.string.player_time_show_remaining)
    val mode = stringResource(if (left) PlayerRes.string.player_time_remaining else PlayerRes.string.player_time_duration)
    Box(
        Modifier.sizeIn(minWidth = Sizes.touchTarget, minHeight = Sizes.touchTarget).clip(MaterialTheme.shapes.small)
            .clickable(onClickLabel = toggleLabel, role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = mode }
            .testTag("hud-time-end"),
        contentAlignment = Alignment.Center,
    ) { text() }
}

private const val TIME_BREAK = " / "

@Composable
private fun ThreeZoneRow(
    left: @Composable () -> Unit,
    center: @Composable () -> Unit,
    right: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            Box(Modifier.layoutId("left")) { left() }
            Box(Modifier.layoutId("center")) { center() }
            Box(Modifier.layoutId("right")) { right() }
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val maxWidth = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val centerMeasurable = measurables.first { it.layoutId == "center" }
        val rightMeasurable = measurables.first { it.layoutId == "right" }
        val leftMeasurable = measurables.first { it.layoutId == "left" }

        val centerPlaceable = centerMeasurable.measure(loose)
        val centerW = centerPlaceable.width
        val rightPlaceable = rightMeasurable.measure(loose.copy(maxWidth = (maxWidth - centerW).coerceAtLeast(0)))
        val rightW = rightPlaceable.width
        // why: cap the left zone at the centered transport's left edge so long chapter titles ellipsize before pushing Play off-center
        val maxLeft = minOf((maxWidth - centerW) / 2, maxWidth - centerW - rightW).coerceAtLeast(0)
        val leftPlaceable = leftMeasurable.measure(loose.copy(maxWidth = maxLeft))
        val leftW = leftPlaceable.width

        val height = maxOf(constraints.minHeight, leftPlaceable.height, centerPlaceable.height, rightPlaceable.height)
        val idealCenterX = (maxWidth - centerW) / 2
        val maxCenterX = (maxWidth - rightW - centerW).coerceAtLeast(leftW)
        val centerX = idealCenterX.coerceIn(leftW, maxCenterX)
        val rightX = (maxWidth - rightW).coerceAtLeast(centerX + centerW)

        layout(maxWidth, height) {
            leftPlaceable.placeRelative(0, (height - leftPlaceable.height) / 2)
            centerPlaceable.placeRelative(centerX, (height - centerPlaceable.height) / 2)
            rightPlaceable.placeRelative(rightX, (height - rightPlaceable.height) / 2)
        }
    }
}

@Composable
private fun HudChapterPill(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val open = stringResource(PlayerRes.string.player_open_chapters)
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = open, role = Role.Button, onClick = onClick)
            .testTag("hud-chapter-pill"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            Modifier.padding(start = Spacing.md, end = Spacing.sm, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                title,
                Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
            )
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun AbLoopChip(abLoop: AbLoop, onClear: () -> Unit, modifier: Modifier = Modifier) {
    val start = abLoop.startMillis ?: return
    val end = abLoop.endMillis
    val label = if (end != null && end > start) {
        stringResource(PlayerRes.string.player_ab_loop_range, formatTime(start), formatTime(end))
    } else {
        stringResource(PlayerRes.string.player_ab_loop_pending, formatTime(start))
    }
    Surface(
        modifier = modifier.minimumInteractiveComponentSize().clip(CircleShape).clickable(onClick = onClear).testTag("hud-ab-loop"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Row(
            Modifier.padding(horizontal = Spacing.sm, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Default.Repeat, null, Modifier.size(14.dp))
            Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun AspectRatioButton(mode: VideoScaleMode, onClick: () -> Unit) {
    val icon = when (mode) {
        VideoScaleMode.FIT -> Icons.Default.AspectRatio
        VideoScaleMode.CROP -> Icons.Default.Crop
        VideoScaleMode.STRETCH -> Icons.Default.OpenInFull
    }
    val tip = "${stringResource(PlayerRes.string.player_aspect_ratio)}: ${scaleModeLabel(mode)}"
    Tip(tip) {
        IconButton(onClick, Modifier.testTag("hud-aspect-ratio")) {
            Icon(icon, tip)
        }
    }
}

@Composable
fun HudLockedOverlay(onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        FilledTonalButton(
            onClick = onUnlock,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = Spacing.lg)
                .testTag("hud-unlock"),
        ) {
            Icon(Icons.Default.LockOpen, null, Modifier.size(18.dp))
            Spacer(Modifier.width(Spacing.xs))
            Text(stringResource(PlayerRes.string.player_unlock))
        }
    }
}

@Composable
fun HudStatusPill(
    holdSpeedActive: Boolean,
    holdSpeedTarget: Float,
    feedback: String?,
    modifier: Modifier = Modifier,
) {
    val text = when {
        holdSpeedActive -> stringResource(PlayerRes.string.player_hold_speed, speedLabel(holdSpeedTarget))
        feedback != null -> feedback
        else -> null
    } ?: return
    val tag = if (holdSpeedActive) "hud-hold-speed" else "hud-feedback"
    Surface(
        modifier = modifier.padding(top = Spacing.md).semantics(mergeDescendants = true) {}.testTag(tag),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
    ) {
        Row(
            Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            if (holdSpeedActive) Icon(Icons.Default.FastForward, null, Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** The buttons of the panels over the video: audio and subtitles with the flag of the subtitles in use, the speed, and the options. [apart], over the picture: each on its own ground. */
@Composable
fun HudPickers(c: ControlState, selected: String?, open: PlayerDrawerTab?, apart: Boolean, onToggle: (PlayerDrawerTab) -> Unit) {
    val rest = if (apart) hudGround() else Color.Transparent
    val picker = @Composable { tab: PlayerDrawerTab, label: String, width: Dp, content: @Composable RowScope.() -> Unit ->
        val on = tab == open
        Tip(label) {
            Surface(
                { onToggle(tab) },
                Modifier.height(Sizes.touchTarget).widthIn(min = width).semantics { contentDescription = label }.testTag("hud-picker-${tab.name.lowercase()}"),
                shape = CircleShape,
                color = if (on) MaterialTheme.colorScheme.secondaryContainer else rest,
                contentColor = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
            ) { Row(Modifier.padding(horizontal = Spacing.md), Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally), Alignment.CenterVertically, content = content) }
        }
    }
    if (c.subtitlesMenu || c.audioMenu) {
        picker(PlayerDrawerTab.TRACKS, stringResource(tracksLabel(c)), Sizes.touchTarget) {
            val ai = c.ai?.takeIf { it.selected }
            val track = c.subtitles.firstOrNull { it.id == selected }
            Icon(
                if (ai != null || track != null) {
                    Icons.Default.ClosedCaption
                } else if (c.subtitlesMenu) {
                    Icons.Default.ClosedCaptionOff
                } else {
                    Icons.Default.RecordVoiceOver
                },
                null,
            )
            if (ai != null) {
                LanguageFlag(ai.target, height = 16.dp)
            } else if (track != null) {
                LanguageFlag(track.language, height = 16.dp)
            }
        }
    }
    if (!apart && c.speedMenu) {
        val speed = stringResource(PlayerRes.string.player_speed)
        picker(PlayerDrawerTab.SPEED, "$speed, ${c.speedLabel}", Sizes.touchTarget) { Text(c.speedLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
    }
    picker(PlayerDrawerTab.OPTIONS, stringResource(PlayerRes.string.player_options), Sizes.touchTarget) { Icon(Icons.Default.Settings, null) }
}

@Composable
private fun PanelButton(panelOpen: Boolean, onPanel: () -> Unit) {
    Tip(stringResource(if (panelOpen) PlayerRes.string.player_queue_hide else PlayerRes.string.player_queue_show)) {
        IconButton(onPanel) {
            Icon(
                Icons.AutoMirrored.Filled.ViewSidebar,
                stringResource(if (panelOpen) PlayerRes.string.player_queue_hide else PlayerRes.string.player_queue_show),
            )
        }
    }
}

@Composable
private fun FullscreenButton(fullscreen: Boolean, onFullscreen: () -> Unit) {
    Tip(stringResource(if (fullscreen) PlayerRes.string.player_exit_fullscreen else PlayerRes.string.player_fullscreen)) {
        IconButton(onFullscreen) {
            if (fullscreen) {
                Icon(Icons.Default.FullscreenExit, stringResource(PlayerRes.string.player_exit_fullscreen))
            } else {
                Icon(Icons.Default.Fullscreen, stringResource(PlayerRes.string.player_fullscreen))
            }
        }
    }
}

/**
 * Mute and, with [slider], the volume beside it: out while the pointer or the keyboard is on the control, and always for a finger. While it is in, the
 * control itself is the volume to a screen reader, whose cursor is neither.
 */
@Composable
private fun VolumeControl(c: ControlState, controller: PlayerController, slider: Boolean, touch: Boolean) {
    val reduce = reduceMotion()
    val over = remember { MutableInteractionSource() }
    val hovered by over.collectIsHoveredAsState()
    val drag = remember { MutableInteractionSource() }
    val dragged by drag.collectIsDraggedAsState()
    var focused by remember { mutableStateOf(false) }
    val out = slider && (touch || hovered || focused || dragged)
    val volume = stringResource(PlayerRes.string.player_volume)
    val spoken = if (out) {
        Modifier
    } else {
        Modifier.semantics {
            contentDescription = volume
            progressBarRangeInfo = ProgressBarRangeInfo(c.volume, 0f..1f)
            setProgress {
                controller.setVolume(it.coerceIn(0f, 1f))
                true
            }
        }
    }
    Row(Modifier.hoverable(over).onFocusChanged { focused = it.hasFocus }.testTag("hud-volume").then(spoken), verticalAlignment = Alignment.CenterVertically) {
        val label = stringResource(if (c.muted) PlayerRes.string.player_unmute else PlayerRes.string.player_mute)
        BarButton(if (c.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, label, controller::toggleMute)
        AnimatedVisibility(
            out,
            enter = if (reduce) EnterTransition.None else fadeIn() + expandHorizontally(),
            exit = if (reduce) ExitTransition.None else shrinkHorizontally() + fadeOut(),
        ) {
            Slider(sliderAt(c.volume), controller::setVolume, Modifier.width(84.dp).testTag("hud-volume-slider").semantics { contentDescription = volume }, interactionSource = drag)
        }
    }
    if (c.volumeBoost > 1.01f && !c.muted) {
        Text(
            stringResource(PlayerRes.string.player_volume_boost_value, (c.volumeBoost * 100f).roundToInt()),
            Modifier.padding(start = 4.dp).testTag("hud-boost-badge"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
