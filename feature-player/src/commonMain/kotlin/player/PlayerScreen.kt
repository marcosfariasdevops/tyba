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
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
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
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.bookmarks_add
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.bookmarks_add_at
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.bookmarks_saved
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ask_skip
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_aspect_crop
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_aspect_fit
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_aspect_ratio
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_brightness
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_group_picture
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_group_playback
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_group_sound
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_next_failed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_pip
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_previous_failed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_retry
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_screenshot
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_screenshot_failed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_screenshot_saved
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_seek_back
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_seek_forward
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_skipped
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_timer
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_stats
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitles_translated
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_theater
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ControlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerCommand
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SeekPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.controlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.showsAudioPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.waitsForMedia
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AudioOnlyBadge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookmarkNoteDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAppLocale
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalKeymap
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneAnchors
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chapterAt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.displayLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneDirective
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.sharedui.core.segmentLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.pickers_auto
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_skip
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_together
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** The frames for which the comments' card claims the focus once their sheet has closed, and the player once its page has changed. */
private const val FOCUS_FRAMES = 4

/**
 * The expanded player (docs/player.md): the video with its controls, the page under it and the side panel, or the audio page. App draws it outside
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
    val kept = keptLanguagesFor(keptStored, LocalAppLocale.current.toLanguageTag())
    SideEffect { viewModel.show(np) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, platform, owner) {
        // why: off the screen nothing is drawn, and the item shown does not follow what plays
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.keepCovers(engine.state, platform.screenshots) }
    }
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
    val directive = paneDirective(window)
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
    if (!panelHidden && s.drawerTab?.isList == true) {
        SideEffect { s.closeList() }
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
    // why: an item that loads keeps the page of the one before it, so an album does not blink between the two pages and a video podcast keeps its surface
    val lastPage = remember(player) { AudioPageNow() }
    val audioPage = np?.let { showsAudioPage(it, es, lastPage.shown) } == true && !fullscreen
    SideEffect { if (np != null && !fullscreen) lastPage.shown = audioPage }
    val queueSheet = rememberQueueSheetState()
    val focus = remember { FocusRequester() }
    val playing = es.playing
    val comments = commentsUi(np, state.comments, settings.commentsMode, settings.commentOrder, viewModel::setCommentOrder)
    // why: the item can change under the sheet, and one with no comments has only the panel to show there
    val commentsInSheet = sheetComments && (comments.below != null || comments.belowPending)
    val commentsOpen = sheetOpen && commentsInSheet && !audioPage
    // why: once the panel took the comments' place it stays, or the next item with comments would push it out again
    val commentsGone = sheetOpen && !audioPage && sheetComments && comments.belowOff != null
    SideEffect(commentsGone) { if (commentsGone) sheetComments = false }
    val cardFocus = remember { FocusRequester() }
    var focusInPage by remember { mutableStateOf(false) }
    var commentsWereOpen by remember { mutableStateOf(false) }
    // why: Material gives the focus to a sheet that comes up and then to the page's first control, not to the card that opened the comments
    LaunchedEffect(commentsOpen) {
        val left = commentsWereOpen && !commentsOpen
        commentsWereOpen = commentsOpen
        // why: the panel button keeps the focus as it swaps the comments for the panel
        if (!left || !(sheetComments || commentsGone)) return@LaunchedEffect
        val closed = !panelOpen && !panelHidden && !multiPane
        // why: Material gives the focus to the page's first control a frame or two after the sheet goes, so the card asks again until that is over
        repeat(FOCUS_FRAMES) {
            withFrameNanos {}
            // why: a sheet that is only hidden, or whose item has no comments, leaves the focus to the control that has it
            val placed = if (closed) !sheetComments || cardFocus.requestFocus() else focusInPage
            // why: where there is no card, it takes none or the focus went with the sheet, the player's keys still work
            if (!placed) focus.requestFocus()
        }
    }
    SideEffect { viewModel.readCaptions(np?.takeIf { audioPage }) }
    val captions by viewModel.captions.collectAsStateWithLifecycle()
    LoadTimedComments(comments.track, es.positionMillis)
    val bookmarkItem = np?.item
    val bookmarks = state.bookmarks
    // why: docs/player.md, during a session its own autoplay rules, and its queue has the switch
    val inSession = together.session != null
    val queue = remember(viewModel, state.queue, settings.autoplay, inSession) {
        viewModel.queueOf(state.queue, AutoplaySwitch(settings.autoplay, viewModel::setAutoplay).takeUnless { inSession }, scope, player::open)
    }
    val marks = remember(viewModel, s, bookmarks) { PlayerBookmarks(bookmarks, s::addBookmark, viewModel::setBookmarkNote, viewModel::deleteBookmark) }
    val done = remember(viewModel, state.entryProgress, state.partProgress) { PartsDone(state.entryProgress, state.partProgress, viewModel::markPartHeard) }
    val channel = PlayerChannel(state.subscriptions, state.channelTargets, state.subscribing, state.groups, viewModel::showSubscribe, viewModel::subscribe, viewModel::unsubscribe)

    val translated = stringResource(PlayerRes.string.player_subtitles_translated, "%s")
    SideEffect { controller.translatedLabel = { translated.replace("%s", displayLanguage(it)) } }
    DisposableEffect(Unit) {
        focus.requestFocus()
        onDispose {}
    }
    // why: the audio and the video page take each other's place with the control that had the focus, and with no focus the keys would reach nothing.
    // A menu of the page that left holds the window's focus for a frame or two more, so the player asks again until that is over
    LaunchedEffect(audioPage) {
        if (audioPage) s.leaveVideo()
        repeat(FOCUS_FRAMES) {
            withFrameNanos {}
            focus.requestFocus()
        }
    }
    DisposableEffect(playing, s.translating, s.drawerTab, s.controlsFocused) {
        s.syncAutoHide(playing)
        onDispose {}
    }
    DisposableEffect(bookmarkItem) {
        onDispose { s.endHoldSpeed() }
    }
    LaunchedEffect(s) { s.snacks.collect { scope.launch { snackbar.show(it) } } }

    var focusInPanel by remember { mutableStateOf(false) }
    // why: the control that had the focus goes with its panel, and without one the player's keys would reach nothing
    SideEffect(s.drawerTab) { if (s.drawerTab == null && focusInPanel) focus.requestFocus() }
    val keys = modifier
        .onFocusChanged { focusInPage = it.hasFocus }
        .focusRequester(focus)
        .focusable()
        .onPreviewKeyEvent { e ->
            s.poke()
            if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                if (s.drawerTab != null) {
                    s.closeDrawer()
                } else if (audioPage && !audioPanelBeside(window, directive) && queueSheet.targetValue == SheetValue.Expanded) {
                    scope.launch { queueSheet.partialExpand() }
                } else if (sheetOpen && !audioPage) {
                    togglePanel()
                } else {
                    s.collapse()
                }
                true
            } else {
                false
            }
        }
        .playerShortcuts(LocalKeymap.current, inPanel = { focusInPanel }, s::perform)

    if (inPip) {
        platform.VideoSurface(modifier.fillMaxSize())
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
            if (n != null && audioPage) {
                AudioPlayer(
                    player, remember(n, captions) { if (n.transcript.isEmpty()) n.copy(transcript = captions) else n }, es, queue,
                    remember(s, viewModel) { AudioPlayerEvents(s::collapse, s::addBookmark, s::toggleStats, viewModel::setCommentsMode, viewModel::setPanelWidth) },
                    data = AudioPanelData(comments, marks, done, channel),
                    segmentColors = state.segmentColors,
                    titleLanguages = viewModel.titleLanguages,
                    kept = kept,
                    gestures = gestures,
                    showStats = s.showStats,
                    panelWidth = settings.panelWidth,
                    titleBar = titleBar,
                    sheet = queueSheet,
                ) { PlaybackFailure(n, controller, extensions, device, ink = MaterialTheme.colorScheme.onSurface) }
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
                                        // why: Compose repeats the last move of a mouse at rest after each layout, which would keep the controls up
                                        if (e.type == PointerEventType.Move && e.changes.none { it.positionChanged() }) continue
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
                            platform.VideoSurface(Modifier.fillMaxSize())
                        }
                        levels.videoDim.takeIf { it > 0f }?.let { Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = it))) }
                        if (n != null && comments.mode == CommentsMode.OVERLAY && (comments.track != null || comments.chat != null)) {
                            CommentsOverlay(comments.track, comments.chat, es, Modifier.fillMaxSize())
                        }
                        val waits = n != null && n.error == null && waitsForMedia(n, es)
                        // why: the waiting logo bounces all over the video, so the controls are drawn over it
                        if (waits && n.arriving == null) PlayerLoading()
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
                                val controlsUp = s.controlsShown || !playing || s.drawerTab != null
                                // why: under the controls, so a panel or a menu of theirs is never behind an ad
                                if (n != null) {
                                    VideoAdOverlay(
                                        viewModel.ads,
                                        viewModel.links,
                                        VideoAdStage(
                                            allowed = fullscreen && n.error == null && !n.audioOnly,
                                            plays = playing && !n.loading && !es.buffering,
                                            controls = controlsUp,
                                            locked = s.controlsLocked,
                                            barTop = s.barTop,
                                            onSide = s.touch && window.compactHeight,
                                            panelOpen = s.drawerTab != null,
                                        ),
                                        onFocusGone = focus::requestFocus,
                                    )
                                }
                                AnimatedVisibility(
                                    controlsUp,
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
                                                translating = s.translating,
                                                onTranslating = { s.translating = it },
                                                theater = s.theater,
                                                panelOpen = panelOpen && !commentsOpen,
                                                drawerTab = s.drawerTab,
                                                lastDrawerTab = s.lastDrawerTab,
                                                timeSwapped = s.timeSwapped,
                                                onSwapTime = s::swapTime,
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
                                                        if (s.drawerTab?.isList == true) s.openDrawer(PlayerDrawerTab.CHAPTERS)
                                                    } else if (panelOpen && !commentsOpen) {
                                                        s.showTab(PanelTab.CHAPTERS)
                                                    }
                                                },
                                                bookmarks = bookmarks,
                                                onBookmark = s::addBookmark,
                                                onShoot = s::shoot,
                                                onStats = s::toggleStats,
                                                onFocusWithin = { s.controlsFocused = it },
                                                onFocusInPanel = { focusInPanel = it },
                                                onBarTop = { s.barTop = it },
                                                shortWindow = window.compactHeight,
                                                controller = controller,
                                                queue = queue,
                                                segmentColors = state.segmentColors,
                                                subtitleAppearance = settings.subtitles,
                                                onCommentsMode = viewModel::setCommentsMode,
                                                touch = s.touch,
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
                        // why: drawn over the picture and its controls, so a file still on its way never looks like a frozen frame
                        n?.arriving?.takeIf { waits }?.let { ArrivalWait(it, started = !n.loading && es.started) }
                        if (n != null) PlaybackFailure(n, controller, extensions, device, Modifier.fillMaxSize())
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

/** The wait for a file that still arrives: how far it is. */
@Composable
private fun ArrivalWait(arriving: ArrivingMedia, started: Boolean) {
    val arrival by arriving.arrival.collectAsStateWithLifecycle()
    // why: over the picture it is dark in every theme, as the controls are
    MaterialTheme(colorScheme = hudDarkColorScheme()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ArrivalStatus(arrival, started) }
    }
}

