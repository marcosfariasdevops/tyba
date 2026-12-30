package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_controls
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_next
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_previous
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_zoom_in
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_zoom_out
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPiece
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ControlsAutoHide
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaViewing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RoundAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaDark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_pause
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_play
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.TimeSource

private const val PICTURE_MILLIS = 5_000L
private const val AHEAD = 5
private const val FRUITLESS_PAGES = 3
private val HEADER = 64.dp
private val SIDE = 128.dp

/** The pictures and videos that [PlayerUi.viewing] names one after the other, over the whole app (docs/ui.md); nothing while there is none. */
@Composable
fun MediaViewer(player: PlayerUi) {
    val viewing = player.viewing ?: return
    // why: a picture is judged against black, whatever the app's theme is
    val colors = MaterialTheme.colorScheme.takeIf { it.background.luminance() < 0.5f } ?: TybaDark
    DisposableEffect(viewing.ads) {
        viewing.ads?.covers = true
        onDispose { viewing.ads?.covers = false }
    }
    key(viewing) { MaterialTheme(colorScheme = colors) { MediaViewerScreen(player, viewing) } }
}

/** What of [posts] the viewer stops at. */
@Composable
private fun rememberStops(posts: List<MediaPost>?, viewing: MediaViewing): List<MediaStop> {
    val gate = LocalContentGate.current
    val search = remember(viewing) { viewing.search.takeIf { it.isNotBlank() }?.let { ChannelSearch(it) {} } }
    return remember(posts, gate) {
        shownPosts(posts.orEmpty(), viewing.source, viewing.creator?.id, gate, search).flatMap { post ->
            val pieces = post.pieces.filter(post::views)
            fun blurs(piece: MediaPiece) = gate.visibility(viewing.source, piece.contentRating, post.by(viewing.creator?.id)) == ContentVisibility.BLUR
            // why: the text is that of the whole post, as on the page
            val masked = post.pieces.any(::blurs)
            pieces.mapIndexed { i, piece ->
                MediaStop(post, piece, i + 1, pieces.size, viewing.source, blurs(piece), masked)
            }
        }
    }
}

@Composable
private fun rememberTail(viewing: MediaViewing, state: MediaState, pager: PagerState, stops: Int): MediaTail {
    val end by viewing.list.end.collectAsStateWithLifecycle()
    val more by viewing.list.more.collectAsStateWithLifecycle()
    var fruitless by remember { mutableIntStateOf(0) }
    var before by remember { mutableIntStateOf(stops) }
    val loaded = state.posts?.size ?: 0
    SideEffect(loaded) {
        fruitless = if (stops > before) 0 else fruitless + 1
        before = stops
    }
    // why: a channel of files, or a search that finds little, would be read to its end for a picture that may not be there
    val asks = viewing.search.isNotBlank() || fruitless > FRUITLESS_PAGES
    val near = pager.currentPage >= stops - AHEAD
    SideEffect(near, end, loaded, asks) { if (near && !asks) viewing.list.nearEnd() }
    return when {
        state.loading -> MediaTail.LOADING
        state.error != null -> MediaTail.FAILED
        !more -> MediaTail.END
        asks || end == ListEnd.BUTTON || end == ListEnd.BUSY -> MediaTail.MORE
        else -> MediaTail.LOADING
    }
}

