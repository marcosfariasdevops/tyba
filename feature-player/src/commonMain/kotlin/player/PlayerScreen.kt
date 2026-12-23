@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Crop169
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.bookmarks_add
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.bookmarks_add_at
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.bookmarks_saved
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_off
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_pending
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_range
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ask_skip
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_aspect_crop
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_aspect_fit
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_aspect_ratio
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_aspect_stretch
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_brightness
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_comments
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_pip
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_screenshot
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_screenshot_failed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_screenshot_saved
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_seek_back
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_seek_forward
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_skipped
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_end_chapter_label
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_end_label
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_off
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_timer
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_stats
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_style
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitles_translated
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_theater
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume_boost
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume_boost_value
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SeekPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SleepState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.controlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.showsMusicPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AudioOnlyBadge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookmarkNoteDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalKeymap
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneAnchors
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowTitleBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chapterAt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.displayLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.segmentLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.pickers_auto
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_skip
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_together
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.roundToInt

/** The frames for which the comments' card claims the focus once their sheet has closed. */
private const val SHEET_FOCUS_FRAMES = 4

/**
 * The expanded player (docs/player.md): the video with its controls, the page under it and the side panel, or the music page. App draws it outside
 * NavDisplay, so [viewModel] is App's and follows the item playing. [together] is Watch together's session and start, from App.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(player: PlayerUi, onCollapse: () -> Unit, modifier: Modifier = Modifier, titleBar: Boolean = false, together: WatchControls, viewModel: PlayerViewModel = koinViewModel()) {
    val reduce = reduceMotion()
    val controller = player.controller
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    val platform = player.platform
    val engine = platform.engine
    val np by controller.nowPlaying.collectAsStateWithLifecycle()
    val es by engine.state.collectAsStateWithLifecycle()
    val fullscreen by platform.windowMode.fullscreen.collectAsStateWithLifecycle()
    val inPip by platform.windowMode.inPictureInPicture.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val keptStored by viewModel.keptLanguages.collectAsStateWithLifecycle()
    val kept = keptLanguagesFor(keptStored, Locale.current.toLanguageTag())
    SideEffect { viewModel.show(np) }
    val settings = state.settings
    val gestures = settings.gestures
    val levels = platform.levels
    val systemVolume = settings.systemVolume
    val systemBrightness = settings.systemBrightness
    DisposableEffect(levels, systemBrightness) {
        levels.playerShown(true, systemBrightness)
        onDispose { levels.playerShown(false, systemBrightness) }
    }
    val notices = LocalNotices.current
    val snackbar = notices.host
    val scope = rememberCoroutineScope()
    val collapseTo = rememberUpdatedState(onCollapse)
    val s = remember(player, viewModel) { PlayerScreenState(player, scope, { collapseTo.value() }, { viewModel.watchSession }, viewModel::addBookmark) }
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
    // why: keep the desktop side panel preference separate from the narrow bottom sheet so shrinking below the breakpoint does not pop up a sheet or close the panel on restore
    var desktopPanelOpen by remember { mutableStateOf(true) }
    // why: saved as the navigator is, so a sheet that was up on one pane comes back and only a panel from beside the video is closed
    var lastMultiPane by rememberSaveable { mutableStateOf(multiPane) }
    // why: hide the supporting pane synchronously on the frame a two-pane window shrinks to one pane so SupportingPaneScaffold never mounts and disposes a transient levitated Popup before navigateBack runs
    val collapsingToSinglePane = lastMultiPane && !multiPane
    val sheetOpen = !multiPane && panelOpen && !panelHidden && !collapsingToSinglePane
    if (!panelHidden && s.drawerTab != null) {
        SideEffect { s.closeDrawer() }
    }
    LaunchedEffect(multiPane) {
        if (collapsingToSinglePane && panelOpen) {
            panes.navigateBack(BackNavigationBehavior.PopUntilCurrentDestinationChange)
        } else if (multiPane && desktopPanelOpen && !panelOpen) {
            panes.navigateTo(SupportingPaneScaffoldRole.Supporting)
        }
        lastMultiPane = multiPane
    }
    fun togglePanel() {
        val open = panes.currentDestination?.pane == SupportingPaneScaffoldRole.Supporting
        if (multiPane) desktopPanelOpen = !open
        scope.launch {
            if (open) {
                panes.navigateBack(BackNavigationBehavior.PopUntilCurrentDestinationChange)
            } else {
                panes.navigateTo(SupportingPaneScaffoldRole.Supporting)
            }
        }
    }

    // why: saved as the navigator is, so a sheet that comes back holds what it held
    var sheetComments by rememberSaveable { mutableStateOf(false) }

    /** On one pane the sheet holds the panel or, from their card, the comments; the other one takes its place while it is up. */
    fun openSheet(comments: Boolean) {
        sheetComments = comments
        if (!sheetOpen) togglePanel()
    }

    fun openComments() = openSheet(comments = true)
    fun openPanel(tab: PanelTab) {
        s.showTab(tab)
        openSheet(comments = false)
    }
    val focus = remember { FocusRequester() }
    val playing = es.playing
    val comments = commentsUi(np, state.comments, settings.commentsMode, settings.commentOrder, viewModel::setCommentOrder)
    // why: the item can change under the sheet, and one with no comments has only the panel to show there
    val commentsInSheet = sheetComments && (comments.below != null || comments.belowPending)
    val commentsOpen = sheetOpen && commentsInSheet
    val cardFocus = remember { FocusRequester() }
    var commentsWereOpen by remember { mutableStateOf(false) }
    // why: Material gives the focus to a sheet that comes up and then to the page's first control, not to the card that opened the comments
    LaunchedEffect(commentsOpen) {
        val closed = commentsWereOpen && !commentsOpen
        commentsWereOpen = commentsOpen
        if (!closed) return@LaunchedEffect
        // why: the panel button keeps the focus as it swaps the comments for the panel; where there is no card or it takes none, the player's keys still work.
        // Material gives the focus to the page's first control a frame or two after the sheet goes, so the card asks again until that is over
        repeat(SHEET_FOCUS_FRAMES) {
            withFrameNanos {}
            if (sheetComments && (sheetOpen || !cardFocus.requestFocus())) focus.requestFocus()
        }
    }
    LoadTimedComments(comments.track, es.positionMillis)
    val bookmarkItem = np?.item
    val bookmarks = state.bookmarks
    val queue = remember(viewModel, state.queue) { viewModel.queueOf(state.queue, scope, player::open) }
    val marks = remember(viewModel, s, bookmarks) { PlayerBookmarks(bookmarks, s::addBookmark, viewModel::setBookmarkNote, viewModel::deleteBookmark) }
    val done = remember(viewModel, state.entryProgress, state.partProgress) { PartsDone(state.entryProgress, state.partProgress, viewModel::markPartHeard) }
    val channel = PlayerChannel(state.subscriptions, state.channelTargets, state.subscribing, state.groups, viewModel::showSubscribe, viewModel::subscribe, viewModel::unsubscribe)

    val translated = stringResource(PlayerRes.string.player_subtitles_translated, "%s")
    SideEffect { controller.translatedLabel = { translated.replace("%s", displayLanguage(it)) } }
    DisposableEffect(Unit) {
        focus.requestFocus()
        onDispose {}
    }
    DisposableEffect(playing, s.menu, s.drawerTab, s.controlsFocused) {
        s.syncAutoHide(playing)
        onDispose {}
    }
    DisposableEffect(bookmarkItem) {
        onDispose { s.endHoldSpeed() }
    }
    LaunchedEffect(s) { s.snacks.collect { scope.launch { snackbar.show(it) } } }

    val keys = modifier
        .focusRequester(focus)
        .focusable()
        .onPreviewKeyEvent { e ->
            s.poke()
            if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                if (s.drawerTab != null) {
                    s.closeDrawer()
                } else if (sheetOpen) {
                    togglePanel()
                } else {
                    s.collapse()
                }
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

    val votes = rememberUpdatedState(state.votes)
    val upNext = rememberUpdatedState(state.upNext)
    val installed by remember(extensions) { extensions.installed() }.collectAsStateWithLifecycle(emptyList())
    val sourceName = rememberUpdatedState(np?.item?.let { sourceLabel(it.source, installed, missing = "") }?.ifEmpty { null })
    val togetherNow = rememberUpdatedState(together)
    val actionsHost = remember(player, viewModel) { PlayerActionsHost(player::open, { player.controller.engine.state.value.positionMillis }, { togetherNow.value }, scope, notices, viewModel.menu, viewModel.links, viewModel::playerContext, { votes.value }, { upNext.value }, { sourceName.value }) }

    CompositionLocalProvider(LocalPlayerActions provides actionsHost) {
        Box(keys.fillMaxSize()) {
            val n = np
            if (n != null && !fullscreen && n.showsMusicPlayer) {
                Column(Modifier.fillMaxSize()) {
                    if (titleBar) WindowTitleBar()
                    Box(Modifier.weight(1f)) { MusicPlayer(player, n, es, queue, s::collapse) }
                }
            } else {
                val fitLabel = stringResource(PlayerRes.string.player_aspect_fit)
                val cropLabel = stringResource(PlayerRes.string.player_aspect_crop)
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
                            .playerPinchZoom(
                                enabled = gestures.on(Gesture.PINCH_ZOOM) && n?.audioOnly != true,
                                locked = s.controlsLocked,
                                onZoomIn = {
                                    controller.setVideoScaleMode(VideoScaleMode.CROP)
                                    s.showFeedback(cropLabel)
                                },
                                onZoomOut = {
                                    controller.setVideoScaleMode(VideoScaleMode.FIT)
                                    s.showFeedback(fitLabel)
                                },
                            )
                            .playerHoldSpeed(
                                enabled = gestures.on(Gesture.HOLD_SPEED),
                                locked = s.controlsLocked,
                                onStart = { s.startHoldSpeed(gestures.on(Gesture.HOLD_SPEED)) },
                                onEnd = s::endHoldSpeed,
                            )
                            .playerGestures(
                                gestures,
                                fullscreen,
                                platform.windowMode::setFullscreen,
                                onMinimize = s::collapse,
                                onVolumeByHeightFraction = { s.dragVolume(it, systemVolume) },
                                onBrightnessByHeightFraction = { s.dragBrightness(it, systemBrightness) },
                                onLevelEnd = s::endLevelDrag,
                                locked = s.controlsLocked,
                            )
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onDoubleTap = { at -> s.doubleTap(forward = at.x > size.width / 2, seekGesture = gestures.on(Gesture.DOUBLE_TAP_SEEK)) },
                                    onTap = { if (s.drawerTab != null) s.closeDrawer() else s.tap() },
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
                        MaterialTheme(colorScheme = hudDarkColorScheme()) {
                            Box(Modifier.matchParentSize()) {
                                // why: each bar sits on the side away from the finger that drags it, so the hand never covers it
                                s.dragVolume?.let {
                                    LevelBar(it, if (it == 0f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, stringResource(PlayerRes.string.player_volume), Modifier.align(Alignment.CenterStart).padding(Spacing.lg).testTag("level-volume"))
                                }
                                s.dragBrightness?.let {
                                    LevelBar(it, Icons.Default.BrightnessMedium, stringResource(PlayerRes.string.player_brightness), Modifier.align(Alignment.CenterEnd).padding(Spacing.lg).testTag("level-brightness"))
                                }
                                if (n != null && s.showStats) {
                                    StatsOverlay(es.stats, Modifier.align(Alignment.TopStart).padding(8.dp))
                                }
                                HudStatusPill(
                                    holdSpeedActive = s.holdSpeedActive,
                                    holdSpeedTarget = s.holdSpeedTarget,
                                    feedback = s.hudFeedback,
                                    modifier = Modifier.align(Alignment.TopCenter),
                                )
                                AnimatedVisibility(
                                    s.controlsShown || !playing || s.drawerTab != null,
                                    Modifier.fillMaxSize(),
                                    enter = if (reduce) EnterTransition.None else fadeIn() + expandIn(),
                                    exit = if (reduce) ExitTransition.None else shrinkOut() + fadeOut(),
                                ) {
                                    if (n != null) {
                                        if (s.controlsLocked) {
                                            HudLockedOverlay(onUnlock = s::unlockControls)
                                        } else {
                                            Controls(
                                                player = player,
                                                n = n,
                                                es = es,
                                                comments = comments,
                                                wide = multiPane,
                                                fullscreen = fullscreen,
                                                failed = n.error != null,
                                                menu = s.menu,
                                                setMenu = { s.menu = it },
                                                theater = s.theater,
                                                panelOpen = panelOpen && !commentsOpen,
                                                drawerTab = s.drawerTab,
                                                lastDrawerTab = s.lastDrawerTab,
                                                showRemainingTime = s.showRemainingTime,
                                                onToggleRemainingTime = s::toggleRemainingTime,
                                                onCollapse = s::collapse,
                                                onLock = s::lockControls,
                                                showLock = s.touch,
                                                onFeedback = s::showFeedback,
                                                onTheater = s::toggleTheater,
                                                onFullscreen = s::toggleFullscreen,
                                                onPip = platform.windowMode::enterPictureInPicture,
                                                onPanel = {
                                                    // why: over the comments' sheet the button puts the panel in its place rather than closing it
                                                    val swap = commentsOpen
                                                    sheetComments = false
                                                    if (!swap) togglePanel()
                                                },
                                                onChapterSeek = {
                                                    // why: only switch tabs when the drawer or panel is already open; never pop it open during scrubbing
                                                    if (panelHidden) {
                                                        if (s.drawerTab != null) s.openDrawer(PlayerDrawerTab.CHAPTERS)
                                                    } else if (panelOpen && !commentsOpen) {
                                                        s.showTab(PanelTab.CHAPTERS)
                                                    }
                                                },
                                                bookmarks = bookmarks,
                                                onBookmark = s::addBookmark,
                                                onShoot = s::shoot,
                                                onStats = s::toggleStats,
                                                onFocusWithin = { s.controlsFocused = it },
                                                controller = controller,
                                                queue = queue,
                                                segmentColors = state.segmentColors,
                                                subtitleAppearance = settings.subtitles,
                                                onCommentsMode = viewModel::setCommentsMode,
                                                centerPlay = s.touch,
                                                onChapters = {
                                                    if (panelHidden) {
                                                        s.openDrawer(PlayerDrawerTab.CHAPTERS)
                                                    } else {
                                                        s.showTab(PanelTab.CHAPTERS)
                                                        sheetComments = false
                                                        if (!panelOpen) togglePanel()
                                                    }
                                                },
                                                onOpenDrawer = s::openDrawer,
                                                onToggleDrawer = s::toggleDrawer,
                                                onCloseDrawer = s::closeDrawer,
                                            )
                                        }
                                    }
                                }
                                AnimatedVisibility(
                                    s.flash != null,
                                    Modifier.align(Alignment.Center),
                                    enter = EnterTransition.None,
                                    exit = if (reduce) ExitTransition.None else fadeOut() + scaleOut(targetScale = 1.5f),
                                ) { PlayPauseBadge(s.flash ?: playing) }
                                s.seekBadge?.let { SeekBadge(it, Modifier.align(if (it > 0) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 48.dp)) }
                            }
                        }
                        // why: drawn over the controls' scrim, so a slow open or seek never looks like a frozen frame
                        if (n != null && n.error == null && (n.loading || es.buffering)) PlayerLoading()
                        n?.error?.let { err ->
                            val cause = n.errorCause
                            if (cause != null && diagnoseSourceError(cause) != SourceErrorKind.OTHER) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    SourceRecovery(cause, { controller.retry(cause) }, extensions, device)
                                }
                            } else {
                                PlaybackError(err, n.item.membersOnly, n.item.url, { if (cause != null) controller.retry(cause) else controller.open(n.item) }, Modifier.fillMaxSize())
                            }
                        }
                    }
                }
                // why: fullscreen and the page are different call sites; movable content moves the one VideoSurface instead of disposing and recreating mpv's view
                val latest = rememberUpdatedState(drawVideo)
                val video = remember { movableContentOf<Modifier> { m -> latest.value(m) } }
                BackHandler(enabled = sheetOpen || s.drawerTab != null || s.controlsLocked) {
                    if (s.controlsLocked) {
                        s.unlockControls()
                    } else if (s.drawerTab != null) {
                        s.closeDrawer()
                    } else {
                        togglePanel()
                    }
                }
                // why: theater and fullscreen show the main pane only; on two panes Material always shows the supporting pane, so a closed panel is hidden here
                val paneValue = if (panelHidden || collapsingToSinglePane || (multiPane && !panelOpen)) MainOnly else panes.scaffoldValue
                var sheetHeight by remember { mutableStateOf(Dp.Unspecified) }
                val page = rememberScrollState()
                val seekFromPage = seekAndScrollTop(controller::seekTo, page, scope, reduce)
                // why: the width the panel was dragged to stays for the next video and the next session
                val panelWidth by rememberUpdatedState(settings.panelWidth)
                val savedAnchorIndex = panelWidth.coerceIn(SidePaneAnchors.indices)
                val savedAnchor = SidePaneAnchors[savedAnchorIndex]
                val expansion = rememberPaneExpansionState(keyProvider = paneValue, anchors = SidePaneAnchors, initialAnchoredIndex = savedAnchorIndex)
                var settledWidthPx by remember { mutableIntStateOf(0) }
                var currentWidthPx by remember { mutableIntStateOf(0) }
                LaunchedEffect(expansion) {
                    snapshotFlow { expansion.currentAnchor }.collect { a ->
                        if (multiPane && !panelHidden && panelOpen && currentWidthPx > 0 && (settledWidthPx == 0 || currentWidthPx == settledWidthPx)) {
                            SidePaneAnchors.indexOf(a).takeIf { it >= 0 && it != panelWidth }?.let(viewModel::setPanelWidth)
                        }
                    }
                }
                // why: docs/player.md, the page sits on the chrome with the window buttons above; the rail's column is gone and the back arrow lives in the video's bar
                val paged = !fullscreen
                // why: #399 and #445, a phone in landscape or portrait gives the video the whole width; the frame is for windows with room
                val framed = paged && !window.compactHeight && !window.compactWidth
                Column(Modifier.fillMaxSize().background(if (paged) MaterialTheme.colorScheme.surfaceContainerLow else Color.Black)) {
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
                                    val videoHeight = playerVideoHeight(maxWidth, maxHeight, theater = s.theater || !framed)
                                    // why: the sheet fills the page below the video, so the video stays in sight while the panel is up
                                    val below = maxOf(maxHeight - videoHeight, maxHeight / 2)
                                    SideEffect { sheetHeight = below }
                                    val videoWidth = if (framed) minOf(maxWidth, videoHeight * 16f / 9f) else maxWidth
                                    // why: a window with room shows the video and its details as two cards; a phone's page is one surface with the video across it
                                    val card = if (framed) MaterialTheme.shapes.large else RectangleShape
                                    Column(
                                        Modifier.fillMaxSize().background(if (framed) Color.Transparent else MaterialTheme.colorScheme.surface).verticalScroll(page),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        video(Modifier.height(videoHeight).width(videoWidth).then(if (framed) Modifier.clip(card) else Modifier))
                                        if (framed) Spacer(Modifier.height(Spacing.sm))
                                        if (n != null) {
                                            Surface(Modifier.fillMaxWidth(), shape = card) {
                                                VideoDetails(
                                                    n, comments, channel, seekFromPage, controller::useCommentChapters, controller::clearCommentChapters, page,
                                                    titleLanguages = viewModel.titleLanguages,
                                                    kept = kept,
                                                    onComments = if (multiPane) null else ::openComments,
                                                    commentsFocus = cardFocus,
                                                ) { inset -> if (!multiPane) UpNextBelow(player, n, queue, done, inset, ::openPanel) }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        side = {
                            val levitated = !multiPane
                            Surface(Modifier.fillMaxSize(), shape = if (levitated || !framed) RectangleShape else MaterialTheme.shapes.large, color = if (levitated) Color.Transparent else MaterialTheme.colorScheme.surface) {
                                BoxWithConstraints(Modifier.fillMaxSize().testTag("player-panel")) {
                                    if (n == null) return@BoxWithConstraints
                                    // why: the panel's rows line up with its chips, whatever margin the window's grids have
                                    CompositionLocalProvider(LocalGridMargin provides Spacing.gutter) {
                                        // why: the sheet closes over its content, so its last content stays drawn until it is gone
                                        if (levitated && commentsInSheet) {
                                            CommentsSheet(n, comments, controller::seekTo, controller::useCommentChapters, controller::clearCommentChapters)
                                        } else {
                                            SidePanel(player, n, comments, es.positionMillis, es.durationMillis, controller::seekTo, marks, queue, done, Modifier.fillMaxSize(), panelThumbnail(maxWidth), requestedTab = s.requestedTab, onTabShown = s::tabShown)
                                        }
                                    }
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
                    stringResource(PlayerRes.string.bookmarks_add_at, formatTime(at)),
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
            if (showSnackbar(getString(PlayerRes.string.player_skipped, getString(segmentLabel(s.segment.category))), getString(CoreRes.string.player_undo), duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) s.undo()

        is PlayerSnack.AskSkip -> {
            val r = showSnackbar(
                getString(PlayerRes.string.player_ask_skip, getString(segmentLabel(s.segment.category))),
                getString(CoreRes.string.player_skip),
                duration = SnackbarDuration.Long,
            )
            if (r == SnackbarResult.ActionPerformed) s.accept()
        }

        is PlayerSnack.Failed -> showSnackbar(shortError(s.message))

        is PlayerSnack.Screenshot -> showSnackbar(
            if (s.where != null) getString(PlayerRes.string.player_screenshot_saved, s.where) else getString(PlayerRes.string.player_screenshot_failed),
        )

        is PlayerSnack.BookmarkSaved -> showSnackbar(getString(PlayerRes.string.bookmarks_saved, formatTime(s.atMillis)))
    }
}

@Composable
private fun Controls(
    player: PlayerUi,
    n: NowPlaying,
    es: io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState,
    comments: CommentsUi,
    wide: Boolean,
    fullscreen: Boolean,
    failed: Boolean,
    menu: Menu?,
    setMenu: (Menu?) -> Unit,
    theater: Boolean,
    panelOpen: Boolean,
    drawerTab: PlayerDrawerTab?,
    lastDrawerTab: PlayerDrawerTab,
    showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit,
    onCollapse: () -> Unit,
    onLock: () -> Unit,
    showLock: Boolean,
    onFeedback: (String) -> Unit,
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
    controller: PlayerController,
    queue: PlayerQueue,
    segmentColors: Map<SegmentCategory, Long>,
    subtitleAppearance: SubtitleAppearance,
    onCommentsMode: (CommentsMode) -> Unit,
    centerPlay: Boolean,
    onChapters: () -> Unit,
    onOpenDrawer: (PlayerDrawerTab) -> Unit,
    onToggleDrawer: (PlayerDrawerTab) -> Unit,
    onCloseDrawer: () -> Unit,
) {
    val chapters = n.chapters
    val c = controller.controls.collectAsStateWithLifecycle().value ?: controlState(n, es)
    val frames = player.platform.frames
    val preview = remember(frames, n.item) { frames?.let { SeekPreview(it) } }
    LaunchedEffect(preview) { preview?.run() }
    val abLoop by controller.abLoop.collectAsStateWithLifecycle()
    val subtitleDelayRange = player.platform.engine.subtitleDelayRange
    val belowState by (comments.below?.state ?: remember { MutableStateFlow(CommentsState()) }).collectAsStateWithLifecycle()
    // why: the seek bar's heat reads the comments below, so their first page loads with the player, not only once the page scrolls to them
    DisposableEffect(comments.below) {
        comments.below?.nearEnd()
        onDispose {}
    }
    val timedBelow = remember(belowState) { belowState.threads.flatMap { listOf(it.comment) + it.replies } }
    val sleep by controller.sleepTimer.state.collectAsStateWithLifecycle()
    val options = controller.options.collectAsStateWithLifecycle().value.orEmpty()
    val sleepLabel = when (val st = sleep) {
        SleepState.Off -> stringResource(PlayerRes.string.player_sleep_off)
        is SleepState.Counting -> formatTime(st.remainingMillis)
        SleepState.EndOfItem -> stringResource(if (n.item.type == ContentType.AUDIOBOOK) PlayerRes.string.player_sleep_end_chapter_label else PlayerRes.string.player_sleep_end_label)
        SleepState.Fading -> formatTime(0)
    }
    val sleepDescription = stringResource(PlayerRes.string.player_sleep_timer)
    val translations = c.translations
    val qualityLabel = c.qualityHeight?.let { "${it}p" } ?: stringResource(CoreRes.string.pickers_auto)
    val abLoopLabel = abLoop.startMillis?.let { start ->
        val end = abLoop.endMillis
        if (end != null && end > start) {
            stringResource(PlayerRes.string.player_ab_loop_range, formatTime(start), formatTime(end))
        } else {
            stringResource(PlayerRes.string.player_ab_loop_pending, formatTime(start))
        }
    } ?: stringResource(PlayerRes.string.player_ab_loop_off)
    val overlayDrawerAvailable = fullscreen || theater
    CompositionLocalWhite {
        BoxWithConstraints(Modifier.fillMaxSize().semantics { isTraversalGroup = true }.onFocusChanged { onFocusWithin(it.hasFocus) }) {
            // why: docs/ui.md, the bar's own width class: compact moves captions and options to the top bar and drops volume
            val barClass = paneSizeClass(maxWidth)
            val narrow = !barClass.atLeastMedium
            val roomy = barClass.atLeastExpanded
            // why: docs/player.md & 0160, the bar keeps what a viewer reaches for while watching; every other setting is in Options or the overlay panel
            val displayExtras = listOfNotNull(
                if (!n.audioOnly) {
                    OptRow.Sub(
                        Icons.Default.AspectRatio,
                        stringResource(PlayerRes.string.player_aspect_ratio),
                        scaleModeLabel(c.videoScaleMode),
                        VideoScaleMode.entries.map { mode ->
                            OptRow.Choice(scaleModeLabel(mode), c.videoScaleMode == mode) {
                                controller.setVideoScaleMode(mode)
                            }
                        },
                    )
                } else {
                    null
                },
                if (wide && !fullscreen) {
                    OptRow.Toggle(Icons.Default.Crop169, stringResource(PlayerRes.string.player_theater), theater) { onTheater() }
                } else {
                    null
                },
            )
            val insertAfterQuality = options.any { it.id == OptionId.QUALITY }
            val insertBeforeId = if (insertAfterQuality) null else options.firstOrNull { it.id == OptionId.SPEED || it.id == OptionId.AUDIO_ONLY }?.id
            val insertedInLoop = insertAfterQuality || insertBeforeId != null
            val watchStart = LocalPlayerActions.current.together().start(n.item, position = { controller.engine.state.value.positionMillis })
            val watchLabel = stringResource(CoreRes.string.watch_together)
            val optionRows = buildList {
                options.forEach { row ->
                    if (row.id == insertBeforeId) addAll(displayExtras)
                    if (row.id == OptionId.AUDIO_ONLY) add(OptRow.Divider)
                    if (row.id == OptionId.SLEEP_TIMER && comments.available) {
                        add(
                            OptRow.Sub(
                                Icons.AutoMirrored.Filled.Comment,
                                stringResource(PlayerRes.string.player_comments),
                                stringResource(commentsModeLabel(comments.mode)),
                                CommentsMode.entries.map { m -> OptRow.Choice(stringResource(commentsModeLabel(m)), m == comments.mode) { onCommentsMode(m) } },
                            ),
                        )
                    }
                    when (row) {
                        is OptionRow.Menu -> {
                            if (row.id == OptionId.SPEED) {
                                add(
                                    OptRow.CustomSub(optionIcon(row.id), optionTitle(row.id), c.speedLabel) {
                                        ExpressiveSpeedPanel(es.speed, controller::setSpeed)
                                    },
                                )
                            } else {
                                val choices = row.choices.map { ch -> OptRow.Choice(choiceLabel(ch.command, audiobook = n.item.type == ContentType.AUDIOBOOK), ch.checked) { controller.perform(ch.command) } }
                                val value = when (row.id) {
                                    OptionId.QUALITY -> qualityLabel
                                    OptionId.SLEEP_TIMER -> sleepLabel
                                    else -> choices.firstOrNull { it.selected }?.label.orEmpty()
                                }
                                add(OptRow.Sub(optionIcon(row.id), optionTitle(row.id), value, choices))
                            }
                            if (insertAfterQuality && row.id == OptionId.QUALITY) addAll(displayExtras)
                        }

                        is OptionRow.Toggle -> {
                            add(OptRow.Toggle(optionIcon(row.id), optionTitle(row.id), row.on) { controller.perform(row.command) })
                        }
                    }
                    if (row.id == OptionId.SLEEP_TIMER) {
                        add(
                            OptRow.CustomSub(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                stringResource(PlayerRes.string.player_volume_boost),
                                stringResource(PlayerRes.string.player_volume_boost_value, (c.volumeBoost * 100f).roundToInt()),
                            ) {
                                VolumeBoostPanel(c.volumeBoost, controller::setVolumeBoost)
                            },
                        )
                        if (!c.live) {
                            add(
                                OptRow.CustomSub(
                                    Icons.Default.Repeat,
                                    stringResource(PlayerRes.string.player_ab_loop),
                                    abLoopLabel,
                                ) {
                                    AbLoopPanel(
                                        loop = abLoop,
                                        positionMillis = es.positionMillis,
                                        onSetA = { controller.setLoopStart() },
                                        onSetB = { controller.setLoopEnd() },
                                        onClear = controller::clearAbLoop,
                                    )
                                },
                            )
                        }
                        if (c.subtitlesMenu) {
                            add(
                                OptRow.CustomSub(
                                    Icons.Default.Subtitles,
                                    stringResource(PlayerRes.string.player_subtitle_style),
                                    formatDelaySeconds(es.subtitleDelayMillis),
                                ) {
                                    SubtitleTuningSection(
                                        appearance = subtitleAppearance,
                                        delayMillis = es.subtitleDelayMillis,
                                        delayRange = subtitleDelayRange,
                                        onScale = controller::setSubtitleScale,
                                        onBgAlpha = controller::setSubtitleBackgroundAlpha,
                                        onDelay = controller::setSubtitleDelay,
                                    )
                                },
                            )
                        }
                    }
                }
                if (!insertedInLoop) addAll(displayExtras)
                add(OptRow.Divider)
                // why: a phone's bar has no room for the picture-in-picture button
                if (narrow && !n.audioOnly) add(OptRow.Act(Icons.Default.PictureInPictureAlt, stringResource(PlayerRes.string.player_pip), onPip))
                if (!c.live) add(OptRow.Act(Icons.Default.Flag, stringResource(PlayerRes.string.bookmarks_add), onBookmark))
                if (!n.audioOnly) add(OptRow.Act(Icons.Default.PhotoCamera, stringResource(PlayerRes.string.player_screenshot), onShoot))
                add(OptRow.Act(Icons.Default.Info, stringResource(PlayerRes.string.player_stats), onStats))
                watchStart?.takeUnless { c.live }?.let { add(OptRow.Act(Icons.Default.Group, watchLabel, it)) }
            }
            HudScrims(narrow, bottom = !failed, Modifier.matchParentSize())
            HudTopChrome(
                n = n,
                fullscreen = fullscreen,
                narrow = narrow,
                failed = failed,
                showLock = showLock,
                onCollapse = onCollapse,
                onLock = onLock,
                pickers = {
                    HudPickers(
                        c = c,
                        es = es,
                        translations = translations,
                        overlayDrawerAvailable = overlayDrawerAvailable,
                        menu = menu,
                        setMenu = setMenu,
                        optionRows = optionRows,
                        sheetOptions = centerPlay || narrow,
                        controller = controller,
                        onToggleDrawer = onToggleDrawer,
                    )
                },
                modifier = Modifier.align(Alignment.TopStart),
            )
            // why: on touch or compact widths the bottom bar drops transport buttons, so play/prev/next and +/-10s sit centered over the video
            if ((centerPlay || narrow) && !failed && !n.loading && !es.buffering && drawerTab == null) {
                HudCenterTransport(es.playing, c.live, narrow, controller, Modifier.matchParentSize())
            }
            if (overlayDrawerAvailable && !failed) {
                HudOverlayPanel(
                    drawerTab = drawerTab,
                    maxWidth = maxWidth,
                    maxHeight = maxHeight,
                    n = n,
                    es = es,
                    c = c,
                    chapters = chapters,
                    translations = translations,
                    optionRows = optionRows,
                    subtitleAppearance = subtitleAppearance,
                    subtitleDelayRange = subtitleDelayRange,
                    queue = queue,
                    onSelectTab = onOpenDrawer,
                    onClose = onCloseDrawer,
                    onOpenTranslate = { setMenu(Menu.Translate) },
                    onSelectSubtitle = controller::selectSubtitle,
                    onSubtitleScale = controller::setSubtitleScale,
                    onSubtitleBgAlpha = controller::setSubtitleBackgroundAlpha,
                    onSubtitleDelay = controller::setSubtitleDelay,
                    onSeek = { ms ->
                        if (chapterAt(ms, chapters) != chapterAt(es.positionMillis, chapters)) onChapterSeek()
                        controller.seekTo(ms)
                    },
                )
            }
            if (!failed) {
                val panelIndicatorOpen = if (overlayDrawerAvailable) drawerTab != null else panelOpen
                val handlePanel = {
                    if (overlayDrawerAvailable) {
                        val available = availableDrawerTabs(c.subtitlesMenu, chapters.isNotEmpty())
                        onToggleDrawer(resolveDrawerTab(lastDrawerTab, available))
                    } else {
                        onPanel()
                    }
                }
                val fitText = stringResource(PlayerRes.string.player_aspect_fit)
                val cropText = stringResource(PlayerRes.string.player_aspect_crop)
                val stretchText = stringResource(PlayerRes.string.player_aspect_stretch)
                HudBottomBar(
                    n = n,
                    es = es,
                    c = c,
                    chapters = chapters,
                    segmentColors = segmentColors,
                    bookmarks = bookmarks,
                    timedBelow = timedBelow,
                    preview = preview,
                    abLoop = abLoop,
                    narrow = narrow,
                    roomy = roomy,
                    touch = centerPlay,
                    showRemainingTime = showRemainingTime,
                    onToggleRemainingTime = onToggleRemainingTime,
                    sleep = sleep,
                    sleepLabel = sleepLabel,
                    sleepDescription = sleepDescription,
                    fullscreen = fullscreen,
                    panelOpen = panelIndicatorOpen,
                    controller = controller,
                    onChapterSeek = onChapterSeek,
                    onChapters = onChapters,
                    onCycleScale = {
                        val next = controller.cycleVideoScaleMode()
                        onFeedback(
                            when (next) {
                                VideoScaleMode.FIT -> fitText
                                VideoScaleMode.CROP -> cropText
                                VideoScaleMode.STRETCH -> stretchText
                            },
                        )
                    },
                    onClearAbLoop = controller::clearAbLoop,
                    onPanel = handlePanel,
                    onPip = onPip,
                    onFullscreen = onFullscreen,
                    pickers = {
                        if (!narrow) {
                            HudPickers(
                                c = c,
                                es = es,
                                translations = translations,
                                overlayDrawerAvailable = overlayDrawerAvailable,
                                menu = menu,
                                setMenu = setMenu,
                                optionRows = optionRows,
                                sheetOptions = centerPlay || narrow,
                                controller = controller,
                                onToggleDrawer = onToggleDrawer,
                            )
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
            TranslateMenu(menu == Menu.Translate, { setMenu(null) }, translations, n.subtitleTranslation, controller::translateSubtitles)
        }
    }
}

@Composable
private fun PlayPauseBadge(playing: Boolean) {
    Surface(
        Modifier.size(64.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(if (playing) Icons.Default.PlayArrow else Icons.Default.Pause, null, Modifier.size(40.dp))
        }
    }
}

@Composable
private fun SeekBadge(deltaMs: Long, modifier: Modifier) {
    val seconds = (kotlin.math.abs(deltaMs) / 1000).toInt()
    Surface(
        modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        tonalElevation = 3.dp,
    ) {
        Row(
            Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (deltaMs < 0) Icon(Icons.Default.FastRewind, null)
            Text(stringResource(if (deltaMs < 0) PlayerRes.string.player_seek_back else PlayerRes.string.player_seek_forward, seconds), style = MaterialTheme.typography.labelLarge)
            if (deltaMs > 0) Icon(Icons.Default.FastForward, null)
        }
    }
}

@Composable
private fun LevelBar(level: Float, icon: ImageVector, label: String, modifier: Modifier) {
    Surface(
        modifier.semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(level, 0f..1f)
        },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp,
    ) {
        Column(
            Modifier.padding(Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Box(Modifier.width(6.dp).height(120.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f))) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(level).background(MaterialTheme.colorScheme.primary))
            }
            Icon(icon, null)
        }
    }
}

// why: a panel plays an entry through the screen's scope, as opening it expands the player and the panel may leave
private fun PlayerViewModel.queueOf(entries: List<QueueEntry>, scope: CoroutineScope, open: (PlayItem) -> Unit) = PlayerQueue(entries, { e -> scope.launch { playFromQueue(e.id)?.let(open) } }, ::clearPlayed, ::clearQueue, ::moveInQueue, ::removeFromQueue, ::restoreToQueue)

@Composable
private fun CompositionLocalWhite(content: @Composable () -> Unit) = androidx.compose.runtime.CompositionLocalProvider(
    androidx.compose.material3.LocalContentColor provides Color.White,
    content = content,
)

private fun shortError(s: String) = s.lineSequence().first().trim().take(160)

@Composable
private fun AudioOnlyCover(n: NowPlaying, modifier: Modifier) {
    Box(modifier) {
        val cover = rememberBranded(n.item).thumbnail?.let { sourceImageModel(LocalPlatformContext.current, it, n.item.source) }
        AsyncImage(cover, null, Modifier.matchParentSize().mediaCorrection(), contentScale = ContentScale.Fit, alpha = 0.6f)
        AudioOnlyBadge(Modifier.align(Alignment.TopCenter).padding(top = 64.dp))
    }
}
