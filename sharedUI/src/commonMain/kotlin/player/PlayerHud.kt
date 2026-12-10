package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaptionOff
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ControlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SeekPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SleepState
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalAccessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.TybaDark
import io.gitlab.marcosfariasdev.tyba.sharedui.TybaHighContrast
import io.gitlab.marcosfariasdev.tyba.sharedui.corrected
import io.gitlab.marcosfariasdev.tyba.sharedui.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_collapse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_exit_fullscreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_fullscreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_live
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_mute
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_open_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_pause
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_pip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_play
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_previous
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_queue_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_queue_show
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_subtitles
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_subtitles_translate
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_time_duration
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_time_remaining
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_time_show_duration
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_time_show_remaining
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_unmute
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_volume
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_title
import org.jetbrains.compose.resources.stringResource

private val HUD_CAPSULE_SHAPE = RoundedCornerShape(24.dp)
private val HUD_COMPACT_CAPSULE_SHAPE = RoundedCornerShape(20.dp)
private val HUD_DRAWER_SHAPE = RoundedCornerShape(24.dp)

@Composable
@ReadOnlyComposable
internal fun hudCapsuleColor(): Color = if (LocalAccessibility.current.highContrast) Color.Black else Color(0xB8111118)

@Composable
@ReadOnlyComposable
internal fun hudDrawerColor(): Color = if (LocalAccessibility.current.highContrast) Color.Black else Color(0xD9111118)

@Composable
@ReadOnlyComposable
internal fun hudBorderColor(): Color = if (LocalAccessibility.current.highContrast) Color.White else Color.White.copy(alpha = 0.16f)

@Composable
@ReadOnlyComposable
internal fun hudDarkColorScheme(): ColorScheme {
    val a = LocalAccessibility.current
    return when {
        a.highContrast -> TybaHighContrast
        MaterialTheme.colorScheme.surface.luminance() < 0.5f -> MaterialTheme.colorScheme
        else -> a.matrix?.let(TybaDark::corrected) ?: TybaDark
    }
}

@Composable
internal fun HudTopChrome(
    n: NowPlaying,
    fullscreen: Boolean,
    narrow: Boolean,
    failed: Boolean,
    inset: Dp,
    onCollapse: () -> Unit,
    pickers: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val capsule = hudCapsuleColor()
    val border = hudBorderColor()
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = inset, vertical = inset),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // why: floating translucent pill keeps the video edges unobstructed while grouping Back/Collapse and the title (ADR 0159)
        Row(
            Modifier
                .weight(1f, fill = false)
                .background(capsule, CircleShape)
                .border(1.dp, border, CircleShape)
                .testTag("player-hud-top")
                .pointerHoverIcon(PointerIcon.Default)
                .pointerInput(Unit) { detectTapGestures {} }
                .padding(horizontal = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tip(stringResource(if (fullscreen) Res.string.player_collapse else Res.string.nav_back)) {
                IconButton(onCollapse) {
                    if (fullscreen) {
                        Icon(Icons.Default.KeyboardArrowDown, stringResource(Res.string.player_collapse))
                    } else {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nav_back))
                    }
                }
            }
            Text(
                rememberBranded(n.item).title,
                Modifier.weight(1f, fill = false).padding(end = Spacing.md).semantics { heading() },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (fullscreen || (narrow && !failed)) {
            Row(
                Modifier
                    .padding(start = Spacing.sm)
                    .background(capsule, CircleShape)
                    .border(1.dp, border, CircleShape)
                    .pointerHoverIcon(PointerIcon.Default)
                    .pointerInput(Unit) { detectTapGestures {} }
                    .padding(horizontal = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (fullscreen) PlayerActions(n, compact = true)
                if (narrow && !failed) pickers()
            }
        }
    }
}