/** What went wrong with [n]: how to recover its source, or the failure itself in [ink]. */
@Composable
private fun PlaybackFailure(n: NowPlaying, controller: PlayerController, extensions: ExtensionRepository, device: DeviceState, modifier: Modifier = Modifier, ink: Color = Color.White) {
    val err = n.error ?: return
    val cause = n.errorCause
    // why: the player says what it knows about the failure in its own words
    if (cause != null && playbackProblem(cause) == null && diagnoseSourceError(cause) != SourceErrorKind.OTHER) {
        Box(modifier, contentAlignment = Alignment.Center) { SourceRecovery(cause, { controller.retry(cause) }, extensions, device) }
    } else {
        PlaybackError(err, n.item.membersOnly, n.item.url, { controller.retry(cause) }, modifier, ink, cause)
    }
}

/** Whether the page last shown was the audio one, null before the first; it is read as the next is chosen and draws nothing itself. */
private class AudioPageNow {
    var shown: Boolean? = null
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

        is PlayerSnack.EntryFailed -> {
            val text = getString(if (s.forward) PlayerRes.string.player_next_failed else PlayerRes.string.player_previous_failed)
            if (showSnackbar(text, getString(PlayerRes.string.player_retry), duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) s.retry()
        }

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
    es: EngineState,
    comments: CommentsUi,
    wide: Boolean,
    fullscreen: Boolean,
    failed: Boolean,
    translating: Boolean,
    onTranslating: (Boolean) -> Unit,
    theater: Boolean,
    panelOpen: Boolean,
    drawerTab: PlayerDrawerTab?,
    lastDrawerTab: PlayerDrawerTab,
    timeSwapped: Boolean,
    onSwapTime: () -> Unit,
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
    onFocusInPanel: (Boolean) -> Unit,
    /** How far over the video's edge the control bar reaches. */
    onBarTop: (Dp) -> Unit,
    /** The window, not the video, is as low as a phone on its side. */
    shortWindow: Boolean,
    controller: PlayerController,
    queue: PlayerQueue,
    segmentColors: Map<SegmentCategory, Long>,
    subtitleAppearance: SubtitleAppearance,
    onCommentsMode: (CommentsMode) -> Unit,
    touch: Boolean,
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
    val timedBelow = rememberTimedBelow(comments)
    val sleep by controller.sleepTimer.state.collectAsStateWithLifecycle()
    val audiobook = n.item.type == ContentType.AUDIOBOOK
    val sleepLabel = sleepTimerLabel(sleep, audiobook)
    val sleepDescription = stringResource(PlayerRes.string.player_sleep_timer)
    // why: the chapters and the queue have the side panel outside fullscreen and theater
    val lists = fullscreen || theater
    val seek = { ms: Long ->
        if (chapterAt(ms, chapters) != chapterAt(es.positionMillis, chapters)) onChapterSeek()
        controller.seekTo(ms)
    }
    val nav = LocalShell.current.nav
    CompositionLocalWhite {
        BoxWithConstraints(Modifier.fillMaxSize().semantics { isTraversalGroup = true }.onFocusChanged { onFocusWithin(it.hasFocus) }) {
            // why: docs/player.md, the video's own width class: a compact one is a phone's upright video, with its controls over the picture
            val videoClass = paneSizeClass(maxWidth)
            val narrow = !videoClass.atLeastMedium
            val roomy = videoClass.atLeastExpanded
            val sideways = !narrow && touch && shortWindow
            val inset = if (fullscreen && !sideways) HUD_INSET_FULLSCREEN else HUD_INSET
            val density = LocalDensity.current
            var barHeight by remember { mutableStateOf(HUD_BAR) }
            val optionGroups = videoOptions(
                n, es, c, controller, comments, onCommentsMode,
                // why: these have no button in a phone's controls
                speed = narrow, onPip = onPip.takeIf { (narrow || sideways) && !n.audioOnly },
                theater = theater, onTheater = onTheater.takeIf { wide && !fullscreen },
                onBookmark = onBookmark, onShoot = onShoot, onStats = onStats, sleepLabel = sleepLabel,
            )
            val panels = HudPanels(
                tracks = TrackLists(
                    c,
                    es.selectedSubtitle,
                    // why: before a pick the source's original audio plays, so it is the one shown as chosen
                    audio = n.audioLanguage ?: c.audio.firstOrNull { it.original }?.id,
                    onSubtitle = controller::selectSubtitle,
                    onAiSubtitles = controller::translateSubtitlesWithAi,
                    onAudio = { controller.perform(PlayerCommand.SetAudio(it)) },
                    onTranslate = { onTranslating(true) }.takeIf { c.translations.isNotEmpty() },
                    onLanguages = {
                        onCloseDrawer()
                        if (fullscreen) onFullscreen()
                        nav.openSettings(SettingsSection.TITLES)
                        // why: a channel's viewer is over every page, so Settings would open behind it
                        player.viewing = null
                        player.expanded = false
                    },
                ),
                subtitles = SubtitleStyle(subtitleAppearance, es.subtitleDelayMillis, player.platform.engine.subtitleDelayRange, controller::setSubtitleScale, controller::setSubtitleBackgroundAlpha, controller::setSubtitleDelay),
                speed = es.speed,
                onSpeed = controller::setSpeed,
                options = optionGroups,
                chapters = if (lists && chapters.isNotEmpty()) ({ m -> ChapterList(chapters, rememberThumbnailCandidates(n.item), n.item.source, n.item.type, es.positionMillis, es.durationMillis, onSeek = seek, m) }) else null,
                queue = { m -> QueuePanel(queue, LocalPlayerActions.current.menu, m, playing = n) },
            )
            val pickers = @Composable { HudPickers(c, es.selectedSubtitle, drawerTab, apart = narrow, onToggleDrawer) }
            val listOpen = if (lists) drawerTab?.isList == true else panelOpen
            val togglePanel = { if (lists) onToggleDrawer(lastDrawerTab.takeIf { it != PlayerDrawerTab.CHAPTERS || chapters.isNotEmpty() } ?: PlayerDrawerTab.QUEUE) else onPanel() }
            val scales = VideoScaleMode.entries.associateWith { scaleModeLabel(it) }
            HudTopChrome(
                n, c.videoScaleMode, fullscreen, narrow, sideways, actions = !sideways && maxWidth >= TITLE_AND_ACTIONS, failed, showLock,
                panelOpen = listOpen,
                on = HudTopActions(onCollapse, onLock, onCycleScale = { onFeedback(scales.getValue(controller.cycleVideoScaleMode())) }, onPip, togglePanel),
                pickers = pickers,
                modifier = Modifier.align(Alignment.TopStart),
            )
            // why: a phone's bar has no room for the transport, so it stands over the picture, where the thumbs are
            val busy = waitsForMedia(n, es)
            if ((narrow || sideways) && !failed && !busy && drawerTab == null) {
                if (narrow) HudCenterTransport(es.playing, c.live, controller, Modifier.matchParentSize()) else HudJoinedTransport(es.playing, !c.live, hudGround(), controller, Modifier.align(Alignment.Center).testTag("player-hud-center-transport"))
            }
            if (!failed) {
                val marks = HudMarks(chapters, segmentColors, bookmarks, timedBelow, preview, abLoop)
                val timer = HudTimer(sleep, sleepLabel, sleepDescription)
                val actions = HudBarActions(onSwapTime, onChapterSeek, onChapters, togglePanel, onFullscreen)
                if (narrow) {
                    HudUprightBar(n, es, c, marks, timer, timeSwapped, fullscreen, listOpen, controller, actions, Modifier.align(Alignment.BottomCenter).onSizeChanged { onBarTop(with(density) { it.height.toDp() }) })
                } else {
                    val measured = Modifier.align(Alignment.BottomCenter).onSizeChanged {
                        // why: this bar floats, with its own space around it
                        barHeight = with(density) { it.height.toDp() } - inset * 2
                        onBarTop(barHeight + inset)
                    }
                    HudBar(n, es, c, marks, timer, timeSwapped, sideways, transport = !sideways || busy, roomy, touch, fullscreen, controller, actions, pickers, measured)
                }
            }
            HudPanel(drawerTab, panels, sheet = narrow, maxWidth, maxHeight, inset, barHeight, onOpenDrawer, onCloseDrawer, Modifier.onFocusChanged { onFocusInPanel(it.hasFocus) })
            TranslateMenu(translating, { onTranslating(false) }, c.translations, n.subtitleTranslation, controller::translateSubtitles)
        }
    }
}

/** The least width where the top row holds the title, the item's actions and the window's tools. */
private val TITLE_AND_ACTIONS = 760.dp

/** The video's options by what they change (docs/player.md). A null action has no row here: another control has it, or the window cannot do it. */
@Composable
private fun videoOptions(
    n: NowPlaying,
    es: EngineState,
    c: ControlState,
    controller: PlayerController,
    comments: CommentsUi,
    onCommentsMode: (CommentsMode) -> Unit,
    speed: Boolean,
    onPip: (() -> Unit)?,
    theater: Boolean,
    onTheater: (() -> Unit)?,
    onBookmark: () -> Unit,
    onShoot: () -> Unit,
    onStats: () -> Unit,
    sleepLabel: String,
): PlayerOptionGroups {
    val abLoop by controller.abLoop.collectAsStateWithLifecycle()
    val rows = controller.options.collectAsStateWithLifecycle().value.orEmpty().associateBy { it.id }
    val audiobook = n.item.type == ContentType.AUDIOBOOK
    val menu = @Composable { id: OptionId, value: String -> (rows[id] as? OptionRow.Menu)?.let { choicesOption(it, audiobook, controller, value) } }
    val switch = @Composable { id: OptionId -> (rows[id] as? OptionRow.Toggle)?.let { toggleOption(it, controller) } }
    val tile = @Composable { id: OptionId -> switch(id)?.let { OptionTile(it.icon, it.label, it.on, it.flip) } }
    val watch = LocalPlayerActions.current.together().start(n.item, position = { controller.engine.state.value.positionMillis }).takeUnless { c.live }
    return PlayerOptionGroups(
        tiles = listOfNotNull(
            if (c.live) null else OptionTile(Icons.Default.Flag, stringResource(PlayerRes.string.bookmarks_add), run = onBookmark),
            if (n.audioOnly) null else OptionTile(Icons.Default.PhotoCamera, stringResource(PlayerRes.string.player_screenshot), run = onShoot),
            tile(OptionId.AUDIO_ONLY),
            tile(OptionId.LOOP),
        ),
        groups = listOf(
            OptionGroup(
                stringResource(PlayerRes.string.player_group_picture),
                listOfNotNull(
                    menu(OptionId.QUALITY, c.qualityHeight?.let { "${it}p" } ?: stringResource(CoreRes.string.pickers_auto)),
                    if (n.audioOnly) null else scaleOption(c, controller),
                    if (comments.available) commentsOption(comments.mode, onCommentsMode) else null,
                    onTheater?.let { OptRow.Toggle(Icons.Default.Crop169, stringResource(PlayerRes.string.player_theater), theater, it) },
                    onPip?.let { OptRow.Act(Icons.Default.PictureInPictureAlt, stringResource(PlayerRes.string.player_pip), it) },
                ),
            ),
            OptionGroup(stringResource(PlayerRes.string.player_group_sound), listOfNotNull(volumeBoostOption(c, controller), switch(OptionId.NORMALIZE_VOLUME), switch(OptionId.SKIP_SILENCE))),
            OptionGroup(
                stringResource(PlayerRes.string.player_group_playback),
                listOfNotNull(
                    if (speed) (rows[OptionId.SPEED] as? OptionRow.Menu)?.let { speedOption(it, c, es, controller) } else null,
                    menu(OptionId.SLEEP_TIMER, sleepLabel),
                    if (c.live) null else abLoopOption(abLoop, es, controller),
                    OptRow.Act(Icons.Default.Info, stringResource(PlayerRes.string.player_stats), onStats),
                    watch?.let { OptRow.Act(Icons.Default.Group, stringResource(CoreRes.string.watch_together), it) },
                ),
            ),
        ),
    )
}

@Composable
private fun scaleOption(c: ControlState, controller: PlayerController): OptRow.Sub = OptRow.Sub(
    Icons.Default.AspectRatio,
    stringResource(PlayerRes.string.player_aspect_ratio),
    scaleModeLabel(c.videoScaleMode),
    VideoScaleMode.entries.map { mode -> OptRow.Choice(scaleModeLabel(mode), c.videoScaleMode == mode) { controller.setVideoScaleMode(mode) } },
)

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
private fun PlayerViewModel.queueOf(entries: List<QueueEntry>, autoplay: AutoplaySwitch?, scope: CoroutineScope, open: (PlayItem) -> Unit) = PlayerQueue(entries, { e -> scope.launch { playFromQueue(e.id)?.let(open) } }, ::clearPlayed, ::clearQueue, ::moveInQueue, ::removeFromQueue, ::restoreToQueue, ::shuffleUpNext, ::orderUpNext, autoplay)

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
