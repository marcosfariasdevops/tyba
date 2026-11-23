package io.gitlab.marcosfariasdev.tyba.ui.player

import io.gitlab.marcosfariasdev.tyba.ui.LocalKeymap
import io.gitlab.marcosfariasdev.tyba.ui.rememberPref
import io.gitlab.marcosfariasdev.tyba.ui.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.ui.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.ui.paneSizeClass
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.ui.TopEdgeTitleBar
import io.gitlab.marcosfariasdev.tyba.ui.WindowTitleBar
import io.gitlab.marcosfariasdev.tyba.ui.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.ui.LinkedText
import io.gitlab.marcosfariasdev.tyba.core.library.LinkContext
import androidx.compose.foundation.layout.size
import io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.ui.OnScrim
import io.gitlab.marcosfariasdev.tyba.ui.Scrim
import io.gitlab.marcosfariasdev.tyba.ui.ThemedSnackbarHost
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.ui.reduceMotion
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.expandIn
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AdaptStrategy
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.DockedEdge
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffold
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffoldDefaults
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldDestinationItem
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberDragToResizeState
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.rememberSupportingPaneScaffoldNavigator
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.ui.levitatedSheet
import io.gitlab.marcosfariasdev.tyba.ui.windowMargin
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import io.gitlab.marcosfariasdev.tyba.ui.rememberBranded
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import io.gitlab.marcosfariasdev.tyba.ui.Sizes
import io.gitlab.marcosfariasdev.tyba.ui.Avatar
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.material.icons.filled.BrightnessMedium
import io.gitlab.marcosfariasdev.tyba.core.library.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.core.library.SystemVolumePref
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.CoroutineScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.player.NormalizeVolumePref
import io.gitlab.marcosfariasdev.tyba.core.player.SkipSilencePref
import io.gitlab.marcosfariasdev.tyba.core.player.SleepState
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Crop169
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.TextButton
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.IconToggleButton
import androidx.compose.material.icons.filled.ClosedCaptionOff
import androidx.compose.material.icons.filled.RecordVoiceOver
import io.gitlab.marcosfariasdev.tyba.core.player.ControlState
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.core.player.controlState
import io.gitlab.marcosfariasdev.tyba.core.player.showsMusicPlayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import io.gitlab.marcosfariasdev.tyba.core.library.Gesture
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.scaleOut
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromQueue
import io.gitlab.marcosfariasdev.tyba.core.player.CommentsMode
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.SpeakerNotesOff
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.segmentColors
import io.gitlab.marcosfariasdev.tyba.core.player.SPEEDS
import io.gitlab.marcosfariasdev.tyba.ui.creatorLink
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.semantics
import io.gitlab.marcosfariasdev.tyba.core.library.GestureSettings
import io.gitlab.marcosfariasdev.tyba.core.library.gestures
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flowOf
import androidx.compose.material.icons.filled.Flag
import io.gitlab.marcosfariasdev.tyba.core.library.Bookmark
import io.gitlab.marcosfariasdev.tyba.core.library.bookmarksOf
import io.gitlab.marcosfariasdev.tyba.ui.BookmarkNoteDialog
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(player: PlayerUi, onCollapse: () -> Unit, titleBar: Boolean = false) {
    val reduce = reduceMotion()
    val controller = player.controller
    val platform = player.platform
    val engine = platform.engine
    val np by controller.nowPlaying.collectAsState()
    val es by engine.state.collectAsState()
    val fullscreen by platform.windowMode.fullscreen.collectAsState()
    val inPip by platform.windowMode.inPictureInPicture.collectAsState()
    val gestures by remember(player.library) { player.library.gestures() }.collectAsState(GestureSettings())
    val levels = platform.levels
    val systemVolume = rememberPref(player.library, SystemVolumePref).value
    val systemBrightness = rememberPref(player.library, SystemBrightnessPref).value
    DisposableEffect(levels, systemBrightness) {
        levels.playerShown(true, systemBrightness)
        onDispose { levels.playerShown(false, systemBrightness) }
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val collapseTo = rememberUpdatedState(onCollapse)
    val s = remember(player) { PlayerScreenState(player, scope, { collapseTo.value() }) }
    // why: the side panel is the supporting pane of Material's supporting-pane layout: beside the video where the window has room for two panes, a bottom sheet under the video otherwise
    val window = currentWindowAdaptiveInfoV2()
    val directive = calculatePaneScaffoldDirective(window)
    val multiPane = directive.maxHorizontalPartitions > 1
    val sheetSize = rememberDragToResizeState(DockedEdge.Bottom)
    val panes = rememberSupportingPaneScaffoldNavigator<Nothing>(
        scaffoldDirective = directive,
        // why: no scrim, so the video and its controls stay in reach while the sheet is up, as they did beside the panel stacked under the video
        adaptStrategies = SupportingPaneScaffoldDefaults.adaptStrategies(
            supportingPaneAdaptStrategy = AdaptStrategy.Levitate(Alignment.BottomCenter, dragToResizeState = sheetSize).onlyIfSinglePane(directive),
        ),
        // why: beside the video the panel starts open, as before; on one pane it starts closed so the sheet does not cover the title and actions
        initialDestinationHistory = remember { if (multiPane) PanelOpen else PanelClosed },
    )
    val panelOpen = panes.currentDestination?.pane == SupportingPaneScaffoldRole.Supporting
    val panelHidden = fullscreen || s.theater
    val sheetOpen = !multiPane && panelOpen && !panelHidden
    fun togglePanel() {
        scope.launch {
            if (panelOpen) panes.navigateBack(BackNavigationBehavior.PopUntilCurrentDestinationChange)
            else panes.navigateTo(SupportingPaneScaffoldRole.Supporting)
        }
    }
    val focus = remember { FocusRequester() }
    val playing = es.playing
    val commentsMode = rememberPref(player.library, CommentsModePref).value
    val comments = rememberCommentsUi(player.library, np, commentsMode, es.positionMillis)
    val bookmarkItem = np?.item
    val bookmarks by remember(player.library, bookmarkItem) { bookmarkItem?.let { player.library.bookmarksOf(it) } ?: flowOf(emptyList()) }.collectAsState(emptyList())

    val translated = stringResource(Res.string.player_subtitles_translated, "%s")
    SideEffect { controller.translatedLabel = { translated.replace("%s", displayLanguage(it)) } }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(playing, s.menu, s.controlsFocused) { s.syncAutoHide(playing) }
    LaunchedEffect(s) { s.snacks.collect { scope.launch { snackbar.show(it) } } }

    val keys = Modifier
        .focusRequester(focus)
        .focusable()
        .onPreviewKeyEvent { e ->
            s.poke()
            if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { if (sheetOpen) togglePanel() else s.collapse(); true } else false
        }
        .playerShortcuts(LocalKeymap.current, s::perform)


    if (inPip) {
        platform.VideoSurface(Modifier.fillMaxSize().mediaCorrection())
        return
    }


    val actionsHost = remember(player) { PlayerActionsHost(player, scope, snackbar) }

    CompositionLocalProvider(LocalPlayerActions provides actionsHost) { Box(keys.fillMaxSize()) {
        val n = np
        if (n != null && !fullscreen && n.showsMusicPlayer) {
            Column(Modifier.fillMaxSize()) {
                if (titleBar) WindowTitleBar()
                Box(Modifier.weight(1f)) { MusicPlayer(player, n, es, s::collapse) }
            }
        } else {
            val drawVideo: @Composable (Modifier) -> Unit = { m ->
                Box(
                    m.background(Color.Black)
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val e = awaitPointerEvent(PointerEventPass.Initial)
                                    s.pointer(e.changes.firstOrNull()?.let { it.type == PointerType.Touch })
                                }
                            }
                        }
                        .playerGestures(
                            gestures, fullscreen, platform.windowMode::setFullscreen,
                            onMinimize = s::collapse,
                            onVolumeByHeightFraction = { s.dragVolume(it, systemVolume) },
                            onBrightnessByHeightFraction = { s.dragBrightness(it, systemBrightness) },
                            onLevelEnd = s::endLevelDrag,
                        )
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = { at -> s.doubleTap(forward = at.x > size.width / 2, seekGesture = gestures.on(Gesture.DOUBLE_TAP_SEEK)) },
                                onTap = { s.tap() },
                            )
                        },
                ) {
                    // why: with no video track the last frame would stay frozen on screen, so audio-only shows the cover and says so
                    if (n?.audioOnly == true) AudioOnlyCover(n, Modifier.fillMaxSize())
                    else platform.VideoSurface(Modifier.fillMaxSize().mediaCorrection())
                    levels.videoDim.takeIf { it > 0f }?.let { Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = it))) }
                    if (n != null && comments.mode == CommentsMode.OVERLAY && (comments.track != null || comments.chat != null)) {
                        CommentsOverlay(comments.track, comments.chat, es, Modifier.fillMaxSize())
                    }
                    // why: each bar sits on the side away from the finger that drags it, so the hand never covers it
                    s.dragVolume?.let {
                        LevelBar(it, if (it == 0f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, stringResource(Res.string.player_volume), Modifier.align(Alignment.CenterStart).padding(Spacing.lg).testTag("level-volume"))
                    }
                    s.dragBrightness?.let {
                        LevelBar(it, Icons.Default.BrightnessMedium, stringResource(Res.string.player_brightness), Modifier.align(Alignment.CenterEnd).padding(Spacing.lg).testTag("level-brightness"))
                    }
                    if (n != null) {
                        if (s.showStats) StatsOverlay(es.stats, Modifier.align(Alignment.TopStart).padding(8.dp))
                    }
                    AnimatedVisibility(
                        s.controlsShown || !playing, Modifier.fillMaxSize(),
                        enter = if (reduce) EnterTransition.None else fadeIn() + expandIn(),
                        exit = if (reduce) ExitTransition.None else shrinkOut() + fadeOut(),
                    ) {
                        if (n != null) Controls(
                            n, es, comments, multiPane, fullscreen, n.error != null, s.menu, { s.menu = it }, s.theater, panelOpen,
                            onCollapse = s::collapse, onTheater = s::toggleTheater,
                            onFullscreen = s::toggleFullscreen,
                            onPip = platform.windowMode::enterPictureInPicture,
                            onPanel = ::togglePanel, onChapterSeek = { if (panelOpen) s.showChapters() },
                            bookmarks = bookmarks, onBookmark = s::addBookmark,
                            onShoot = s::shoot, onStats = s::toggleStats, onFocusWithin = { s.controlsFocused = it }, controller = controller, scope = scope,
                            centerPlay = s.touch,
                        )
                    }
                    AnimatedVisibility(
                        s.flash != null, Modifier.align(Alignment.Center),
                        enter = EnterTransition.None,
                        exit = if (reduce) ExitTransition.None else fadeOut() + scaleOut(targetScale = 1.5f),
                    ) { PlayPauseBadge(s.flash ?: playing) }
                    s.seekBadge?.let { SeekBadge(it, Modifier.align(if (it > 0) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 48.dp)) }
                    // why: drawn over the controls' scrim, so a slow open or seek never looks like a frozen frame
                    if (n != null && n.error == null && (n.loading || es.buffering)) PlayerLoading()
                    n?.error?.let { err ->
                        Column(
                            Modifier.align(Alignment.Center).widthIn(max = 480.dp)
                                .padding(horizontal = Spacing.lg, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            if (n.item.membersOnly) {
                                Icon(Icons.Default.Lock, null, tint = Color.White)
                                Text(stringResource(Res.string.members_only_player), style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Text(
                                    shortError(err), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f),
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                )
                            } else Text(shortError(err), color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            Button({ controller.open(n.item) }) { Text(stringResource(Res.string.player_retry)) }
                        }
                    }
                }
            }
            // why: fullscreen and the page are different call sites; movable content moves the one VideoSurface instead of disposing and recreating mpv's view
            val latest = rememberUpdatedState(drawVideo)
            val video = remember { movableContentOf<Modifier> { m -> latest.value(m) } }
            BackHandler(enabled = sheetOpen) { togglePanel() }
            // why: theater and fullscreen show the main pane only; on two panes Material always shows the supporting pane, so a closed panel is hidden here
            val paneValue = if (panelHidden || (multiPane && !panelOpen)) MainOnly else panes.scaffoldValue
            val paneBeside = multiPane && paneValue[SupportingPaneScaffoldRole.Supporting] == PaneAdaptedValue.Expanded
            var sheetHeight by remember { mutableStateOf(Dp.Unspecified) }
            val page = rememberScrollState()
            val seekFromPage = seekAndScrollTop(controller::seekTo, page, scope, reduce)
            val margin = window.windowMargin
            SupportingPaneScaffold(
                directive = directive,
                value = paneValue,
                mainPane = {
                    AnimatedPane(Modifier.testTag("player-main-pane")) {
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            if (fullscreen) video(Modifier.fillMaxSize())
                            else {
                                val videoHeight = playerVideoHeight(maxWidth, maxHeight, s.theater)
                                // why: the sheet fills the page below the video, so the video stays in sight while the panel is up
                                val below = maxOf(maxHeight - videoHeight, maxHeight / 2)
                                SideEffect { sheetHeight = below }
                                // why: the video band spans the pane, letterboxed in black, so no app-coloured strips sit beside the video
                                Column(Modifier.fillMaxSize().verticalScroll(page), horizontalAlignment = Alignment.CenterHorizontally) {
                                    video(Modifier.fillMaxWidth().height(videoHeight))
                                    if (n != null) Column(Modifier.widthIn(max = Sizes.playerColumnMax).fillMaxWidth()) {
                                        Details(n, es.positionMillis, seekFromPage, margin)
                                        comments.below?.let { CommentsBelow(it, n.item, seekFromPage, page, sorts = comments.sorts, sort = comments.sort, onSort = comments.onSort) }
                                    }
                                }
                            }
                        }
                    }
                },
                supportingPane = {
                    val levitated = !multiPane
                    AnimatedPane(
                        if (levitated) Modifier.preferredWidth(1f).preferredHeight(sheetHeight).levitatedSheet()
                        else Modifier.preferredWidth(Sizes.sidePanel),
                        dragToResizeHandle = if (levitated) ({ BottomSheetDefaults.DragHandle(Modifier.testTag("player-panel-sheet-handle")) }) else null,
                    ) {
                        BoxWithConstraints(Modifier.fillMaxSize().testTag("player-panel")) {
                            val panelWidth = maxWidth
                            Column(Modifier.fillMaxSize()) {
                                // why: the title bar sits over the panel only, so the video reaches the window's top and the window buttons never read as player controls
                                if (titleBar && !levitated) WindowTitleBar()
                                if (n != null) SidePanel(player, n, comments, es.positionMillis, es.durationMillis, controller::seekTo, bookmarks, s::addBookmark, Modifier.fillMaxWidth().weight(1f), panelThumbnail(panelWidth), requestedTab = s.requestedTab, onTabShown = s::tabShown)
                            }
                        }
                    }
                },
                paneExpansionState = rememberPaneExpansionState(keyProvider = paneValue, anchors = PlayerPaneAnchors),
                paneExpansionDragHandle = { state ->
                    val interaction = remember { MutableInteractionSource() }
                    VerticalDragHandle(
                        Modifier.paneExpansionDraggable(state, LocalMinimumInteractiveComponentSize.current, interaction).testTag("player-pane-handle"),
                        interactionSource = interaction,
                    )
                },
            )
            if (titleBar && !paneBeside) TopEdgeTitleBar(Modifier.align(Alignment.TopCenter))
        }
        ThemedSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        val at = s.bookmarkAt
        val current = np?.item
        if (at != null && current != null) BookmarkNoteDialog(
            stringResource(Res.string.bookmarks_add_at, formatTime(at)), "",
            onSave = { note -> s.saveBookmark(current, at, note) },
            onDismiss = s::dismissBookmark,
        )
    } }
}

