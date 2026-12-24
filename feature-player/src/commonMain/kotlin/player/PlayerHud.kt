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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_pending
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_range
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_aspect_ratio
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_chapters
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_collapse
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_exit_fullscreen
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_fullscreen
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_hold_speed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_live
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_lock
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_mute
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_next
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_open_chapters
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_pause
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_pip
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_previous
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_queue_hide
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_queue_show
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_settings
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_skip_back_10
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_skip_forward_10
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitles_translate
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AbLoop
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ControlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SeekPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SleepState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.speedLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAccessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Scrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeekBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_off
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_subtitles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_title
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val SIDE_SHEET_SHAPE = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)
private val SIDE_SHEET_BREAKPOINT = 600.dp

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

// why: white text keeps 4.5:1 over a white frame of video only from 54% black, so the scrim is darker than that behind every control and fades past them
private const val SCRIM_EDGE = 0.76f
private const val SCRIM_CONTROLS = 0.62f
private val SCRIM_FADE = 48.dp

/**
 * The dark behind the bars at the video's top and, with [bottom], bottom edge: as far as their controls reach, then fading out over the picture. It is
 * drawn under all controls, so the fade never dims the transport. In high contrast each bar is solid black instead ([barGround]).
 */
@Composable
fun HudScrims(narrow: Boolean, bottom: Boolean, modifier: Modifier = Modifier) {
    if (LocalAccessibility.current.highContrast) return
    // why: the reach of each bar's text and icons, a little short of the bar itself, whose touch targets have empty edges
    val below = if (narrow) 72.dp else 92.dp
    Spacer(
        modifier.drawBehind {
            edgeScrim(top = true, (if (narrow) Spacing.xs else Spacing.md) + Sizes.touchTarget - Spacing.md)
            if (bottom) edgeScrim(top = false, below)
        },
    )
}

@Composable
@ReadOnlyComposable
private fun Modifier.barGround() = if (LocalAccessibility.current.highContrast) background(Color.Black) else this

private fun DrawScope.edgeScrim(top: Boolean, solid: Dp) {
    val reach = solid.toPx() + SCRIM_FADE.toPx()
    val fade = Brush.verticalGradient(
        0f to Color.Black.copy(alpha = SCRIM_EDGE),
        solid.toPx() / reach to Color.Black.copy(alpha = SCRIM_CONTROLS),
        1f to Color.Black.copy(alpha = 0f),
        startY = if (top) 0f else size.height,
        endY = if (top) reach else size.height - reach,
    )
    drawRect(fade, Offset(0f, if (top) 0f else size.height - reach), Size(size.width, reach))
}

/** The round ground of a button over the middle of the picture, where no scrim is. */
@Composable
@ReadOnlyComposable
private fun overVideo(): Color = if (LocalAccessibility.current.highContrast) Color.Black else Scrim.copy(alpha = SCRIM_CONTROLS)

@Composable
fun HudTopChrome(
    n: NowPlaying,
    fullscreen: Boolean,
    narrow: Boolean,
    failed: Boolean,
    showLock: Boolean,
    onCollapse: () -> Unit,
    onLock: () -> Unit,
    pickers: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val inset = if (narrow) Spacing.xs else Spacing.md
    Column(
        modifier
            .fillMaxWidth()
            .barGround()
            .testTag("player-hud-top")
            .pointerHoverIcon(PointerIcon.Default)
            .pointerInput(Unit) { detectTapGestures {} },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = inset, end = inset, top = inset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tip(stringResource(if (fullscreen) PlayerRes.string.player_collapse else CoreRes.string.nav_back)) {
                IconButton(onCollapse) {
                    if (fullscreen) {
                        Icon(Icons.Default.KeyboardArrowDown, stringResource(PlayerRes.string.player_collapse))
                    } else {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.nav_back))
                    }
                }
            }
            // why: on a phone the page has the title right under the video, so the bar repeats it only where no page shows
            if (narrow && !fullscreen) {
                Spacer(Modifier.weight(1f))
            } else {
                Text(
                    playingTitle(n),
                    Modifier.weight(1f).padding(horizontal = Spacing.sm).semantics { heading() },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (!failed && (fullscreen || showLock)) {
                Tip(stringResource(PlayerRes.string.player_lock)) {
                    IconButton(onLock, Modifier.testTag("hud-lock")) {
                        Icon(Icons.Default.Lock, stringResource(PlayerRes.string.player_lock))
                    }
                }
            }
            if (fullscreen && !narrow) PlayerActions(n, compact = true)
            if (narrow && !failed) pickers()
        }
        WatchSessionChip(LocalPlayerActions.current.together(), Modifier.align(Alignment.CenterHorizontally))
    }
}