@Composable
internal fun HudCenterTransport(
    playing: Boolean,
    controller: PlayerController,
    modifier: Modifier = Modifier,
) {
    val capsule = hudCapsuleColor()
    val border = hudBorderColor()
    Row(
        modifier.testTag("player-hud-center-transport"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tip(stringResource(Res.string.player_previous)) {
            IconButton(
                { controller.perform(PlayerAction.Previous) },
                Modifier.size(IconButtonDefaults.mediumContainerSize()).background(capsule, CircleShape).border(1.dp, border, CircleShape),
            ) {
                Icon(Icons.Default.SkipPrevious, stringResource(Res.string.player_previous), Modifier.size(32.dp))
            }
        }
        Tip(stringResource(if (playing) Res.string.player_pause else Res.string.player_play)) {
            // why: the one control the thumb aims for over moving video; 72dp sits between the 56dp skips and the 96dp large token
            IconButton(
                controller::togglePlay,
                Modifier.padding(horizontal = 24.dp).size(72.dp).background(capsule, CircleShape).border(1.dp, border, CircleShape),
            ) {
                if (playing) {
                    Icon(Icons.Default.Pause, stringResource(Res.string.player_pause), Modifier.size(44.dp))
                } else {
                    Icon(Icons.Default.PlayArrow, stringResource(Res.string.player_play), Modifier.size(44.dp))
                }
            }
        }
        Tip(stringResource(Res.string.player_next)) {
            IconButton(
                { controller.perform(PlayerAction.Next) },
                Modifier.size(IconButtonDefaults.mediumContainerSize()).background(capsule, CircleShape).border(1.dp, border, CircleShape),
            ) {
                Icon(Icons.Default.SkipNext, stringResource(Res.string.player_next), Modifier.size(32.dp))
            }
        }
    }
}

@Composable
internal fun HudBottomCapsule(
    n: NowPlaying,
    es: EngineState,
    c: ControlState,
    chapters: List<Chapter>,
    segmentColors: Map<SegmentCategory, Long>,
    bookmarks: List<Bookmark>,
    timedBelow: List<Comment>,
    preview: SeekPreview<ImageBitmap>?,
    narrow: Boolean,
    showVolume: Boolean,
    volumeSlider: Boolean,
    showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit,
    sleep: SleepState,
    sleepLabel: String,
    sleepDescription: String,
    fullscreen: Boolean,
    panelOpen: Boolean,
    inset: Dp,
    controller: PlayerController,
    onChapterSeek: () -> Unit,
    onChapters: () -> Unit,
    onPanel: () -> Unit,
    onPip: () -> Unit,
    onFullscreen: () -> Unit,
    pickers: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = if (narrow) HUD_COMPACT_CAPSULE_SHAPE else HUD_CAPSULE_SHAPE
    // why: do not clip this container, because SeekBar draws frame previews, moment cards and comment heat above its bounds
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = inset, vertical = inset)
            .background(hudCapsuleColor(), shape)
            .border(1.dp, hudBorderColor(), shape)
            .testTag("player-hud-bottom")
            .pointerHoverIcon(PointerIcon.Default)
            .pointerInput(Unit) { detectTapGestures {} }
            .padding(horizontal = if (narrow) Spacing.sm else Spacing.md, vertical = Spacing.xs),
    ) {
        HudSeekRow(
            n = n,
            es = es,
            c = c,
            chapters = chapters,
            segmentColors = segmentColors,
            bookmarks = bookmarks,
            timedBelow = timedBelow,
            preview = preview,
            showRemainingTime = showRemainingTime,
            onToggleRemainingTime = onToggleRemainingTime,
            controller = controller,
            onChapterSeek = onChapterSeek,
        )
        if (narrow) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    chapterAt(es.positionMillis, chapters)?.let {
                        HudChapterPill(it.title, onChapters, Modifier.weight(1f, fill = false))
                    }
                    if (sleep != SleepState.Off) {
                        Text(
                            sleepLabel,
                            Modifier.padding(start = Spacing.xs).semantics { contentDescription = sleepDescription },
                            maxLines = 1,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                PanelButton(panelOpen, onPanel)
                if (!n.audioOnly) PipButton(onPip)
                FullscreenButton(fullscreen, onFullscreen)
            }
        } else {
            ThreeZoneRow(
                left = {
                    Row(Modifier.testTag("hud-zone-left"), verticalAlignment = Alignment.CenterVertically) {
                        if (showVolume) VolumeControl(c, controller, slider = volumeSlider)
                        chapterAt(es.positionMillis, chapters)?.let {
                            HudChapterPill(it.title, onChapters, Modifier.padding(start = Spacing.xs).weight(1f, fill = false))
                        }
                        if (sleep != SleepState.Off) {
                            Text(
                                sleepLabel,
                                Modifier.padding(start = Spacing.sm).semantics { contentDescription = sleepDescription },
                                maxLines = 1,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                },
                center = {
                    Row(Modifier.testTag("hud-zone-center"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Tip(stringResource(Res.string.player_previous)) {
                            IconButton({ controller.perform(PlayerAction.Previous) }) {
                                Icon(Icons.Default.SkipPrevious, stringResource(Res.string.player_previous))
                            }
                        }
                        val highContrast = LocalAccessibility.current.highContrast
                        Tip(stringResource(if (es.playing) Res.string.player_pause else Res.string.player_play)) {
                            IconButton(
                                controller::togglePlay,
                                Modifier
                                    .size(44.dp)
                                    .background(if (highContrast) MaterialTheme.colorScheme.primary else Color.White, CircleShape)
                                    .testTag("hud-play-pause"),
                            ) {
                                val tint = if (highContrast) MaterialTheme.colorScheme.onPrimary else Color(0xFF111118)
                                if (es.playing) {
                                    Icon(Icons.Default.Pause, stringResource(Res.string.player_pause), tint = tint)
                                } else {
                                    Icon(Icons.Default.PlayArrow, stringResource(Res.string.player_play), tint = tint)
                                }
                            }
                        }
                        Tip(stringResource(Res.string.player_next)) {
                            IconButton({ controller.perform(PlayerAction.Next) }) {
                                Icon(Icons.Default.SkipNext, stringResource(Res.string.player_next))
                            }
                        }
                    }
                },
                right = {
                    Row(Modifier.testTag("hud-zone-right"), verticalAlignment = Alignment.CenterVertically) {
                        pickers()
                        PanelButton(panelOpen, onPanel)
                        if (!n.audioOnly) PipButton(onPip)
                        FullscreenButton(fullscreen, onFullscreen)
                    }
                },
            )
        }
    }
}

@Composable
private fun HudSeekRow(
    n: NowPlaying,
    es: EngineState,
    c: ControlState,
    chapters: List<Chapter>,
    segmentColors: Map<SegmentCategory, Long>,
    bookmarks: List<Bookmark>,
    timedBelow: List<Comment>,
    preview: SeekPreview<ImageBitmap>?,
    showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit,
    controller: PlayerController,
    onChapterSeek: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (c.live) {
            FilterChip(es.atLiveEdge, { controller.goLive() }, { Text(stringResource(Res.string.player_live)) })
        } else {
            Text(
                formatTime(es.positionMillis),
                Modifier.testTag("hud-time-current"),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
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
            modifier = Modifier.weight(1f),
            seekableStartMillis = es.seekableStartMillis,
            segmentColors = segmentColors,
            marks = bookmarks.map { it.positionMillis },
            comments = if (c.live) emptyList() else timedBelow,
            preview = preview.takeIf { !c.live },
        )
        if (!c.live) {
            val endText = if (showRemainingTime) formatRemainingTime(es.positionMillis, es.durationMillis) else formatTime(es.durationMillis ?: 0)
            val toggleLabel = stringResource(if (showRemainingTime) Res.string.player_time_show_duration else Res.string.player_time_show_remaining)
            val modeDescription = stringResource(if (showRemainingTime) Res.string.player_time_remaining else Res.string.player_time_duration)
            Text(
                endText,
                Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClickLabel = toggleLabel, role = Role.Button, onClick = onToggleRemainingTime)
                    .semantics { stateDescription = modeDescription }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("hud-time-end"),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
    }
}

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
    val open = stringResource(Res.string.player_open_chapters)
    Row(
        modifier
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(onClickLabel = open, role = Role.Button, onClick = onClick)
            .padding(start = Spacing.md, end = Spacing.sm, top = 6.dp, bottom = 6.dp)
            .testTag("hud-chapter-pill"),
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

@Composable
internal fun HudPickers(
    c: ControlState,
    es: EngineState,
    n: NowPlaying,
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
            Tip(stringResource(Res.string.player_subtitles)) {
                IconButton({
                    if (overlayDrawerAvailable) onToggleDrawer(PlayerDrawerTab.SUBTITLES) else setMenu(Menu.Subtitles)
                }) {
                    Icon(if (es.selectedSubtitle != null) Icons.Default.ClosedCaption else Icons.Default.ClosedCaptionOff, stringResource(Res.string.player_subtitles))
                }
            }
            if (!overlayDrawerAvailable) {
                SubtitleMenu(
                    menu == Menu.Subtitles,
                    { setMenu(null) },
                    es.subtitleTracks,
                    es.selectedSubtitle,
                    controller::selectSubtitle,
                    onTranslate = if (translations.isEmpty()) null else ({ setMenu(Menu.Translate) }),
                )
            }
        }
    }
    Box {
        Tip(stringResource(Res.string.player_settings)) {
            IconButton({
                if (overlayDrawerAvailable) onToggleDrawer(PlayerDrawerTab.OPTIONS) else setMenu(Menu.Settings)
            }) {
                Icon(Icons.Default.Settings, stringResource(Res.string.player_settings))
            }
        }
        if (!overlayDrawerAvailable) {
            PlayerOptions(menu == Menu.Settings, { setMenu(null) }, sheet = sheetOptions, optionRows)
        }
    }
}

@Composable
private fun PanelButton(panelOpen: Boolean, onPanel: () -> Unit) {
    Tip(stringResource(if (panelOpen) Res.string.player_queue_hide else Res.string.player_queue_show)) {
        IconButton(onPanel) {
            Icon(
                Icons.AutoMirrored.Filled.ViewSidebar,
                stringResource(if (panelOpen) Res.string.player_queue_hide else Res.string.player_queue_show),
            )
        }
    }
}

@Composable
private fun PipButton(onPip: () -> Unit) {
    Tip(stringResource(Res.string.player_pip)) {
        IconButton(onPip) { Icon(Icons.Default.PictureInPictureAlt, stringResource(Res.string.player_pip)) }
    }
}

@Composable
private fun FullscreenButton(fullscreen: Boolean, onFullscreen: () -> Unit) {
    Tip(stringResource(if (fullscreen) Res.string.player_exit_fullscreen else Res.string.player_fullscreen)) {
        IconButton(onFullscreen) {
            if (fullscreen) {
                Icon(Icons.Default.FullscreenExit, stringResource(Res.string.player_exit_fullscreen))
            } else {
                Icon(Icons.Default.Fullscreen, stringResource(Res.string.player_fullscreen))
            }
        }
    }
}

@Composable
private fun VolumeControl(c: ControlState, controller: PlayerController, slider: Boolean) {
    Tip(stringResource(if (c.muted) Res.string.player_unmute else Res.string.player_mute)) {
        IconButton(controller::toggleMute) {
            if (c.muted) {
                Icon(Icons.AutoMirrored.Filled.VolumeOff, stringResource(Res.string.player_unmute))
            } else {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, stringResource(Res.string.player_mute))
            }
        }
    }
    if (slider) {
        val label = stringResource(Res.string.player_volume)
        Slider(
            c.volume,
            controller::setVolume,
            Modifier.width(84.dp).semantics { contentDescription = label },
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
        )
    }
}

@Composable
internal fun BoxScope.HudSideDrawer(
    drawerTab: PlayerDrawerTab?,
    maxWidth: Dp,
    maxHeight: Dp,
    n: NowPlaying,
    es: EngineState,
    c: ControlState,
    chapters: List<Chapter>,
    translations: List<String>,
    optionRows: List<OptRow>,
    library: Library,
    onSelectTab: (PlayerDrawerTab) -> Unit,
    onClose: () -> Unit,
    onOpenTranslate: () -> Unit,
    onSelectSubtitle: (String?) -> Unit,
    onSeek: (Long) -> Unit,
    onPlayQueue: (QueueEntry) -> Unit,
) {
    val reduce = reduceMotion()
    val tabs = remember(c.subtitlesMenu, chapters) { availableDrawerTabs(c.subtitlesMenu, chapters.isNotEmpty()) }
    val active = drawerTab?.let { resolveDrawerTab(it, tabs) }
    val drawerWidth = if (maxWidth >= 600.dp) {
        minOf(360.dp, (maxWidth * 0.42f).coerceAtLeast(260.dp))
    } else {
        minOf(320.dp, (maxWidth - Spacing.md * 2).coerceAtLeast(220.dp))
    }
    val topPad = if (maxHeight < 480.dp) 56.dp else 68.dp
    val bottomPad = if (maxHeight < 480.dp) 96.dp else 108.dp
    val endPad = if (maxWidth < 600.dp) Spacing.sm else Spacing.md

    AnimatedVisibility(
        visible = active != null,
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(top = topPad, bottom = bottomPad, end = endPad)
            .width(drawerWidth),
        enter = if (reduce) EnterTransition.None else fadeIn() + slideInHorizontally { it / 2 },
        exit = if (reduce) ExitTransition.None else slideOutHorizontally { it / 2 } + fadeOut(),
    ) {
        val current = active ?: return@AnimatedVisibility
        var optionsSub by remember(current) { mutableStateOf<OptRow.Sub?>(null) }
        MaterialTheme(colorScheme = hudDarkColorScheme()) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("player-hud-drawer")
                    .pointerHoverIcon(PointerIcon.Default)
                    .pointerInput(Unit) { detectTapGestures {} },
                shape = HUD_DRAWER_SHAPE,
                color = hudDrawerColor(),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, hudBorderColor()),
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = Spacing.sm, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            tabs.forEach { tab ->
                                FilterChip(
                                    selected = tab == current,
                                    onClick = { onSelectTab(tab) },
                                    label = { Text(stringResource(drawerTabLabel(tab)), maxLines = 1) },
                                    modifier = Modifier.testTag("hud-drawer-tab-${tab.name.lowercase()}"),
                                )
                            }
                        }
                        Tip(stringResource(Res.string.common_close)) {
                            IconButton(onClose) { Icon(Icons.Default.Close, stringResource(Res.string.common_close)) }
                        }
                    }
                    HorizontalDivider()
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (current) {
                            PlayerDrawerTab.OPTIONS -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                                PlayerOptionsBody(optionRows, onDismiss = onClose, sub = optionsSub, onSub = { optionsSub = it })
                            }

                            PlayerDrawerTab.SUBTITLES -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).selectableGroup()) {
                                val off = stringResource(Res.string.common_off)
                                ListItem(
                                    headlineContent = { Text(off) },
                                    leadingContent = { RadioButton(es.selectedSubtitle == null, null) },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    modifier = Modifier.selectable(es.selectedSubtitle == null, role = Role.RadioButton) { onSelectSubtitle(null) },
                                )
                                es.subtitleTracks.forEach { t ->
                                    val label = t.label ?: languageLabel(t.language)
                                    val selected = t.id == es.selectedSubtitle
                                    ListItem(
                                        headlineContent = { Text(label) },
                                        leadingContent = { RadioButton(selected, null) },
                                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                        modifier = Modifier.selectable(selected, role = Role.RadioButton) { onSelectSubtitle(t.id) },
                                    )
                                }
                                if (translations.isNotEmpty()) {
                                    HorizontalDivider(Modifier.padding(vertical = Spacing.xs))
                                    ListItem(
                                        headlineContent = { Text(stringResource(Res.string.player_subtitles_translate)) },
                                        leadingContent = { Icon(Icons.Default.Translate, null) },
                                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                        modifier = Modifier.clickable(onClick = onOpenTranslate),
                                    )
                                }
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

                            PlayerDrawerTab.QUEUE -> QueuePanel(
                                library,
                                onPlay = onPlayQueue,
                                modifier = Modifier.fillMaxSize(),
                                playing = n.item,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun drawerTabLabel(tab: PlayerDrawerTab) = when (tab) {
    PlayerDrawerTab.OPTIONS -> Res.string.player_settings
    PlayerDrawerTab.SUBTITLES -> Res.string.player_subtitles
    PlayerDrawerTab.CHAPTERS -> Res.string.player_chapters
    PlayerDrawerTab.QUEUE -> Res.string.queue_title
}

internal fun availableDrawerTabs(subtitlesMenu: Boolean, hasChapters: Boolean): List<PlayerDrawerTab> = buildList {
    add(PlayerDrawerTab.OPTIONS)
    if (subtitlesMenu) add(PlayerDrawerTab.SUBTITLES)
    if (hasChapters) add(PlayerDrawerTab.CHAPTERS)
    add(PlayerDrawerTab.QUEUE)
}

internal fun resolveDrawerTab(requested: PlayerDrawerTab, available: List<PlayerDrawerTab>): PlayerDrawerTab = if (requested in available) requested else PlayerDrawerTab.QUEUE