private val MainOnly = ThreePaneScaffoldValue(PaneAdaptedValue.Expanded, PaneAdaptedValue.Hidden, PaneAdaptedValue.Hidden)
private val PanelClosed = listOf(ThreePaneScaffoldDestinationItem<Nothing>(SupportingPaneScaffoldRole.Main))
private val PanelOpen = PanelClosed + ThreePaneScaffoldDestinationItem<Nothing>(SupportingPaneScaffoldRole.Supporting)

// why: the side panel's width snaps to its narrowest, a middle width, or its widest
private val PlayerPaneAnchors = listOf(
    PaneExpansionAnchor.Offset.fromEnd(Sizes.sidePanel),
    PaneExpansionAnchor.Offset.fromEnd(480.dp),
    PaneExpansionAnchor.Offset.fromEnd(Sizes.sidePanelMax),
)

// why: a timestamp tapped in the description or a comment sits far below the video, so the page returns to it
private fun seekAndScrollTop(seek: (Long) -> Unit, page: ScrollState, scope: CoroutineScope, reduce: Boolean): (Long) -> Unit = { ms ->
    seek(ms)
    scope.launch { if (reduce) page.scrollTo(0) else page.animateScrollTo(0) }
}

private suspend fun SnackbarHostState.show(s: PlayerSnack) {
    when (s) {
        is PlayerSnack.Skipped ->
            if (showSnackbar(getString(Res.string.player_skipped, getString(segmentLabel(s.segment.category))), getString(Res.string.player_undo), duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) s.undo()
        is PlayerSnack.AskSkip -> {
            val r = showSnackbar(
                getString(Res.string.player_ask_skip, getString(segmentLabel(s.segment.category))),
                getString(Res.string.player_skip), duration = SnackbarDuration.Long,
            )
            if (r == SnackbarResult.ActionPerformed) s.accept()
        }
        is PlayerSnack.Failed -> showSnackbar(shortError(s.message))
        is PlayerSnack.Screenshot -> showSnackbar(
            if (s.where != null) getString(Res.string.player_screenshot_saved, s.where) else getString(Res.string.player_screenshot_failed),
        )
        is PlayerSnack.BookmarkSaved -> showSnackbar(getString(Res.string.bookmarks_saved, formatTime(s.atMillis)))
    }
}

@Composable
private fun Controls(
    n: io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying,
    es: io.gitlab.marcosfariasdev.tyba.core.player.EngineState,
    comments: CommentsUi,
    wide: Boolean,
    fullscreen: Boolean,
    failed: Boolean,
    menu: Menu?,
    setMenu: (Menu?) -> Unit,
    theater: Boolean,
    panelOpen: Boolean,
    onCollapse: () -> Unit,
    onTheater: () -> Unit,
    onFullscreen: () -> Unit,
    onPip: () -> Unit,
    onPanel: () -> Unit,
    onChapterSeek: () -> Unit,
    bookmarks: List<Bookmark>,
    onBookmark: () -> Unit,
    onShoot: () -> Unit,
    onStats: () -> Unit,
    onFocusWithin: (Boolean) -> Unit,
    controller: io.gitlab.marcosfariasdev.tyba.core.player.PlayerController,
    scope: kotlinx.coroutines.CoroutineScope,
    centerPlay: Boolean,
) {
    val chapters = n.detail?.chapters.orEmpty()
    val library = LocalPlayerUi.current.library
    val segmentColors by remember(library) { library.segmentColors() }.collectAsState(emptyMap())
    val c = controller.controls.collectAsState().value ?: controlState(n, es)
    val loop by controller.loop.collectAsState()
    val sleep by controller.sleepTimer.state.collectAsState()
    val skipSilence by remember(library) { library.pref(SkipSilencePref) }.collectAsState(false)
    val normalize by remember(library) { library.pref(NormalizeVolumePref) }.collectAsState(false)
    val sleepLabel = when (val st = sleep) {
        SleepState.Off -> stringResource(Res.string.player_sleep_off)
        is SleepState.Counting -> formatTime(st.remainingMillis)
        SleepState.EndOfItem -> stringResource(Res.string.player_sleep_end_label)
        SleepState.Fading -> formatTime(0)
    }
    val sleepDescription = stringResource(Res.string.player_sleep_timer)
    val audio = c.audio.map { ch ->
        AudioOption(ch.id, ch.label ?: if (ch.original) stringResource(Res.string.player_audio_original, languageLabel(ch.language)) else languageLabel(ch.language))
    }
    val translations = c.translations
    val heights = c.qualityHeights
    val qualityLabel = c.qualityHeight?.let { "${it}p" } ?: stringResource(Res.string.pickers_auto)
    CompositionLocalWhite {
        BoxWithConstraints(Modifier.fillMaxSize().semantics { isTraversalGroup = true }.onFocusChanged { onFocusWithin(it.hasFocus) }) {
            // why: speed, quality and theater sit on the bar when it has room; on a narrow bar the pickers move up beside the title
            // why: ADR 0051, the bar's own width class: compact moves the pickers up and drops volume (a phone has its buttons), medium shows the mute button, expanded adds speed, quality, theater and the slider
            val barClass = paneSizeClass(maxWidth)
            val narrow = !barClass.atLeastMedium
            val roomy = barClass.atLeastExpanded
            val showVolume = barClass.atLeastMedium
            val volumeSlider = barClass.atLeastExpanded
            val pickers: @Composable () -> Unit = {
                if (c.subtitlesMenu) Box {
                    IconButton({ setMenu(Menu.Subtitles) }) {
                        Icon(if (es.selectedSubtitle != null) Icons.Default.ClosedCaption else Icons.Default.ClosedCaptionOff, stringResource(Res.string.player_subtitles))
                    }
                    SubtitleMenu(
                        menu == Menu.Subtitles, { setMenu(null) }, es.subtitleTracks, es.selectedSubtitle, controller::selectSubtitle,
                        onTranslate = if (translations.isEmpty()) null else ({ setMenu(Menu.Translate) }),
                    )
                    TranslateMenu(menu == Menu.Translate, { setMenu(null) }, translations, n.subtitleTranslation, controller::translateSubtitles)
                }
                if (comments.available) Box {
                    IconButton({ setMenu(Menu.Comments) }) {
                        Icon(
                            if (comments.mode == CommentsMode.OFF) Icons.Default.SpeakerNotesOff else Icons.AutoMirrored.Filled.Comment,
                            stringResource(Res.string.player_comments),
                        )
                    }
                    CommentsMenu(menu == Menu.Comments, { setMenu(null) }, comments.mode) { saveCommentsMode(scope, library, it) }
                }
                if (c.audioMenu) Box {
                    IconButton({ setMenu(Menu.Audio) }) { Icon(Icons.Default.RecordVoiceOver, stringResource(Res.string.player_audio_language)) }
                    AudioMenu(menu == Menu.Audio, { setMenu(null) }, audio, n.audioLanguage.orEmpty()) {
                        controller.setAudioLanguage(it.id.ifEmpty { null })
                    }
                }
                if (roomy && c.speedMenu) Box {
                    val speed = stringResource(Res.string.player_speed)
                    TextButton({ setMenu(Menu.Speed) }, Modifier.semantics { contentDescription = speed }) {
                        Text(c.speedLabel, maxLines = 1)
                    }
                    SpeedMenu(menu == Menu.Speed, { setMenu(null) }, SPEEDS, es.speed, controller::setSpeed)
                }
                if (roomy && c.qualityMenu) Box {
                    val quality = stringResource(Res.string.player_quality)
                    TextButton({ setMenu(Menu.Quality) }, Modifier.semantics { contentDescription = quality }) { Text(qualityLabel, maxLines = 1) }
                    QualityMenu(menu == Menu.Quality, { setMenu(null) }, heights, n.quality, controller::setQuality)
                }
                Box {
                    IconButton({ setMenu(Menu.Settings) }) { Icon(Icons.Default.Settings, stringResource(Res.string.player_settings)) }
                    DropdownMenu(menu == Menu.Settings, { setMenu(null) }) {
                        if (!roomy && c.speedMenu) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_speed)) },
                            onClick = { setMenu(Menu.Speed) },
                            leadingIcon = { Icon(Icons.Default.Speed, null) },
                            trailingIcon = { Text(c.speedLabel) },
                        )
                        if (!roomy) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_quality)) },
                            onClick = { setMenu(Menu.Quality) },
                            leadingIcon = { Icon(Icons.Default.HighQuality, null) },
                            trailingIcon = { Text(qualityLabel) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_audio_only)) },
                            onClick = { controller.setAudioOnly(!n.audioOnly) },
                            leadingIcon = { Icon(Icons.Default.Headphones, null) },
                            trailingIcon = { Checkbox(n.audioOnly, null) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_sleep_timer)) },
                            onClick = { setMenu(Menu.Sleep) },
                            leadingIcon = { Icon(Icons.Default.Bedtime, null) },
                            trailingIcon = { Text(sleepLabel) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_skip_silence)) },
                            onClick = { controller.setSkipSilence(!skipSilence) },
                            leadingIcon = { Icon(Icons.Default.GraphicEq, null) },
                            trailingIcon = { Checkbox(skipSilence, null) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_normalize_volume)) },
                            onClick = { controller.setNormalizeVolume(!normalize) },
                            leadingIcon = { Icon(Icons.Default.Equalizer, null) },
                            trailingIcon = { Checkbox(normalize, null) },
                        )
                        if (c.loopMenu) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_loop)) },
                            onClick = { controller.setLoop(!loop) },
                            leadingIcon = { Icon(Icons.Default.Repeat, null) },
                            trailingIcon = { Checkbox(loop, null) },
                        )
                        if (wide && !fullscreen && !roomy) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_theater)) },
                            onClick = { onTheater(); setMenu(null) },
                            leadingIcon = { Icon(Icons.Default.Crop169, null) },
                            trailingIcon = { Checkbox(theater, null) },
                        )
                        if (!n.audioOnly) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_screenshot)) },
                            onClick = { onShoot(); setMenu(null) },
                            leadingIcon = { Icon(Icons.Default.PhotoCamera, null) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_stats)) },
                            onClick = { onStats(); setMenu(null) },
                            leadingIcon = { Icon(Icons.Default.Info, null) },
                        )
                    }
                    SleepMenu(menu == Menu.Sleep, { setMenu(null) }, sleep, controller.sleepTimer)
                    if (!roomy && c.speedMenu) SpeedMenu(menu == Menu.Speed, { setMenu(null) }, SPEEDS, es.speed, controller::setSpeed)
                    if (!roomy) QualityMenu(menu == Menu.Quality, { setMenu(null) }, heights, n.quality, controller::setQuality)
                }
                if (wide && !fullscreen && roomy) IconToggleButton(theater, { onTheater() }) {
                    Icon(Icons.Default.Crop169, stringResource(Res.string.player_theater))
                }
            }
            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent)))
                    .pointerInput(Unit) { detectTapGestures {} },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onCollapse) { Icon(Icons.Default.KeyboardArrowDown, stringResource(Res.string.player_collapse)) }
                Text(rememberBranded(n.item).title, Modifier.weight(1f).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (fullscreen) PlayerActions(n, compact = true)
                if (narrow && !failed) pickers()
            }
            // why: on touch the bar's buttons are small targets, so play and pause also sit in the middle, where the thumb taps; the spinner takes that spot while loading
            if (centerPlay && !failed && !n.loading && !es.buffering) Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ scope.launch { controller.previous() } }, Modifier.size(56.dp)) { Icon(Icons.Default.SkipPrevious, stringResource(Res.string.player_previous), Modifier.size(36.dp)) }
                IconButton({ controller.togglePlay() }, Modifier.padding(horizontal = 24.dp).size(72.dp).background(Color(0x66000000), CircleShape)) {
                    if (es.playing) Icon(Icons.Default.Pause, stringResource(Res.string.player_pause), Modifier.size(48.dp))
                    else Icon(Icons.Default.PlayArrow, stringResource(Res.string.player_play), Modifier.size(48.dp))
                }
                IconButton({ scope.launch { controller.next() } }, Modifier.size(56.dp)) { Icon(Icons.Default.SkipNext, stringResource(Res.string.player_next), Modifier.size(36.dp)) }
            }
            if (!failed) Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))))
                    // why: a click between the bar's buttons is aimed at the bar, so it neither pauses nor hides the controls
                    .pointerInput(Unit) { detectTapGestures {} }
                    .padding(start = 8.dp, end = 8.dp, top = 32.dp),
            ) {
                SeekBar(
                    es.positionMillis, es.durationMillis, es.bufferedMillis, chapters, n.segments,
                    onSeek = { ms ->
                        if (chapterAt(ms, chapters) != chapterAt(es.positionMillis, chapters)) onChapterSeek()
                        controller.seekTo(ms)
                    }, seekableStartMillis = es.seekableStartMillis, segmentColors = segmentColors,
                    marks = bookmarks.map { it.positionMillis },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ scope.launch { controller.previous() } }) { Icon(Icons.Default.SkipPrevious, stringResource(Res.string.player_previous)) }
                    IconButton({ controller.togglePlay() }) {
                        if (es.playing) Icon(Icons.Default.Pause, stringResource(Res.string.player_pause))
                        else Icon(Icons.Default.PlayArrow, stringResource(Res.string.player_play))
                    }
                    IconButton({ scope.launch { controller.next() } }) { Icon(Icons.Default.SkipNext, stringResource(Res.string.player_next)) }
                    if (showVolume) VolumeControl(c, controller, slider = volumeSlider)
                    if (c.live) {
                        FilterChip(es.atLiveEdge, { controller.goLive() }, { Text(stringResource(Res.string.player_live)) }, Modifier.padding(start = 8.dp))
                    } else {
                        Text(formatTime(es.positionMillis) + " / " + formatTime(es.durationMillis ?: 0), Modifier.padding(start = 8.dp), maxLines = 1)
                    }
                    if (sleep != SleepState.Off) Text(
                        sleepLabel, Modifier.padding(start = 8.dp).semantics { contentDescription = sleepDescription }, maxLines = 1,
                    )
                    chapterAt(es.positionMillis, chapters)?.let {
                        Text(it.title, Modifier.weight(1f).padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } ?: Spacer(Modifier.weight(1f))
                    if (!narrow) pickers()
                    if (!c.live) IconButton(onBookmark) { Icon(Icons.Default.Flag, stringResource(Res.string.bookmarks_add)) }
                    IconButton(onPanel) {
                        Icon(
                            Icons.AutoMirrored.Filled.QueueMusic,
                            stringResource(if (panelOpen) Res.string.player_queue_hide else Res.string.player_queue_show),
                        )
                    }
                    if (!n.audioOnly) IconButton(onPip) { Icon(Icons.Default.PictureInPictureAlt, stringResource(Res.string.player_pip)) }
                    IconButton(onFullscreen) {
                        if (fullscreen) Icon(Icons.Default.FullscreenExit, stringResource(Res.string.player_exit_fullscreen))
                        else Icon(Icons.Default.Fullscreen, stringResource(Res.string.player_fullscreen))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayPauseBadge(playing: Boolean) {
    Box(Modifier.size(64.dp).background(Color(0x99000000), CircleShape), contentAlignment = Alignment.Center) {
        Icon(if (playing) Icons.Default.PlayArrow else Icons.Default.Pause, null, Modifier.size(40.dp), tint = Color.White)
    }
}

@Composable
private fun SeekBadge(deltaMs: Long, modifier: Modifier) {
    val seconds = (kotlin.math.abs(deltaMs) / 1000).toInt()
    Row(
        modifier.background(Color(0x99000000), MaterialTheme.shapes.medium).padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (deltaMs < 0) Icon(Icons.Default.FastRewind, null, tint = Color.White)
        Text(stringResource(if (deltaMs < 0) Res.string.player_seek_back else Res.string.player_seek_forward, seconds), color = Color.White, style = MaterialTheme.typography.labelLarge)
        if (deltaMs > 0) Icon(Icons.Default.FastForward, null, tint = Color.White)
    }
}

@Composable
private fun LevelBar(level: Float, icon: ImageVector, label: String, modifier: Modifier) {
    Column(
        modifier.background(Color(0x99000000), MaterialTheme.shapes.medium).padding(Spacing.sm)
            .semantics { contentDescription = label; progressBarRangeInfo = ProgressBarRangeInfo(level, 0f..1f) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Box(Modifier.width(6.dp).height(120.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(level).background(Color.White))
        }
        Icon(icon, null, tint = Color.White)
    }
}

@Composable
private fun VolumeControl(c: ControlState, controller: PlayerController, slider: Boolean) {
    IconButton(controller::toggleMute) {
        if (c.muted) Icon(Icons.AutoMirrored.Filled.VolumeOff, stringResource(Res.string.player_unmute))
        else Icon(Icons.AutoMirrored.Filled.VolumeUp, stringResource(Res.string.player_mute))
    }
    if (slider) {
        val label = stringResource(Res.string.player_volume)
        Slider(
            c.volume,
            controller::setVolume,
            Modifier.width(96.dp).semantics { contentDescription = label },
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
        )
    }
}

@Composable
private fun CompositionLocalWhite(content: @Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides Color.White,
        content = content,
    )

/** The channel picture for the player page: the detail's own creator, else the subscription's saved one (a feed item carries neither). */
internal fun playerCreatorAvatar(n: io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying, subs: List<io.gitlab.marcosfariasdev.tyba.core.library.Subscription>): String? =
    n.detail?.item?.creator?.avatar
        ?: subs.firstOrNull { it.source == n.item.source && it.creatorId == n.item.creatorId }?.avatar

@Composable
private fun Details(
    n: io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying,
    position: Long,
    onSeek: (Long) -> Unit,
    margin: Dp,
) {
    var expanded by remember(n.item) { mutableStateOf(false) }
    val library = LocalPlayerUi.current.library
    val subs by remember(library) { library.subscriptions.all() }.collectAsState(emptyList())
    Column(Modifier.padding(horizontal = margin, vertical = 16.dp)) {
        Text(rememberBranded(n.item).title, style = MaterialTheme.typography.titleLarge)
        partLabel(n)?.let { Text("$it · ${n.part?.title.orEmpty()}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        n.relay?.let { Text(stringResource(Res.string.player_through, it.deviceName), Modifier.testTag("player-through"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        PlayerActions(n, compact = false, Modifier.padding(vertical = 8.dp))
        val openChannel = creatorLink(n.item)
        n.item.creatorName?.let {
            Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Avatar(it, playerCreatorAvatar(n, subs), Sizes.avatar)
                Text(
                    it,
                    Modifier.padding(start = Spacing.md).let { m -> if (openChannel == null) m else m.clickable(onClickLabel = stringResource(Res.string.channel_open), onClick = openChannel) },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (openChannel == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                )
            }
        }
        PlayerStats(n, Modifier.padding(top = Spacing.md))
        n.detail?.let { withoutChapterLines(it.description.orEmpty(), it.chapters) }?.takeIf { it.isNotBlank() }?.let {
            Column(Modifier.fillMaxWidth().padding(top = Spacing.md).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(Spacing.md)) {
                LinkedText(it, LinkContext(n.item.source, n.item.sourceId), maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis, current = n.item, onSeek = onSeek)
                TextButton({ expanded = !expanded }) {
                    Text(stringResource(if (expanded) Res.string.player_show_less else Res.string.player_show_more))
                }
            }
        }
    }
}

private fun shortError(s: String) = s.lineSequence().first().trim().take(160)

@Composable
private fun AudioOnlyCover(n: NowPlaying, modifier: Modifier) {
    Box(modifier) {
        AsyncImage(rememberBranded(n.item).thumbnail, null, Modifier.matchParentSize().mediaCorrection(), contentScale = ContentScale.Fit, alpha = 0.6f)
        AudioOnlyBadge(Modifier.align(Alignment.TopCenter).padding(top = 64.dp))
    }
}

/** A "headphones · Audio only" chip, shown wherever the player draws the cover instead of the video. */
@Composable
internal fun AudioOnlyBadge(modifier: Modifier = Modifier, label: Boolean = true) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Scrim).padding(horizontal = if (label) 12.dp else 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val text = stringResource(Res.string.player_audio_only)
        Icon(Icons.Default.Headphones, if (label) null else text, Modifier.size(if (label) 18.dp else 14.dp), tint = OnScrim)
        if (label) Text(text, color = OnScrim, style = MaterialTheme.typography.labelLarge)
    }
}
