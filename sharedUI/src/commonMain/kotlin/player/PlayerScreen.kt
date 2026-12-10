@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaptionOff
import androidx.compose.material.icons.filled.Crop169
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SpeakerNotesOff
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AdaptStrategy
import androidx.compose.material3.adaptive.layout.DockedEdge
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffoldDefaults
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldDestinationItem
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberDragToResizeState
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.rememberSupportingPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GestureSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SystemVolumePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.bookmarksOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.channelLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.creatorChannels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.gestures
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.removeFromQueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ControlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerPanelWidthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SeekPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SleepState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.controlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.segmentColors
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.showsMusicPlayer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.speedLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.BookmarkNoteDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.ChannelListDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.LinkedText
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalKeymap
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.OnScrim
import io.gitlab.marcosfariasdev.tyba.sharedui.Scrim
import io.gitlab.marcosfariasdev.tyba.sharedui.SidePaneAnchors
import io.gitlab.marcosfariasdev.tyba.sharedui.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.WindowTitleBar
import io.gitlab.marcosfariasdev.tyba.sharedui.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.categoryIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.compactCount
import io.gitlab.marcosfariasdev.tyba.sharedui.creatorLink
import io.gitlab.marcosfariasdev.tyba.sharedui.levitatedSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.nowPlayingEntryLine
import io.gitlab.marcosfariasdev.tyba.sharedui.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberChannelTargets
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_add_at
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_subscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_unsubscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comments_load
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pickers_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_ask_skip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_audio_only
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_brightness
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_collapse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_comments
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_description_collapsed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_description_expanded
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_description_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_description_show
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_exit_fullscreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_fullscreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_live
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_mute
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_no_description
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_open_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_pause
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_pip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_play
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_previous
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_queue_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_queue_show
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_read_by
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_screenshot
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_screenshot_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_screenshot_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_seek_back
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_seek_forward
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_skip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_skipped
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_sleep_end_chapter_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_sleep_end_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_sleep_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_sleep_timer
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_stats
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_subtitles
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_subtitles_translated
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_theater
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_through
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_unmute
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_views
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_volume
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsubscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.windowMargin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(player: PlayerUi, onCollapse: () -> Unit, modifier: Modifier = Modifier, titleBar: Boolean = false) {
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
    val notices = LocalNotices.current
    val snackbar = notices.host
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
    // why: keep the desktop side panel preference separate from the narrow bottom sheet so shrinking below the breakpoint does not pop up a sheet or close the panel on restore
    var desktopPanelOpen by remember { mutableStateOf(true) }
    LaunchedEffect(multiPane) {
        if (!multiPane && panelOpen) {
            panes.navigateBack(BackNavigationBehavior.PopUntilCurrentDestinationChange)
        } else if (multiPane && desktopPanelOpen && !panelOpen) {
            panes.navigateTo(SupportingPaneScaffoldRole.Supporting)
        }
    }
    fun togglePanel() {
        if (multiPane) desktopPanelOpen = !panelOpen
        scope.launch {
            if (panelOpen) {
                panes.navigateBack(BackNavigationBehavior.PopUntilCurrentDestinationChange)
            } else {
                panes.navigateTo(SupportingPaneScaffoldRole.Supporting)
            }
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
    DisposableEffect(Unit) {
        focus.requestFocus()
        onDispose {}
    }
    DisposableEffect(playing, s.menu, s.controlsFocused) {
        s.syncAutoHide(playing)
        onDispose {}
    }
    LaunchedEffect(s) { s.snacks.collect { scope.launch { snackbar.show(it) } } }

    val keys = modifier
        .focusRequester(focus)
        .focusable()
        .onPreviewKeyEvent { e ->
            s.poke()
            if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                if (sheetOpen) togglePanel() else s.collapse()
                true
            } else {
                false
            }
        }
        .playerShortcuts(LocalKeymap.current, s::perform)

    if (inPip) {
        platform.VideoSurface(modifier.fillMaxSize().mediaCorrection())
        return
    }

    val actionsHost = remember(player) { PlayerActionsHost(player, scope, notices) }

    CompositionLocalProvider(LocalPlayerActions provides actionsHost) {
        Box(keys.fillMaxSize()) {
            val n = np
            if (n != null && !fullscreen && n.showsMusicPlayer) {
                Column(Modifier.fillMaxSize()) {
                    if (titleBar) WindowTitleBar()
                    Box(Modifier.weight(1f)) { MusicPlayer(player, n, es, s::collapse) }
                }
            } else {
                val drawVideo: @Composable (Modifier) -> Unit = { m ->
                    Box(
                        m.testTag("player-video").background(Color.Black)
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val e = awaitPointerEvent(PointerEventPass.Initial)
                                        s.pointer(e.changes.firstOrNull()?.let { it.type == PointerType.Touch })
                                    }
                                }
                            }
                            .playerGestures(
                                gestures,
                                fullscreen,
                                platform.windowMode::setFullscreen,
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
                        if (n?.audioOnly == true) {
                            AudioOnlyCover(n, Modifier.fillMaxSize())
                        } else {
                            platform.VideoSurface(Modifier.fillMaxSize().mediaCorrection())
                        }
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
                            s.controlsShown || !playing,
                            Modifier.fillMaxSize(),
                            enter = if (reduce) EnterTransition.None else fadeIn() + expandIn(),
                            exit = if (reduce) ExitTransition.None else shrinkOut() + fadeOut(),
                        ) {
                            if (n != null) {
                                Controls(
                                    n, es, comments, multiPane, fullscreen, n.error != null, s.menu, { s.menu = it }, s.theater, panelOpen,
                                    onCollapse = s::collapse, onTheater = s::toggleTheater,
                                    onFullscreen = s::toggleFullscreen,
                                    onPip = platform.windowMode::enterPictureInPicture,
                                    onPanel = ::togglePanel, onChapterSeek = { if (panelOpen) s.showChapters() },
                                    bookmarks = bookmarks, onBookmark = s::addBookmark,
                                    onShoot = s::shoot, onStats = s::toggleStats, onFocusWithin = { s.controlsFocused = it }, controller = controller, scope = scope,
                                    centerPlay = s.touch,
                                    onChapters = {
                                        s.showChapters()
                                        if (!panelOpen) togglePanel()
                                    },
                                )
                            }
                        }
                        AnimatedVisibility(
                            s.flash != null,
                            Modifier.align(Alignment.Center),
                            enter = EnterTransition.None,
                            exit = if (reduce) ExitTransition.None else fadeOut() + scaleOut(targetScale = 1.5f),
                        ) { PlayPauseBadge(s.flash ?: playing) }
                        s.seekBadge?.let { SeekBadge(it, Modifier.align(if (it > 0) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 48.dp)) }
                        // why: drawn over the controls' scrim, so a slow open or seek never looks like a frozen frame
                        if (n != null && n.error == null && (n.loading || es.buffering)) PlayerLoading()
                        n?.error?.let { err -> PlaybackError(err, n.item.membersOnly, n.item.url, { controller.open(n.item) }, Modifier.fillMaxSize()) }
                    }
                }
                // why: fullscreen and the page are different call sites; movable content moves the one VideoSurface instead of disposing and recreating mpv's view
                val latest = rememberUpdatedState(drawVideo)
                val video = remember { movableContentOf<Modifier> { m -> latest.value(m) } }
                BackHandler(enabled = sheetOpen) { togglePanel() }
                // why: theater and fullscreen show the main pane only; on two panes Material always shows the supporting pane, so a closed panel is hidden here
                val paneValue = if (panelHidden || (multiPane && !panelOpen)) MainOnly else panes.scaffoldValue
                var sheetHeight by remember { mutableStateOf(Dp.Unspecified) }
                val page = rememberScrollState()
                val seekFromPage = seekAndScrollTop(controller::seekTo, page, scope, reduce)
                // why: the width the panel was dragged to stays for the next video and the next session
                val panelWidth = rememberPref(player.library, PlayerPanelWidthPref)
                val savedAnchorIndex = panelWidth.value.coerceIn(SidePaneAnchors.indices)
                val savedAnchor = SidePaneAnchors[savedAnchorIndex]
                val expansion = rememberPaneExpansionState(keyProvider = paneValue, anchors = SidePaneAnchors, initialAnchoredIndex = savedAnchorIndex)
                var settledWidthPx by remember { mutableIntStateOf(0) }
                var currentWidthPx by remember { mutableIntStateOf(0) }
                LaunchedEffect(expansion) {
                    snapshotFlow { expansion.currentAnchor }.collect { a ->
                        if (multiPane && !panelHidden && panelOpen && currentWidthPx > 0 && (settledWidthPx == 0 || currentWidthPx == settledWidthPx)) {
                            SidePaneAnchors.indexOf(a).takeIf { it >= 0 && it != panelWidth.value }?.let(panelWidth::set)
                        }
                    }
                }
                // why: ADR 0073, the page sits on the chrome with the window buttons above; the rail's column is gone and the back arrow lives in the video's bar
                val paged = !fullscreen
                // why: #399 and #445, a phone in landscape or portrait gives the video the whole width; the frame is for windows with room
                val framed = paged && !window.compactHeight && !window.compactWidth
                Column(Modifier.fillMaxSize().background(if (paged) MaterialTheme.colorScheme.surfaceContainer else Color.Black)) {
                    if (paged) {
                        if (titleBar) {
                            WindowButtonStrip()
                        } else if (framed) {
                            Spacer(Modifier.height(Spacing.sm))
                        }
                    }
                    SidePaneScaffold(
                        directive = directive,
                        value = paneValue,
                        tag = "player",
                        sideTag = null,
                        modifier = Modifier
                            .weight(1f)
                            .then(if (framed) Modifier.padding(start = Spacing.sm, end = Spacing.sm, bottom = Spacing.sm) else Modifier)
                            .onSizeChanged { currentWidthPx = it.width },
                        expansion = expansion,
                        preferredAnchor = savedAnchor,
                        onSettledWidth = { settledWidthPx = it },
                        sideModifier = {
                            if (!multiPane) {
                                Modifier.preferredWidth(1f).preferredHeight(sheetHeight).levitatedSheet()
                            } else {
                                Modifier.preferredWidth(Sizes.sidePanel)
                            }
                        },
                        sideDragToResize = if (!multiPane) ({ BottomSheetDefaults.DragHandle(Modifier.testTag("player-panel-sheet-handle")) }) else null,
                        main = {
                            // why: one BoxWithConstraints around both call sites, as its content is a subcomposition and the movable video cannot leave one
                            BoxWithConstraints(Modifier.fillMaxSize()) {
                                if (fullscreen) {
                                    video(Modifier.fillMaxSize())
                                } else {
                                    Surface(Modifier.fillMaxSize(), shape = if (framed) MaterialTheme.shapes.large else RectangleShape) {
                                        val inner = if (framed) Spacing.md else 0.dp
                                        val videoHeight = if (framed) playerVideoHeight(maxWidth - inner * 2, maxHeight - inner * 2, s.theater) else playerVideoHeight(maxWidth, maxHeight, theater = true)
                                        // why: the sheet fills the page below the video, so the video stays in sight while the panel is up
                                        val below = maxOf(maxHeight - videoHeight - inner, maxHeight / 2)
                                        SideEffect { sheetHeight = below }
                                        val videoWidth = if (framed) minOf(maxWidth - inner * 2, videoHeight * 16f / 9f) else maxWidth
                                        Column(Modifier.fillMaxSize().verticalScroll(page).padding(inner), horizontalAlignment = Alignment.CenterHorizontally) {
                                            video(Modifier.height(videoHeight).width(videoWidth).then(if (framed) Modifier.clip(MaterialTheme.shapes.large) else Modifier))
                                            if (n != null) VideoDetails(n, comments, seekFromPage, controller::useCommentChapters, controller::clearCommentChapters, page, Modifier.widthIn(max = Sizes.playerColumnMax).fillMaxWidth().then(if (framed) Modifier else Modifier.padding(Spacing.md)))
                                        }
                                    }
                                }
                            }
                        },
                        side = {
                            val levitated = !multiPane
                            Surface(Modifier.fillMaxSize(), shape = if (levitated || !framed) RectangleShape else MaterialTheme.shapes.large, color = if (levitated) Color.Transparent else MaterialTheme.colorScheme.surface) {
                                BoxWithConstraints(Modifier.fillMaxSize().testTag("player-panel")) {
                                    if (n != null) SidePanel(player, n, comments, es.positionMillis, es.durationMillis, controller::seekTo, bookmarks, s::addBookmark, Modifier.fillMaxSize(), panelThumbnail(maxWidth), requestedTab = s.requestedTab, onTabShown = s::tabShown)
                                }
                            }
                        },
                    )
                }
            }
            val at = s.bookmarkAt
            val current = np?.item
            if (at != null && current != null) {
                BookmarkNoteDialog(
                    stringResource(Res.string.bookmarks_add_at, formatTime(at)),
                    "",
                    onSave = { note -> s.saveBookmark(current, at, note) },
                    onDismiss = s::dismissBookmark,
                )
            }
        }
    }
}