/** The transport over the picture, for a finger and on a phone's bar: Play in the middle, the 10 s skips beside it, Previous and Next at the ends. */
@Composable
fun HudCenterTransport(
    playing: Boolean,
    live: Boolean,
    narrow: Boolean,
    controller: PlayerController,
    modifier: Modifier = Modifier,
) = BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
    // why: a phone's picture is not much taller than its bars and Play, so the transport moves up from the bottom bar as far as the top one lets it
    val lift = if (narrow) minOf(PLAY_LARGE / 2 + 84.dp - maxHeight / 2, maxHeight / 2 - 76.dp).coerceAtLeast(0.dp) else 0.dp
    val beside = if (live) 2 else 4
    val gap = ((maxWidth - PLAY_LARGE - Sizes.touchTarget * beside) / beside).coerceIn(Spacing.xs, 20.dp)
    Row(
        Modifier.offset(y = -lift).testTag("player-hud-center-transport"),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OverVideoButton(Icons.Default.SkipPrevious, stringResource(PlayerRes.string.player_previous), { controller.perform(PlayerAction.Previous) })
        if (!live) {
            OverVideoButton(Icons.Default.Replay10, stringResource(PlayerRes.string.player_skip_back_10), { controller.perform(PlayerAction.SeekBy(-SEEK_STEP_MS)) }, Modifier.size(Sizes.touchTarget).testTag("hud-skip-back"))
        }
        PlayButton(playing, PLAY_LARGE, 20.dp, controller::togglePlay)
        if (!live) {
            OverVideoButton(Icons.Default.Forward10, stringResource(PlayerRes.string.player_skip_forward_10), { controller.perform(PlayerAction.SeekBy(SEEK_STEP_MS)) }, Modifier.size(Sizes.touchTarget).testTag("hud-skip-forward"))
        }
        OverVideoButton(Icons.Default.SkipNext, stringResource(PlayerRes.string.player_next), { controller.perform(PlayerAction.Next) })
    }
}

private val PLAY_LARGE = 64.dp
private val PLAY_BAR = 56.dp

@Composable
private fun OverVideoButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Tip(label) {
    IconButton(onClick, modifier, colors = IconButtonDefaults.iconButtonColors(containerColor = overVideo(), contentColor = LocalContentColor.current)) { Icon(icon, label) }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Tip(label) { IconButton(onClick, modifier) { Icon(icon, label) } }

/** Play or Pause: a circle while paused that turns into a square of [corner] corners while it plays. */
@Composable
private fun PlayButton(playing: Boolean, size: Dp, corner: Dp, onClick: () -> Unit) {
    val shape by animateDpAsState(if (playing) corner else size / 2, if (reduceMotion()) snap() else tween(200), label = "play corner")
    val label = stringResource(if (playing) PlayerRes.string.player_pause else CoreRes.string.player_play)
    Tip(label) {
        FilledIconButton(onClick, Modifier.size(size).testTag("hud-play-pause"), shape = RoundedCornerShape(shape)) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, label, Modifier.size(if (size == PLAY_LARGE) 32.dp else 24.dp))
        }
    }
}