@Composable
private fun MediaViewerScreen(player: PlayerUi, viewing: MediaViewing, viewModel: MediaViewerViewModel = koinViewModel()) {
    val state by viewing.list.state.collectAsStateWithLifecycle()
    val metered by viewModel.metered.collectAsStateWithLifecycle()
    val stops = rememberStops(state.posts, viewing)
    val pager = rememberPagerState(remember { stops.indexOfFirst { it.post.id == viewing.post && it.piece.id == viewing.piece }.coerceAtLeast(0) }) { stops.size + 1 }
    val tail = rememberTail(viewing, state, pager, stops.size)
    val clips = remember(player) { MediaClips(player) }
    val stop = stops.getOrNull(pager.settledPage)
    val scope = rememberCoroutineScope()
    val still = reduceMotion()
    val back = { player.viewing = null }
    fun go(page: Int) {
        if (page !in 0..stops.size) return
        scope.launch { if (still) pager.scrollToPage(page) else pager.animateScrollToPage(page) }
    }

    BackHandler(enabled = !player.expanded, onBack = back)
    SideEffect(stop?.key, stop?.blurred) {
        clips.stopAt(stop)
        if (stop != null) {
            viewing.post = stop.post.id
            viewing.piece = stop.piece.id
        }
    }

    val now by player.controller.nowPlaying.collectAsStateWithLifecycle()
    val here = now?.takeIf { np -> stop?.video?.let { clips.plays(np, it) } == true }
    val flow = remember(player) { player.controller.engine.state.map { Playback(it.playing, it.ended) }.distinctUntilChanged() }
    val playback by flow.collectAsStateWithLifecycle(Playback())
    val plays = here != null && !here.loading && playback.playing

    var slideshow by remember { mutableStateOf(false) }
    // why: the pages beside this one load ahead, and each says so once
    var ready by remember { mutableStateOf(emptySet<String>()) }
    val chrome = rememberChrome(plays || slideshow)
    Slideshow(slideshow && !player.expanded && !chrome.menuOpen, stop, stop?.key in ready, here, playback.ended, viewModel::keepAwake) { go(pager.settledPage + 1) }
    // why: a page still on its way is waited for, and anything else at the end needs the person
    SideEffect(pager.settledPage, tail) { if (stop == null && tail != MediaTail.LOADING) slideshow = false }

    val events = remember(viewing, viewModel, stops.size) { MediaViewerEvents(back, { slideshow = !slideshow }, { go(pager.currentPage + it) }, ::go, chrome::menu, viewModel.menu, viewModel::finish) }
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    // why: a button that goes away takes the focus with it, and the keys would do nothing until a click
    SideEffect(player.expanded, focused) { if (!player.expanded && !focused) focus.requestFocus() }
    val toggle = stringResource(SubscriptionsRes.string.viewer_controls)
    val zoom = chrome.zooms[stop?.key]
    val closer = stringResource(SubscriptionsRes.string.viewer_zoom_in)
    val farther = stringResource(SubscriptionsRes.string.viewer_zoom_out)
    Box(
        Modifier.fillMaxSize().background(Color.Black).testTag("media-viewer")
            .pointerInput(chrome) { chrome.watchPointer(this) }
            .onKeyEvent { e -> (viewerKey(e, events, player.controller, stop?.video, clips) || zoomKey(e, zoom)).also { if (it) chrome.touch() } }
            .onFocusChanged { focused = it.hasFocus }.focusRequester(focus).focusable()
            .semantics {
                onClick(toggle) {
                    chrome.toggle()
                    true
                }
                if (zoom != null) customActions = listOf(CustomAccessibilityAction(closer) { zoom.step(ZOOM_STEP) }, CustomAccessibilityAction(farther) { zoom.step(1 / ZOOM_STEP) })
            },
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            val compact = LocalCompactWindow.current
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = if (metered) 0 else 2, key = { stops.getOrNull(it)?.key ?: "tail/${stops.size}" }) { page ->
                val each = stops.getOrNull(page)
                // why: the pages beside it are laid out too, and are not there to read or press
                val beside = if (page == pager.currentPage) Modifier else Modifier.clearAndSetSemantics {}
                Box(Modifier.fillMaxSize().then(beside).windowInsetsPadding(WindowInsets.systemBars).padding(mediaPadding(compact, each))) {
                    if (each == null) {
                        MediaTailPage(tail, viewing, state, viewing.list::loadMore, back)
                    } else {
                        MediaPage(player, clips, each, viewing.source, here.takeIf { page == pager.settledPage }, chrome) { ready += each.key }
                    }
                }
            }
            AnimatedVisibility(chrome.shown || stop == null, Modifier.fillMaxSize(), fadeIn(), fadeOut()) {
                Chrome(player, clips, viewing, stops, stop, pager.currentPage, here != null, slideshow, compact, events, chrome)
            }
        }
    }
}

private data class Playback(val playing: Boolean = false, val ended: Boolean = false)