private val MainOnly = ThreePaneScaffoldValue(PaneAdaptedValue.Expanded, PaneAdaptedValue.Hidden, PaneAdaptedValue.Hidden)
private val PanelClosed = listOf(ThreePaneScaffoldDestinationItem<Nothing>(SupportingPaneScaffoldRole.Main))
private val PanelOpen = PanelClosed + ThreePaneScaffoldDestinationItem<Nothing>(SupportingPaneScaffoldRole.Supporting)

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
                getString(Res.string.player_skip),
                duration = SnackbarDuration.Long,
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
    n: io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying,
    es: io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState,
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
    controller: io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController,
    scope: kotlinx.coroutines.CoroutineScope,
    centerPlay: Boolean,
    onChapters: () -> Unit,
) {
    val chapters = n.chapters
    val library = LocalPlayerUi.current.library
    val segmentColors by remember(library) { library.segmentColors() }.collectAsState(emptyMap())
    val c = controller.controls.collectAsState().value ?: controlState(n, es)
    val frames = LocalPlayerUi.current.platform.frames
    val preview = remember(frames, n.item) { frames?.let { SeekPreview(it) } }
    LaunchedEffect(preview) { preview?.run() }
    val loop by controller.loop.collectAsState()
    val belowState by (comments.below?.state ?: remember { MutableStateFlow(CommentsState()) }).collectAsState()
    // why: the seek bar's heat reads the comments below, so their first page loads with the player, not only once the page scrolls to them
    DisposableEffect(comments.below) {
        comments.below?.nearEnd()
        onDispose {}
    }
    val timedBelow = remember(belowState) { belowState.threads.flatMap { listOf(it.comment) + it.replies } }
    val sleep by controller.sleepTimer.state.collectAsState()
    val options = controller.options.collectAsState().value.orEmpty()
    val sleepLabel = when (val st = sleep) {
        SleepState.Off -> stringResource(Res.string.player_sleep_off)
        is SleepState.Counting -> formatTime(st.remainingMillis)
        SleepState.EndOfItem -> stringResource(if (n.item.type == ContentType.AUDIOBOOK) Res.string.player_sleep_end_chapter_label else Res.string.player_sleep_end_label)
        SleepState.Fading -> formatTime(0)
    }
    val sleepDescription = stringResource(Res.string.player_sleep_timer)
    val translations = c.translations
    val heights = c.qualityHeights
    val qualityLabel = c.qualityHeight?.let { "${it}p" } ?: stringResource(Res.string.pickers_auto)
    CompositionLocalWhite {
        BoxWithConstraints(Modifier.fillMaxSize().semantics { isTraversalGroup = true }.onFocusChanged { onFocusWithin(it.hasFocus) }) {
            // why: ADR 0051, the bar's own width class: compact moves captions and options up beside the title and drops volume (a phone has its buttons), medium shows the mute button, expanded adds the slider
            val barClass = paneSizeClass(maxWidth)
            val narrow = !barClass.atLeastMedium
            val showVolume = barClass.atLeastMedium
            val volumeSlider = barClass.atLeastExpanded
            // why: ADR 0056, the bar keeps what a viewer reaches for while watching; every other setting is one row of the options menu, a sheet on touch and on a compact bar
            val optionRows = buildList {
                options.forEach { row ->
                    if (row.id == OptionId.AUDIO_ONLY) add(OptRow.Divider)
                    if (row.id == OptionId.SLEEP_TIMER && comments.available) {
                        add(
                            OptRow.Sub(
                                Icons.AutoMirrored.Filled.Comment,
                                stringResource(Res.string.player_comments),
                                stringResource(commentsModeLabel(comments.mode)),
                                CommentsMode.entries.map { m -> OptRow.Choice(stringResource(commentsModeLabel(m)), m == comments.mode) { saveCommentsMode(scope, library, m) } },
                            ),
                        )
                    }
                    when (row) {
                        is OptionRow.Menu -> {
                            val choices = row.choices.map { ch -> OptRow.Choice(choiceLabel(ch.command, audiobook = n.item.type == ContentType.AUDIOBOOK), ch.checked) { controller.perform(ch.command) } }
                            val value = when (row.id) {
                                OptionId.QUALITY -> qualityLabel
                                OptionId.SPEED -> c.speedLabel
                                OptionId.SLEEP_TIMER -> sleepLabel
                                else -> choices.firstOrNull { it.selected }?.label.orEmpty()
                            }
                            add(OptRow.Sub(optionIcon(row.id), optionTitle(row.id), value, choices))
                        }

                        is OptionRow.Toggle -> {
                            add(OptRow.Toggle(optionIcon(row.id), optionTitle(row.id), row.on) { controller.perform(row.command) })
                        }
                    }
                }
                if (wide && !fullscreen) add(OptRow.Toggle(Icons.Default.Crop169, stringResource(Res.string.player_theater), theater) { onTheater() })
                add(OptRow.Divider)
                if (!c.live) add(OptRow.Act(Icons.Default.Flag, stringResource(Res.string.bookmarks_add), onBookmark))
                if (!n.audioOnly) add(OptRow.Act(Icons.Default.PhotoCamera, stringResource(Res.string.player_screenshot), onShoot))
                add(OptRow.Act(Icons.Default.Info, stringResource(Res.string.player_stats), onStats))
            }
            val pickers: @Composable () -> Unit = {
                if (c.subtitlesMenu) {
                    Box {
                        Tip(stringResource(Res.string.player_subtitles)) {
                            IconButton({ setMenu(Menu.Subtitles) }) {
                                Icon(if (es.selectedSubtitle != null) Icons.Default.ClosedCaption else Icons.Default.ClosedCaptionOff, stringResource(Res.string.player_subtitles))
                            }
                        }
                        SubtitleMenu(
                            menu == Menu.Subtitles,
                            { setMenu(null) },
                            es.subtitleTracks,
                            es.selectedSubtitle,
                            controller::selectSubtitle,
                            onTranslate = if (translations.isEmpty()) null else ({ setMenu(Menu.Translate) }),
                        )
                        TranslateMenu(menu == Menu.Translate, { setMenu(null) }, translations, n.subtitleTranslation, controller::translateSubtitles)
                    }
                }
                Box {
                    Tip(stringResource(Res.string.player_settings)) { IconButton({ setMenu(Menu.Settings) }) { Icon(Icons.Default.Settings, stringResource(Res.string.player_settings)) } }
                    PlayerOptions(menu == Menu.Settings, { setMenu(null) }, sheet = centerPlay || narrow, optionRows)
                }
            }
            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent)))
                    // why: the bar only swallows clicks meant for the video under it; its background is no target, so it keeps the arrow
                    .pointerHoverIcon(PointerIcon.Default)
                    .pointerInput(Unit) { detectTapGestures {} }
                    // why: the row sits on the video's top edge; without an inset the collapse button and title touch the player's corner
                    .padding(start = Spacing.sm, end = Spacing.sm, top = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // why: ADR 0073, the back arrow sits before the title on the video's bar; in fullscreen it is the collapse arrow, as the page is not in sight
                Tip(stringResource(if (fullscreen) Res.string.player_collapse else Res.string.nav_back)) {
                    IconButton(onCollapse) {
                        if (fullscreen) {
                            Icon(Icons.Default.KeyboardArrowDown, stringResource(Res.string.player_collapse))
                        } else {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nav_back))
                        }
                    }
                }
                Text(rememberBranded(n.item).title, Modifier.weight(1f).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (fullscreen) PlayerActions(n, compact = true)
                if (narrow && !failed) pickers()
            }
            // why: on touch the bar's buttons are small targets, so play and pause also sit in the middle, where the thumb taps; the spinner takes that spot while loading
            if (centerPlay && !failed && !n.loading && !es.buffering) {
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                    Tip(stringResource(Res.string.player_previous)) { IconButton({ controller.perform(PlayerAction.Previous) }, Modifier.size(IconButtonDefaults.mediumContainerSize())) { Icon(Icons.Default.SkipPrevious, stringResource(Res.string.player_previous), Modifier.size(36.dp)) } }
                    Tip(stringResource(if (es.playing) Res.string.player_pause else Res.string.player_play)) {
                        // why: the one control the thumb aims for over moving video; 72dp sits between the 56dp skips and the 96dp large token, which would cover too much of a phone's picture
                        IconButton({ controller.togglePlay() }, Modifier.padding(horizontal = 24.dp).size(72.dp).background(Color(0x66000000), CircleShape)) {
                            if (es.playing) {
                                Icon(Icons.Default.Pause, stringResource(Res.string.player_pause), Modifier.size(48.dp))
                            } else {
                                Icon(Icons.Default.PlayArrow, stringResource(Res.string.player_play), Modifier.size(48.dp))
                            }
                        }
                    }
                    Tip(stringResource(Res.string.player_next)) { IconButton({ controller.perform(PlayerAction.Next) }, Modifier.size(IconButtonDefaults.mediumContainerSize())) { Icon(Icons.Default.SkipNext, stringResource(Res.string.player_next), Modifier.size(36.dp)) } }
                }
            }
            if (!failed) {
                Column(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))))
                        // why: a click between the bar's buttons is aimed at the bar, so it neither pauses nor hides the controls; no target, so the arrow
                        .pointerHoverIcon(PointerIcon.Default)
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
                        comments = if (c.live) emptyList() else timedBelow,
                        preview = preview.takeIf { !c.live },
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tip(stringResource(Res.string.player_previous)) { IconButton({ controller.perform(PlayerAction.Previous) }) { Icon(Icons.Default.SkipPrevious, stringResource(Res.string.player_previous)) } }
                        Tip(stringResource(if (es.playing) Res.string.player_pause else Res.string.player_play)) {
                            IconButton({ controller.togglePlay() }) {
                                if (es.playing) {
                                    Icon(Icons.Default.Pause, stringResource(Res.string.player_pause))
                                } else {
                                    Icon(Icons.Default.PlayArrow, stringResource(Res.string.player_play))
                                }
                            }
                        }
                        Tip(stringResource(Res.string.player_next)) { IconButton({ controller.perform(PlayerAction.Next) }) { Icon(Icons.Default.SkipNext, stringResource(Res.string.player_next)) } }
                        if (showVolume) VolumeControl(c, controller, slider = volumeSlider)
                        if (c.live) {
                            FilterChip(es.atLiveEdge, { controller.goLive() }, { Text(stringResource(Res.string.player_live)) }, Modifier.padding(start = 8.dp))
                        } else {
                            Text(formatTime(es.positionMillis) + " / " + formatTime(es.durationMillis ?: 0), Modifier.padding(start = 8.dp), maxLines = 1)
                        }
                        if (sleep != SleepState.Off) {
                            Text(
                                sleepLabel,
                                Modifier.padding(start = 8.dp).semantics { contentDescription = sleepDescription },
                                maxLines = 1,
                            )
                        }
                        chapterAt(es.positionMillis, chapters)?.let {
                            val open = stringResource(Res.string.player_open_chapters)
                            Box(Modifier.weight(1f)) {
                                // why: the default button is 40dp tall, 14sp and primary-coloured; the bar's time text and icon buttons are 48dp, body-sized and in the content colour
                                TextButton(
                                    onChapters,
                                    Modifier.padding(start = 4.dp).heightIn(min = 48.dp).semantics {
                                        onClick(open) {
                                            onChapters()
                                            true
                                        }
                                    },
                                    colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                ) {
                                    Text(it.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current)
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                                }
                            }
                        } ?: Spacer(Modifier.weight(1f))
                        if (!narrow) pickers()
                        Tip(stringResource(if (panelOpen) Res.string.player_queue_hide else Res.string.player_queue_show)) {
                            IconButton(onPanel) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ViewSidebar,
                                    stringResource(if (panelOpen) Res.string.player_queue_hide else Res.string.player_queue_show),
                                )
                            }
                        }
                        if (!n.audioOnly) Tip(stringResource(Res.string.player_pip)) { IconButton(onPip) { Icon(Icons.Default.PictureInPictureAlt, stringResource(Res.string.player_pip)) } }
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
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(level, 0f..1f)
            },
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
            Modifier.width(96.dp).semantics { contentDescription = label },
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
        )
    }
}

