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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.bookmarks_add
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.bookmarks_add_at
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.bookmarks_saved
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_load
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
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_description_collapsed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_description_expanded
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_description_hide
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_description_show
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_no_description
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_read_by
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
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_through
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_views
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume_boost
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume_boost_value
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelLabel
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookmarkNoteDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkedText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalKeymap
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneAnchors
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguageActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguageChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowTitleBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chapterAt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.compactCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.displayLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.nowPlayingEntryLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTitleLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.segmentLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.ChannelListScreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_subscribe
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_unsubscribe
import io.gitlab.marcosfariasdev.tyba.uicore.resources.pickers_auto
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_skip
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsubscribe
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
    var lastMultiPane by remember { mutableStateOf(multiPane) }
    // why: hide the supporting pane synchronously on the frame a two-pane window shrinks to one pane so SupportingPaneScaffold never mounts and disposes a transient levitated Popup before navigateBack runs
    val collapsingToSinglePane = lastMultiPane && !multiPane
    val sheetOpen = !multiPane && panelOpen && !panelHidden && !collapsingToSinglePane
    if (!panelHidden && s.drawerTab != null) {
        SideEffect { s.closeDrawer() }
    }
    LaunchedEffect(multiPane) {
        if (!multiPane && panelOpen) {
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
    val focus = remember { FocusRequester() }
    val playing = es.playing
    val comments = commentsUi(np, state.comments, settings.commentsMode, settings.commentOrder, viewModel::setCommentOrder)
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
    val togetherNow = rememberUpdatedState(together)
    val actionsHost = remember(player, viewModel) { PlayerActionsHost(player::open, { player.controller.engine.state.value.positionMillis }, { togetherNow.value }, scope, notices, viewModel.menu, viewModel.links, viewModel::playerContext, { votes.value }, { upNext.value }) }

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
                                                panelOpen = panelOpen,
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
                                                onPanel = ::togglePanel,
                                                onChapterSeek = {
                                                    // why: only switch tabs when the drawer or panel is already open; never pop it open during scrubbing
                                                    if (panelHidden) {
                                                        if (s.drawerTab != null) s.openDrawer(PlayerDrawerTab.CHAPTERS)
                                                    } else if (panelOpen) {
                                                        s.showChapters()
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
                                                        s.showChapters()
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
                                            if (n != null) {
                                                VideoDetails(
                                                    n, comments, channel, seekFromPage, controller::useCommentChapters, controller::clearCommentChapters, page,
                                                    Modifier.widthIn(max = Sizes.playerColumnMax).fillMaxWidth().then(if (framed) Modifier else Modifier.padding(Spacing.md)),
                                                    titleLanguages = viewModel.titleLanguages,
                                                    kept = kept,
                                                )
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
                                    if (n != null) SidePanel(player, n, comments, es.positionMillis, es.durationMillis, controller::seekTo, marks, queue, done, Modifier.fillMaxSize(), panelThumbnail(maxWidth), requestedTab = s.requestedTab, onTabShown = s::tabShown)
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
            val showVolume = barClass.atLeastMedium
            val volumeSlider = barClass.atLeastExpanded
            val showQuickSkips = barClass.atLeastExpanded
            val showAspectButton = barClass.atLeastExpanded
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
                if (!c.live) add(OptRow.Act(Icons.Default.Flag, stringResource(PlayerRes.string.bookmarks_add), onBookmark))
                if (!n.audioOnly) add(OptRow.Act(Icons.Default.PhotoCamera, stringResource(PlayerRes.string.player_screenshot), onShoot))
                add(OptRow.Act(Icons.Default.Info, stringResource(PlayerRes.string.player_stats), onStats))
                watchStart?.takeUnless { c.live }?.let { add(OptRow.Act(Icons.Default.Group, watchLabel, it)) }
            }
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
                HudCenterTransport(es.playing, c.live, controller, Modifier.align(Alignment.Center))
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
                    showVolume = showVolume,
                    volumeSlider = volumeSlider,
                    showQuickSkips = showQuickSkips,
                    showAspectButton = showAspectButton,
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

/** The channel picture for the player page: the detail's own creator, else the subscription's saved one (a feed item carries neither). */
fun playerCreatorAvatar(n: io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying, subs: List<io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription>): String? = n.detail?.item?.creator?.avatar
    ?: subs.firstOrNull { it.source == n.item.source && it.creatorId == n.item.creatorId }?.avatar

/**
 * Under the video: the title, the channel with views, date and category and, at the row's end, the arrow that shows the description under
 * it (docs/player.md), the actions, then the comments, the only content below (#448). The description starts collapsed while the item has comments below, open when it has
 * none (the source offers none or a switch turned them off). With comment autoload off a "Load comments" button holds their place.
 * Comments sit in the page's own scroll ([page]), which loads their pages.
 */
@Composable
fun VideoDetails(
    n: NowPlaying,
    comments: CommentsUi,
    channel: PlayerChannel,
    onSeek: (Long) -> Unit,
    onUseChapters: (String, String, List<Chapter>) -> Unit,
    onStopChapters: () -> Unit,
    page: ScrollState,
    modifier: Modifier = Modifier,
    titleLanguages: TitleLanguageActions? = null,
    kept: List<String> = emptyList(),
) {
    val subs = channel.subscriptions.orEmpty()
    val host = LocalPlayerActions.current
    val below = comments.below
    // why: the user's pick wins; until then the description opens by itself only once the item is known to have no comments below
    var picked by remember(n.item) { mutableStateOf<Boolean?>(null) }
    val expanded = picked ?: (comments.belowOff != null)
    val reduce = reduceMotion()
    // why: a multi-channel item opens the channel list instead of jumping to the primary (docs/library.md)
    var channelsDialog by remember(n.item) { mutableStateOf<List<ChannelTarget>?>(null) }
    var confirmUnsub by remember(n.item) { mutableStateOf(false) }
    val d = n.detail
    val titleLanguage = rememberTitleLanguage(titleLanguages, n.item.source, n.item.itemId, d?.item, d, kept)
    Column(modifier.padding(top = Spacing.md)) {
        Column(Modifier.padding(top = Spacing.xs)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    titleLanguage.text?.title ?: rememberBranded(n.item).title,
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                if (titleLanguage.visible) TitleLanguageChip(titleLanguage, Modifier.padding(start = Spacing.sm))
            }
            partLabel(n)?.let { Text("$it · ${n.part?.title.orEmpty()}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                ?: nowPlayingEntryLine(n)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            n.relay?.let { Text(stringResource(PlayerRes.string.player_through, it.deviceName), Modifier.testTag("player-through"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        val toggle: @Composable () -> Unit = {
            val state = stringResource(if (expanded) PlayerRes.string.player_description_expanded else PlayerRes.string.player_description_collapsed)
            val label = stringResource(if (expanded) PlayerRes.string.player_description_hide else PlayerRes.string.player_description_show)
            Tip(label) {
                IconButton({ picked = !expanded }, Modifier.testTag("details-expand").semantics { stateDescription = state }) {
                    Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, label)
                }
            }
        }
        // why: docs/ui.md, views, date and category sit under the channel's name; docs/player.md, the description's arrow ends the channel row
        val hasFacts = d?.views != null || d?.item?.publishedAtMillis != null || d?.category != null
        val targets = channel.targets
        val primary = targets.singleOrNull()
        // why: while the flow has not emitted the control is hidden, so an already-followed channel never flashes Subscribe
        val isSubscribed = if (primary == null) false else channel.subscriptions?.any { it.source == primary.source && it.creatorId == primary.creator.id }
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
                leadingContent = { Avatar(name, playerCreatorAvatar(n, subs), Sizes.avatar, source = n.item.source) },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (targets.size > 1) {
                            FilledTonalButton({ channelsDialog = targets }) { Text(stringResource(CoreRes.string.channel_subscribe)) }
                        } else if (primary != null && isSubscribed != null) {
                            if (isSubscribed == true) {
                                OutlinedButton({ confirmUnsub = true }) { Text(stringResource(CoreRes.string.channel_unsubscribe)) }
                            } else {
                                FilledTonalButton({ channel.onSubscribing(primary) }) { Text(stringResource(CoreRes.string.channel_subscribe)) }
                            }
                        }
                        toggle()
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.testTag("details-channel").clip(MaterialTheme.shapes.large).let { m -> if (openChannel == null) m else m.clickable(onClickLabel = stringResource(CoreRes.string.channel_open), role = Role.Button, onClick = openChannel) },
            )
        } else {
            Row(Modifier.fillMaxWidth().testTag("details-channel"), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (hasFacts) DetailsFacts(d.views, d.item.publishedAtMillis, d.category, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.padding(vertical = Spacing.sm))
                }
                toggle()
            }
        }
        channel.subscribing?.let { t -> SubscribeDialog(channel.groups, t.source, t.creator, onDismiss = { channel.onSubscribing(null) }) { ids, names -> channel.onSubscribe(t, ids, names) } }
        if (confirmUnsub) {
            primary?.let { one ->
                ConfirmDialog(
                    title = stringResource(CoreRes.string.subs_unsub_title),
                    text = stringResource(CoreRes.string.subs_unsub_body, one.creator.name),
                    confirmLabel = stringResource(CoreRes.string.subs_unsubscribe),
                    destructive = true,
                    onConfirm = { channel.onUnsubscribe(one) },
                    onDismiss = { confirmUnsub = false },
                )
            }
        }
        channelsDialog?.let { ChannelListScreen(it, onDismiss = { channelsDialog = null }) }
        // why: docs/library.md, who reads an audiobook sits next to its author
        n.narrators.takeIf { it.isNotEmpty() }?.let { names ->
            Text(
                stringResource(PlayerRes.string.player_read_by, names.joinToString(", ")),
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
                val translated = titleLanguage.text?.description?.let { withoutChapterLines(it, d?.chapters.orEmpty()) }?.takeIf { it.isNotBlank() }
                val text = translated ?: d?.let { withoutChapterLines(it.description.orEmpty(), it.chapters) }?.takeIf { it.isNotBlank() }
                when {
                    text != null -> LinkedText(text, LinkContext(n.item.source, n.item.sourceId), host.links, host.menu, host.open, Modifier.padding(Spacing.md), current = n.item, onSeek = onSeek)
                    d == null && n.error == null -> DetailsLoading()
                    else -> Text(stringResource(PlayerRes.string.player_no_description), Modifier.padding(Spacing.md), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        PlayerActions(n, compact = false, Modifier.padding(vertical = Spacing.sm))
        // why: docs/player.md, the comments' place shows from the start with a loading indicator, and goes only once the item is known to have none below
        if (below != null || comments.belowPending) {
            Text(stringResource(PlayerRes.string.player_comments), Modifier.padding(top = Spacing.md).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Surface(Modifier.fillMaxWidth().padding(top = Spacing.sm).testTag("details-comments"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                if (below != null) {
                    val end by below.end.collectAsStateWithLifecycle()
                    val loaded by below.loaded.collectAsStateWithLifecycle()
                    if (loaded == 0 && end == ListEnd.BUTTON) {
                        Box(Modifier.fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center) {
                            FilledTonalButton(below::loadMore, Modifier.testTag("comments-load")) { Text(stringResource(PlayerRes.string.comments_load)) }
                        }
                    } else {
                        CommentsBelow(
                            below, n.item, onSeek, page, remember(host) { CommentLinks(host.links, host.menu, host.open) }, Modifier.padding(vertical = Spacing.sm), order = comments.order, onOrder = comments.onOrder, offered = comments.offered,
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

/** Views, date and category under the channel's name (docs/ui.md); the category has its icon before it. Nothing when all three are missing. */
@Composable
fun DetailsFacts(views: Long?, publishedAtMillis: Long?, category: String?, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val lead = listOfNotNull(
        views?.let { stringResource(PlayerRes.string.player_views, compactCount(it)) },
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
        val cover = rememberBranded(n.item).thumbnail?.let { sourceImageModel(LocalPlatformContext.current, it, n.item.source) }
        AsyncImage(cover, null, Modifier.matchParentSize().mediaCorrection(), contentScale = ContentScale.Fit, alpha = 0.6f)
        AudioOnlyBadge(Modifier.align(Alignment.TopCenter).padding(top = 64.dp))
    }
}