@Composable
fun HudBottomBar(
    n: NowPlaying,
    es: EngineState,
    c: ControlState,
    chapters: List<Chapter>,
    segmentColors: Map<SegmentCategory, Long>,
    bookmarks: List<Bookmark>,
    timedBelow: List<Comment>,
    preview: SeekPreview<ImageBitmap>?,
    abLoop: AbLoop,
    /** A phone's bar: the time and the page's own buttons over the seek bar; the transport is over the picture and the pickers on the top bar. */
    narrow: Boolean,
    /** A bar from the expanded width class: it has the 10 s skips, the volume's slider and in fullscreen the video's scale. */
    roomy: Boolean,
    /** The last input was a finger, which cannot hover, so the volume's slider stays out. */
    touch: Boolean,
    showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit,
    sleep: SleepState,
    sleepLabel: String,
    sleepDescription: String,
    fullscreen: Boolean,
    panelOpen: Boolean,
    controller: PlayerController,
    onChapterSeek: () -> Unit,
    onChapters: () -> Unit,
    onCycleScale: () -> Unit,
    onClearAbLoop: () -> Unit,
    onPanel: () -> Unit,
    onPip: () -> Unit,
    onFullscreen: () -> Unit,
    pickers: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val seekBar = @Composable { m: Modifier ->
        SeekBar(
            es.positionMillis,
            es.durationMillis,
            es.bufferedMillis,
            chapters,
            n.segments,
            onSeek = { ms ->
                if (chapterAt(ms, chapters) != chapterAt(es.positionMillis, chapters)) onChapterSeek()
                controller.seekTo(ms)
            },
            modifier = m,
            seekableStartMillis = es.seekableStartMillis,
            segmentColors = segmentColors,
            marks = bookmarks.map { it.positionMillis },
            comments = if (c.live) emptyList() else timedBelow,
            preview = preview.takeIf { !c.live },
            loopStartMillis = abLoop.startMillis,
            loopEndMillis = abLoop.endMillis,
            source = n.item.source,
        )
    }
    val place = @Composable { m: Modifier ->
        Row(m, verticalAlignment = Alignment.CenterVertically) {
            // why: the end of the item is the longest text of the bar, so it leaves the room to the sleep timer and the loop
            val endsAt = sleep == SleepState.Off && abLoop.startMillis == null
            HudTime(es, c.live, showRemainingTime, endsAt, if (narrow) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge, onToggleRemainingTime, controller::goLive)
            chapterAt(es.positionMillis, chapters)?.let {
                BoxWithConstraints(Modifier.weight(1f, fill = false).padding(start = Spacing.xs)) {
                    if (maxWidth >= with(LocalDensity.current) { PILL_MIN.toDp() }) HudChapterPill(it.title, onChapters)
                }
            }
            if (sleep != SleepState.Off) {
                Text(
                    sleepLabel,
                    Modifier.padding(start = Spacing.sm).semantics { contentDescription = sleepDescription },
                    maxLines = 1,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            AbLoopChip(abLoop, onClearAbLoop, Modifier.padding(start = Spacing.xs))
        }
    }
    // why: do not clip this container, because SeekBar draws frame previews, moment cards and comment heat above its bounds
    Column(
        modifier
            .fillMaxWidth()
            .barGround()
            .testTag("player-hud-bottom")
            .pointerHoverIcon(PointerIcon.Default)
            .pointerInput(Unit) { detectTapGestures {} }
            .padding(horizontal = if (narrow) Spacing.xs else Spacing.md),
    ) {
        if (narrow) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                place(Modifier.weight(1f).padding(start = Spacing.md))
                PanelButton(panelOpen, onPanel)
                FullscreenButton(fullscreen, onFullscreen)
            }
            seekBar(Modifier.padding(horizontal = Spacing.md))
        } else {
            seekBar(Modifier.padding(horizontal = Spacing.xs))
            ThreeZoneRow(
                left = {
                    Row(Modifier.testTag("hud-zone-left"), verticalAlignment = Alignment.CenterVertically) {
                        VolumeControl(c, controller, slider = roomy, touch = touch)
                        place(Modifier.weight(1f, fill = false).padding(horizontal = Spacing.sm))
                    }
                },
                center = {
                    Row(
                        Modifier.testTag("hud-zone-center"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        BarButton(Icons.Default.SkipPrevious, stringResource(PlayerRes.string.player_previous), { controller.perform(PlayerAction.Previous) })
                        if (roomy && !c.live) {
                            BarButton(Icons.Default.Replay10, stringResource(PlayerRes.string.player_skip_back_10), { controller.perform(PlayerAction.SeekBy(-SEEK_STEP_MS)) }, Modifier.testTag("hud-skip-back"))
                        }
                        PlayButton(es.playing, PLAY_BAR, 18.dp, controller::togglePlay)
                        if (roomy && !c.live) {
                            BarButton(Icons.Default.Forward10, stringResource(PlayerRes.string.player_skip_forward_10), { controller.perform(PlayerAction.SeekBy(SEEK_STEP_MS)) }, Modifier.testTag("hud-skip-forward"))
                        }
                        BarButton(Icons.Default.SkipNext, stringResource(PlayerRes.string.player_next), { controller.perform(PlayerAction.Next) })
                    }
                },
                right = {
                    Row(Modifier.testTag("hud-zone-right"), verticalAlignment = Alignment.CenterVertically) {
                        if (roomy && fullscreen && !n.audioOnly) AspectRatioButton(c.videoScaleMode, onCycleScale)
                        pickers()
                        PanelButton(panelOpen, onPanel)
                        if (!n.audioOnly) PipButton(onPip)
                        FullscreenButton(fullscreen, onFullscreen)
                    }
                },
                modifier = Modifier.padding(bottom = Spacing.sm),
            )
        }
    }
}

// why: a chapter's name cut to a letter or two says nothing, so a bar with less room than this leaves the pill out
private val PILL_MIN = 112.sp

/**
 * The position and the length ("12:30 / 24:00"); a press on the length swaps it with the time left and, with [endsAt], when that ends. What has no room is
 * left out whole: first when it ends, then the position, which the seek bar shows too. A live item has its chip here.
 */
@Composable
private fun HudTime(es: EngineState, live: Boolean, showRemaining: Boolean, endsAt: Boolean, style: TextStyle, onToggle: () -> Unit, onLive: () -> Unit) {
    if (live) return FilterChip(es.atLiveEdge, onLive, { Text(stringResource(PlayerRes.string.player_live)) })
    val figures = style.copy(fontFeatureSettings = "tnum")
    val end = if (showRemaining) formatRemainingTime(es.positionMillis, es.durationMillis) else formatTime(es.durationMillis ?: 0)
    val ending = if (showRemaining && endsAt) formatEndsAt(es.positionMillis, es.durationMillis, es.speed)?.let { "$end · ${stringResource(PlayerRes.string.player_time_ends_at, it)}" } else null
    val toggleLabel = stringResource(if (showRemaining) PlayerRes.string.player_time_show_duration else PlayerRes.string.player_time_show_remaining)
    val mode = stringResource(if (showRemaining) PlayerRes.string.player_time_remaining else PlayerRes.string.player_time_duration)
    val position = formatTime(es.positionMillis)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints {
        val target = with(LocalDensity.current) { Sizes.touchTarget.roundToPx() }
        val room = constraints.maxWidth - measurer.measure(position + TIME_BREAK, figures).size.width
        val beside = listOfNotNull(ending, end).firstOrNull { maxOf(target, measurer.measure(it, figures, softWrap = false, maxLines = 1).size.width) <= room }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (beside != null) {
                Text(position, Modifier.testTag("hud-time-current"), style = figures, maxLines = 1)
                Text(TIME_BREAK, Modifier.clearAndSetSemantics {}, style = figures, maxLines = 1)
            }
            Box(
                Modifier.sizeIn(minWidth = Sizes.touchTarget, minHeight = Sizes.touchTarget).clip(MaterialTheme.shapes.small)
                    .clickable(onClickLabel = toggleLabel, role = Role.Button, onClick = onToggle)
                    .semantics { stateDescription = mode }
                    .testTag("hud-time-end"),
                contentAlignment = Alignment.CenterStart,
            ) { Text(beside ?: end, style = figures, softWrap = false, maxLines = 1) }
        }
    }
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

@Composable
fun HudPickers(
    c: ControlState,
    es: EngineState,
    translations: List<String>,
    overlayDrawerAvailable: Boolean,
    menu: Menu?,
    setMenu: (Menu?) -> Unit,
    optionRows: List<OptRow>,
    sheetOptions: Boolean,
    controller: PlayerController,
    onToggleDrawer: (PlayerDrawerTab) -> Unit,
) {
    if (c.subtitlesMenu) {
        Box {
            Tip(stringResource(CoreRes.string.player_subtitles)) {
                IconButton({
                    if (overlayDrawerAvailable) onToggleDrawer(PlayerDrawerTab.SUBTITLES) else setMenu(Menu.Subtitles)
                }) {
                    Icon(if (es.selectedSubtitle != null) Icons.Default.ClosedCaption else Icons.Default.ClosedCaptionOff, stringResource(CoreRes.string.player_subtitles))
                }
            }
            if (!overlayDrawerAvailable) {
                SubtitleMenu(
                    menu == Menu.Subtitles,
                    { setMenu(null) },
                    c.subtitles,
                    es.selectedSubtitle,
                    controller::selectSubtitle,
                    onTranslate = if (translations.isEmpty()) null else ({ setMenu(Menu.Translate) }),
                )
            }
        }
    }
    Box {
        Tip(stringResource(PlayerRes.string.player_settings)) {
            IconButton({
                if (overlayDrawerAvailable) onToggleDrawer(PlayerDrawerTab.OPTIONS) else setMenu(Menu.Settings)
            }) {
                Icon(Icons.Default.Settings, stringResource(PlayerRes.string.player_settings))
            }
        }
        if (!overlayDrawerAvailable) {
            PlayerOptions(menu == Menu.Settings, { setMenu(null) }, sheet = sheetOptions, optionRows)
        }
    }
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
private fun PipButton(onPip: () -> Unit) {
    Tip(stringResource(PlayerRes.string.player_pip)) {
        IconButton(onPip) { Icon(Icons.Default.PictureInPictureAlt, stringResource(PlayerRes.string.player_pip)) }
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
            Slider(c.volume, controller::setVolume, Modifier.width(84.dp).testTag("hud-volume-slider").semantics { contentDescription = volume }, interactionSource = drag)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScope.HudOverlayPanel(
    drawerTab: PlayerDrawerTab?,
    maxWidth: Dp,
    maxHeight: Dp,
    n: NowPlaying,
    es: EngineState,
    c: ControlState,
    chapters: List<Chapter>,
    translations: List<String>,
    optionRows: List<OptRow>,
    subtitleAppearance: SubtitleAppearance,
    subtitleDelayRange: LongRange,
    queue: PlayerQueue,
    onSelectTab: (PlayerDrawerTab) -> Unit,
    onClose: () -> Unit,
    onOpenTranslate: () -> Unit,
    onSelectSubtitle: (String?) -> Unit,
    onSubtitleScale: (Float) -> Unit,
    onSubtitleBgAlpha: (Float) -> Unit,
    onSubtitleDelay: (Long) -> Unit,
    onSeek: (Long) -> Unit,
) {
    val reduce = reduceMotion()
    val tabs = remember(c.subtitlesMenu, chapters) { availableDrawerTabs(c.subtitlesMenu, chapters.isNotEmpty()) }
    val active = drawerTab?.let { resolveDrawerTab(it, tabs) }
    val compactSheet = maxWidth < SIDE_SHEET_BREAKPOINT

    if (compactSheet) {
        val current = active ?: return
        MaterialTheme(colorScheme = hudDarkColorScheme()) {
            ModalBottomSheet(
                onDismissRequest = onClose,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                HudOverlayPanelContent(
                    tabs = tabs,
                    current = current,
                    showClose = false,
                    n = n,
                    es = es,
                    c = c,
                    chapters = chapters,
                    translations = translations,
                    optionRows = optionRows,
                    subtitleAppearance = subtitleAppearance,
                    subtitleDelayRange = subtitleDelayRange,
                    queue = queue,
                    onSelectTab = onSelectTab,
                    onClose = onClose,
                    onOpenTranslate = onOpenTranslate,
                    onSelectSubtitle = onSelectSubtitle,
                    onSubtitleScale = onSubtitleScale,
                    onSubtitleBgAlpha = onSubtitleBgAlpha,
                    onSubtitleDelay = onSubtitleDelay,
                    onSeek = onSeek,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = (maxHeight * 0.78f).coerceAtLeast(240.dp))
                        .testTag("player-hud-drawer"),
                )
            }
        }
        return
    }

    val drawerWidth = minOf(380.dp, (maxWidth * 0.42f).coerceAtLeast(280.dp))
    val topPad = if (maxHeight < 480.dp) 52.dp else 64.dp
    val bottomPad = if (maxHeight < 480.dp) 88.dp else 104.dp

    AnimatedVisibility(
        visible = active != null,
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(top = topPad, bottom = bottomPad)
            .width(drawerWidth)
            .fillMaxHeight(),
        enter = if (reduce) EnterTransition.None else fadeIn() + slideInHorizontally { it / 2 },
        exit = if (reduce) ExitTransition.None else slideOutHorizontally { it / 2 } + fadeOut(),
    ) {
        val current = active ?: return@AnimatedVisibility
        MaterialTheme(colorScheme = hudDarkColorScheme()) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("player-hud-drawer")
                    .pointerHoverIcon(PointerIcon.Default)
                    .pointerInput(Unit) { detectTapGestures {} },
                shape = SIDE_SHEET_SHAPE,
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 2.dp,
                shadowElevation = 6.dp,
            ) {
                HudOverlayPanelContent(
                    tabs = tabs,
                    current = current,
                    showClose = true,
                    n = n,
                    es = es,
                    c = c,
                    chapters = chapters,
                    translations = translations,
                    optionRows = optionRows,
                    subtitleAppearance = subtitleAppearance,
                    subtitleDelayRange = subtitleDelayRange,
                    queue = queue,
                    onSelectTab = onSelectTab,
                    onClose = onClose,
                    onOpenTranslate = onOpenTranslate,
                    onSelectSubtitle = onSelectSubtitle,
                    onSubtitleScale = onSubtitleScale,
                    onSubtitleBgAlpha = onSubtitleBgAlpha,
                    onSubtitleDelay = onSubtitleDelay,
                    onSeek = onSeek,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun HudOverlayPanelContent(
    tabs: List<PlayerDrawerTab>,
    current: PlayerDrawerTab,
    showClose: Boolean,
    n: NowPlaying,
    es: EngineState,
    c: ControlState,
    chapters: List<Chapter>,
    translations: List<String>,
    optionRows: List<OptRow>,
    subtitleAppearance: SubtitleAppearance,
    subtitleDelayRange: LongRange,
    queue: PlayerQueue,
    onSelectTab: (PlayerDrawerTab) -> Unit,
    onClose: () -> Unit,
    onOpenTranslate: () -> Unit,
    onSelectSubtitle: (String?) -> Unit,
    onSubtitleScale: (Float) -> Unit,
    onSubtitleBgAlpha: (Float) -> Unit,
    onSubtitleDelay: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var optionsSub by remember(current) { mutableStateOf<OptRow.Drillable?>(null) }
    val tabLabels = tabs.map { stringResource(drawerTabLabel(it)) }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(start = Spacing.sm, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChipTabs(
                tabs.mapIndexed { i, tab -> ChipTab(tabLabels[i], Modifier.testTag("hud-drawer-tab-${tab.name.lowercase()}")) },
                selected = tabs.indexOf(current).coerceAtLeast(0),
                onSelect = { onSelectTab(tabs[it]) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = Spacing.sm),
            )
            if (showClose) {
                Tip(stringResource(CoreRes.string.common_close)) {
                    IconButton(onClose) { Icon(Icons.Default.Close, stringResource(CoreRes.string.common_close)) }
                }
            }
        }
        HorizontalDivider()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (current) {
                PlayerDrawerTab.OPTIONS -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    PlayerOptionsBody(optionRows, onDismiss = onClose, sub = optionsSub, onSub = { optionsSub = it })
                }

                PlayerDrawerTab.SUBTITLES -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).selectableGroup()) {
                    val off = stringResource(CoreRes.string.common_off)
                    ListItem(
                        headlineContent = { Text(off) },
                        leadingContent = { RadioButton(es.selectedSubtitle == null, null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.selectable(es.selectedSubtitle == null, role = Role.RadioButton) { onSelectSubtitle(null) },
                    )
                    c.subtitles.forEach { t ->
                        val selected = t.id == es.selectedSubtitle
                        ListItem(
                            headlineContent = { LanguageText(t.language, t.label ?: languageLabel(t.language)) },
                            leadingContent = { RadioButton(selected, null) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.selectable(selected, role = Role.RadioButton) { onSelectSubtitle(t.id) },
                        )
                    }
                    if (translations.isNotEmpty()) {
                        HorizontalDivider(Modifier.padding(vertical = Spacing.xs))
                        ListItem(
                            headlineContent = { Text(stringResource(PlayerRes.string.player_subtitles_translate)) },
                            leadingContent = { Icon(Icons.Default.Translate, null) },
                            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable(onClick = onOpenTranslate),
                        )
                    }
                    HorizontalDivider(Modifier.padding(vertical = Spacing.xs))
                    SubtitleTuningSection(
                        appearance = subtitleAppearance,
                        delayMillis = es.subtitleDelayMillis,
                        delayRange = subtitleDelayRange,
                        onScale = onSubtitleScale,
                        onBgAlpha = onSubtitleBgAlpha,
                        onDelay = onSubtitleDelay,
                    )
                }

                PlayerDrawerTab.CHAPTERS -> ChapterList(
                    chapters,
                    rememberThumbnailCandidates(n.item),
                    n.item.source,
                    n.item.type,
                    es.positionMillis,
                    es.durationMillis,
                    onSeek = onSeek,
                    Modifier.fillMaxSize(),
                )

                PlayerDrawerTab.QUEUE -> QueuePanel(queue, LocalPlayerActions.current.menu, modifier = Modifier.fillMaxSize(), playing = n.item)
            }
        }
    }
}

private fun drawerTabLabel(tab: PlayerDrawerTab) = when (tab) {
    PlayerDrawerTab.OPTIONS -> PlayerRes.string.player_settings
    PlayerDrawerTab.SUBTITLES -> CoreRes.string.player_subtitles
    PlayerDrawerTab.CHAPTERS -> PlayerRes.string.player_chapters
    PlayerDrawerTab.QUEUE -> CoreRes.string.queue_title
}

fun availableDrawerTabs(subtitlesMenu: Boolean, hasChapters: Boolean): List<PlayerDrawerTab> = buildList {
    add(PlayerDrawerTab.OPTIONS)
    if (subtitlesMenu) add(PlayerDrawerTab.SUBTITLES)
    if (hasChapters) add(PlayerDrawerTab.CHAPTERS)
    add(PlayerDrawerTab.QUEUE)
}

fun resolveDrawerTab(requested: PlayerDrawerTab, available: List<PlayerDrawerTab>): PlayerDrawerTab = if (requested in available) requested else PlayerDrawerTab.QUEUE