@Composable
private fun CompositionLocalWhite(content: @Composable () -> Unit) = androidx.compose.runtime.CompositionLocalProvider(
    androidx.compose.material3.LocalContentColor provides Color.White,
    content = content,
)

/** The channel picture for the player page: the detail's own creator, else the subscription's saved one (a feed item carries neither). */
internal fun playerCreatorAvatar(n: io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying, subs: List<io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription>): String? = n.detail?.item?.creator?.avatar
    ?: subs.firstOrNull { it.source == n.item.source && it.creatorId == n.item.creatorId }?.avatar

/**
 * Under the video: the title, the channel with views, date and category and, at the row's end, the arrow that shows the description under
 * it (ADR 0137), the actions, then the comments, the only content below (#448). The description starts collapsed while the item has comments below, open when it has
 * none (the source offers none or a switch turned them off). With comment autoload off a "Load comments" button holds their place.
 * Comments sit in the page's own scroll ([page]), which loads their pages.
 */
@Composable
internal fun VideoDetails(n: NowPlaying, comments: CommentsUi, onSeek: (Long) -> Unit, onUseChapters: (String, String, List<Chapter>) -> Unit, onStopChapters: () -> Unit, page: ScrollState, modifier: Modifier = Modifier) {
    val library = LocalPlayerUi.current.library
    val subs by remember(library) { library.subscriptions.all() }.collectAsState(emptyList())
    val below = comments.below
    // why: the user's pick wins; until then the description opens by itself only once the item is known to have no comments below
    var picked by remember(n.item) { mutableStateOf<Boolean?>(null) }
    val expanded = picked ?: (comments.belowOff != null)
    val reduce = reduceMotion()
    // why: a multi-channel item opens the channel list instead of jumping to the primary (ADR 0154)
    var channelsDialog by remember(n.item) { mutableStateOf<List<ChannelTarget>?>(null) }
    var subscribing by remember(n.item) { mutableStateOf(false) }
    var confirmUnsub by remember(n.item) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(modifier.padding(top = Spacing.md)) {
        Column(Modifier.padding(top = Spacing.xs)) {
            Text(rememberBranded(n.item).title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            partLabel(n)?.let { Text("$it · ${n.part?.title.orEmpty()}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                ?: nowPlayingEntryLine(n)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            n.relay?.let { Text(stringResource(Res.string.player_through, it.deviceName), Modifier.testTag("player-through"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        val d = n.detail
        val toggle: @Composable () -> Unit = {
            val state = stringResource(if (expanded) Res.string.player_description_expanded else Res.string.player_description_collapsed)
            val label = stringResource(if (expanded) Res.string.player_description_hide else Res.string.player_description_show)
            Tip(label) {
                IconButton({ picked = !expanded }, Modifier.testTag("details-expand").semantics { stateDescription = state }) {
                    Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, label)
                }
            }
        }
        // why: ADR 0058, views, date and category sit under the channel's name; ADR 0137, the description's arrow ends the channel row
        val hasFacts = d?.views != null || d?.item?.publishedAtMillis != null || d?.category != null
        val targets = rememberChannelTargets(n.item.source, n.item.itemId, n.item.creatorChannels())
        val primary = targets.singleOrNull()
        // why: while the flow has not emitted the control is hidden, so an already-followed channel never flashes Subscribe
        val isSubscribed by produceState<Boolean?>(null, primary) {
            val one = primary
            if (one == null) {
                value = false
            } else {
                library.subscriptions.of(one.source, one.creator.id).collect { value = it != null }
            }
        }
        val openChannel = if (targets.size > 1) {
            { channelsDialog = targets }
        } else {
            creatorLink(n.item)
        }
        val name = n.item.creatorName
        if (name != null) {
            ListItem(
                headlineContent = { Text(targets.map { it.creator }.channelLabel().ifEmpty { name }, style = MaterialTheme.typography.titleSmall) },
                supportingContent = if (!hasFacts) null else ({ DetailsFacts(d.views, d.item.publishedAtMillis, d.category, LocalTextStyle.current, LocalContentColor.current) }),
                leadingContent = { Avatar(name, playerCreatorAvatar(n, subs), Sizes.avatar) },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (targets.size > 1) {
                            FilledTonalButton({ channelsDialog = targets }) { Text(stringResource(Res.string.channel_subscribe)) }
                        } else if (primary != null && isSubscribed != null) {
                            if (isSubscribed == true) {
                                OutlinedButton({ confirmUnsub = true }) { Text(stringResource(Res.string.channel_unsubscribe)) }
                            } else {
                                FilledTonalButton({ subscribing = true }) { Text(stringResource(Res.string.channel_subscribe)) }
                            }
                        }
                        toggle()
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.testTag("details-channel").clip(MaterialTheme.shapes.large).let { m -> if (openChannel == null) m else m.clickable(onClickLabel = stringResource(Res.string.channel_open), role = Role.Button, onClick = openChannel) },
            )
        } else {
            Row(Modifier.fillMaxWidth().testTag("details-channel"), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (hasFacts) DetailsFacts(d.views, d.item.publishedAtMillis, d.category, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.padding(vertical = Spacing.sm))
                }
                toggle()
            }
        }
        if (subscribing) primary?.let { SubscribeDialog(library, it.source, it.creator, onDismiss = { subscribing = false }) }
        if (confirmUnsub) {
            primary?.let { one ->
                ConfirmDialog(
                    title = stringResource(Res.string.subs_unsub_title),
                    text = stringResource(Res.string.subs_unsub_body, one.creator.name),
                    confirmLabel = stringResource(Res.string.subs_unsubscribe),
                    destructive = true,
                    onConfirm = { scope.launch { library.subscriptions.remove(one.source, one.creator.id) } },
                    onDismiss = { confirmUnsub = false },
                )
            }
        }
        channelsDialog?.let { ChannelListDialog(it, onDismiss = { channelsDialog = null }) }
        // why: ADR 0148, who reads an audiobook sits next to its author
        n.narrators.takeIf { it.isNotEmpty() }?.let { names ->
            Text(
                stringResource(Res.string.player_read_by, names.joinToString(", ")),
                Modifier.padding(horizontal = Spacing.md).testTag("details-narrators"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(
            expanded,
            enter = if (reduce) EnterTransition.None else fadeIn() + expandVertically(),
            exit = if (reduce) ExitTransition.None else shrinkVertically() + fadeOut(),
        ) {
            Surface(Modifier.fillMaxWidth().padding(top = Spacing.sm).testTag("details-description"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                val text = d?.let { withoutChapterLines(it.description.orEmpty(), it.chapters) }?.takeIf { it.isNotBlank() }
                when {
                    text != null -> LinkedText(text, LinkContext(n.item.source, n.item.sourceId), Modifier.padding(Spacing.md), current = n.item, onSeek = onSeek)
                    d == null && n.error == null -> DetailsLoading()
                    else -> Text(stringResource(Res.string.player_no_description), Modifier.padding(Spacing.md), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        PlayerActions(n, compact = false, Modifier.padding(vertical = Spacing.sm))
        // why: ADR 0073, the comments' place shows from the start with a loading indicator, and goes only once the item is known to have none below
        if (below != null || comments.belowPending) {
            Text(stringResource(Res.string.player_comments), Modifier.padding(top = Spacing.md).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Surface(Modifier.fillMaxWidth().padding(top = Spacing.sm).testTag("details-comments"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                if (below != null) {
                    val end by below.end.collectAsState()
                    val loaded by below.loaded.collectAsState()
                    if (loaded == 0 && end == ListEnd.BUTTON) {
                        Box(Modifier.fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center) {
                            FilledTonalButton(below::loadMore, Modifier.testTag("comments-load")) { Text(stringResource(Res.string.comments_load)) }
                        }
                    } else {
                        CommentsBelow(
                            below, n.item, onSeek, page, Modifier.padding(vertical = Spacing.sm), order = comments.order, onOrder = comments.onOrder, offered = comments.offered,
                            chapters = n.commentChapters, onUseChapters = { c, list -> onUseChapters(c.id, c.author?.name.orEmpty(), list) }, onStopChapters = onStopChapters,
                        )
                    }
                } else {
                    DetailsLoading()
                }
            }
        }
    }
}

/** Views, date and category under the channel's name (ADR 0058); the category has its icon before it. Nothing when all three are missing. */
@Composable
internal fun DetailsFacts(views: Long?, publishedAtMillis: Long?, category: String?, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val lead = listOfNotNull(
        views?.let { stringResource(Res.string.player_views, compactCount(it)) },
        publishedAtMillis?.let { relativeTime(it) },
    ).joinToString(" · ")
    if (lead.isEmpty() && category == null) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (lead.isNotEmpty()) Text(lead + if (category != null) " · " else "", style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (category != null) {
            // why: decorative, the label next to it is what a screen reader reads
            Icon(categoryIcon(category), null, Modifier.padding(end = 4.dp).size(16.dp).testTag("details-category-icon"), tint = color)
            Text(categoryLabelOrSourceName(category), style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DetailsLoading() {
    Box(Modifier.fillMaxWidth().padding(Spacing.lg).testTag("details-loading"), contentAlignment = Alignment.Center) { LoadingIndicator() }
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
        modifier.clip(CircleShape).background(Scrim).padding(horizontal = if (label) 12.dp else 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val text = stringResource(Res.string.player_audio_only)
        Icon(Icons.Default.Headphones, if (label) null else text, Modifier.size(if (label) 18.dp else 14.dp), tint = OnScrim)
        if (label) Text(text, color = OnScrim, style = MaterialTheme.typography.labelLarge)
    }
}