/** Room for the bars that stand around a picture or a video, so that nothing covers it. */
private fun mediaPadding(compact: Boolean, stop: MediaStop?): PaddingValues = when {
    stop == null -> PaddingValues(top = HEADER)
    !compact -> PaddingValues(SIDE, HEADER, SIDE, 152.dp)
    stop.piece.kind == MediaKind.PICTURE -> PaddingValues(top = HEADER, bottom = 128.dp)
    else -> PaddingValues(top = HEADER, bottom = 252.dp)
}

/** One page: a picture, or a video with its button. [here] is what plays when it is this one. */
@Composable
private fun MediaPage(player: PlayerUi, clips: MediaClips, stop: MediaStop, source: String, here: NowPlaying?, chrome: ViewerChrome, onDone: () -> Unit) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    val zoom = remember(stop.key) { MediaZoom() }
    if (stop.piece.kind == MediaKind.PICTURE && !stop.blurred) {
        DisposableEffect(zoom) {
            chrome.zooms[stop.key] = zoom
            onDispose { chrome.zooms -= stop.key }
        }
    }
    val engine by player.controller.engine.state.collectAsStateWithLifecycle()
    val drawn = here != null && !here.loading && engine.rendered
    if (here != null && !player.expanded) player.platform.VideoSurface(Modifier.fillMaxSize().testTag("viewer-video"))
    if (drawn) {
        Box(Modifier.fillMaxSize().pointerInput(chrome) { detectTapGestures { chrome.toggle() } })
    } else {
        MediaStill(stop, source, zoom, chrome::toggle, onDone)
    }
    val video = stop.video ?: return@Box
    when {
        here?.error != null -> ViewerFailed(player.controller::retry)
        here != null && (here.loading || engine.buffering) -> ViewerSpinner()
        chrome.shown || here == null || !engine.playing -> ViewerPlay(here != null && engine.playing) { clips.toggle(video) }
    }
}

@Composable
private fun ViewerPlay(playing: Boolean, onClick: () -> Unit) {
    val label = stringResource(if (playing) CoreRes.string.miniplayer_pause else CoreRes.string.miniplayer_play)
    Tip(label) {
        FilledIconButton(onClick, Modifier.size(64.dp).testTag("viewer-play"), shape = if (playing) MaterialTheme.shapes.large else CircleShape) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, label, Modifier.size(32.dp))
        }
    }
}

/** The bars around the page: whose it is, what can be done with it, what is written with it, and the ones around it. */
@Composable
private fun Chrome(player: PlayerUi, clips: MediaClips, viewing: MediaViewing, stops: List<MediaStop>, stop: MediaStop?, page: Int, plays: Boolean, slideshow: Boolean, compact: Boolean, events: MediaViewerEvents, chrome: ViewerChrome) = Box(
    Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).onFocusChanged { chrome.focused = it.hasFocus },
) {
    val gate = LocalContentGate.current
    val creator = viewing.creator ?: stop?.post?.creator
    MediaViewerHeader(creator?.let { gate.mediaChannel(viewing.source, it) }, stop, viewing, slideshow, player.platform.pageActions, events, Modifier.align(Alignment.TopCenter).background(Color.Black.copy(alpha = 0.6f)))
    if (!compact) {
        val colors = IconButtonDefaults.filledIconButtonColors(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
        val side = Modifier.padding(horizontal = Spacing.xl)
        if (page > 0) Box(side.align(Alignment.CenterStart)) { RoundAction(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(SubscriptionsRes.string.viewer_previous), { events.onTurn(-1) }, Modifier.testTag("viewer-previous"), colors = colors) }
        if (page < stops.size) Box(side.align(Alignment.CenterEnd)) { RoundAction(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(SubscriptionsRes.string.viewer_next), { events.onTurn(1) }, Modifier.testTag("viewer-next"), colors = colors) }
    }
    if (stop == null) return@Box
    val video = stop.video
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))).padding(bottom = Spacing.lg), Arrangement.spacedBy(Spacing.md)) {
        val inset = Modifier.fillMaxWidth().padding(horizontal = if (compact) Spacing.lg else SIDE)
        if (plays) ViewerProgress(player.controller, inset.padding(horizontal = if (compact) 0.dp else Spacing.xl))
        if (compact) {
            ViewerCaption(stop, inset)
            if (video != null) OpenInPlayer({ clips.toPlayer(video) }, inset)
        } else {
            Row(inset.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                ViewerCaption(stop, Modifier.weight(1f).padding(end = Spacing.lg))
                if (video != null) OpenInPlayer({ clips.toPlayer(video) })
            }
        }
        MediaStrip(stops, page, viewing.source, if (compact) 54.dp else 64.dp, events.onGo)
    }
}

/** Goes on by itself while [on]: a picture stays a while once it is [ready], a video until it ends, and one that fails is passed over. */
@Composable
private fun Slideshow(on: Boolean, stop: MediaStop?, ready: Boolean, here: NowPlaying?, ended: Boolean, keepAwake: (Boolean) -> Unit, onNext: () -> Unit) {
    val next by rememberUpdatedState(onNext)
    val awake by rememberUpdatedState(keepAwake)
    DisposableEffect(on) {
        if (on) awake(true)
        onDispose { if (on) awake(false) }
    }
    val over = here != null && !here.loading && (ended || here.error != null)
    val waits = if (stop?.video != null && here != null) over else stop != null && ready
    LaunchedEffect(on, stop?.key, waits, here != null) {
        if (!on || !waits) return@LaunchedEffect
        if (here == null || here.error != null) delay(PICTURE_MILLIS)
        next()
    }
}

/** Whether the bars are up, and when they go by themselves: while something [ControlsAutoHide] calls playing goes on, unless they are in use. */
@Stable
private class ViewerChrome {
    var focused by mutableStateOf(false)
    private var hide by mutableStateOf(ControlsAutoHide())
    var menuOpen by mutableStateOf(false)
        private set

    /** How far each picture laid out now is zoomed, by its stop. */
    val zooms = mutableStateMapOf<String, MediaZoom>()
    private val clock = TimeSource.Monotonic.markNow()

    val shown: Boolean get() = hide.shown
    private fun time() = clock.elapsedNow().inWholeMilliseconds

    fun touch() {
        hide = hide.interact(time())
    }

    fun toggle() {
        hide = if (hide.shown) hide.copy(shown = false) else hide.interact(time())
    }

    fun menu(open: Boolean) {
        menuOpen = open
    }

    suspend fun run(playing: Boolean) {
        snapshotFlow { menuOpen to focused }.collectLatest { (menu, focus) ->
            hide = hide.copy(playing = playing, menuOpen = menu, focused = focus, since = time())
            snapshotFlow { hide.hideAt }.collectLatest { at ->
                if (at == null) return@collectLatest
                delay(at - time())
                hide = hide.tick(time())
            }
        }
    }

    suspend fun watchPointer(scope: PointerInputScope) = scope.awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            // why: Compose repeats the last move of a mouse at rest after each layout, and bars that took it for a use would lay out again without end
            if (event.type == PointerEventType.Move && event.changes.none { it.pressed } && event.changes.any { it.positionChanged() }) touch()
        }
    }
}

@Composable
private fun rememberChrome(playing: Boolean): ViewerChrome {
    val chrome = remember { ViewerChrome() }
    LaunchedEffect(chrome, playing) { chrome.run(playing) }
    return chrome
}

private fun zoomKey(e: KeyEvent, zoom: MediaZoom?): Boolean {
    if (zoom == null || e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) return false
    when (e.key) {
        Key.Equals, Key.Plus, Key.NumPadAdd -> zoom.step(ZOOM_STEP)
        Key.Minus, Key.NumPadSubtract -> zoom.step(1 / ZOOM_STEP)
        Key.Zero, Key.NumPad0 -> zoom.reset()
        else -> return false
    }
    return true
}

private fun viewerKey(e: KeyEvent, events: MediaViewerEvents, controller: PlayerController, video: PlayItem?, clips: MediaClips): Boolean {
    if (e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) return false
    when (e.key) {
        Key.DirectionLeft, Key.PageUp -> events.onTurn(-1)
        Key.DirectionRight, Key.PageDown -> events.onTurn(1)
        Key.Escape -> events.onBack()
        Key.M -> controller.toggleMute()
        Key.Spacebar -> if (video != null) clips.toggle(video) else events.onSlideshow()
        else -> return false
    }
    return true
}
