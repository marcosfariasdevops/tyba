package io.gitlab.marcosfariasdev.tyba.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.library.FirstPageAlonePref
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PageFitPref
import io.gitlab.marcosfariasdev.tyba.core.library.PageGapPref
import io.gitlab.marcosfariasdev.tyba.core.library.PagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.core.library.PagesUnsupported
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.core.library.chapterPages
import io.gitlab.marcosfariasdev.tyba.core.library.nextEntry
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.previousEntry
import io.gitlab.marcosfariasdev.tyba.core.library.readingMode
import io.gitlab.marcosfariasdev.tyba.core.library.recordPageProgress
import io.gitlab.marcosfariasdev.tyba.core.library.resumePage
import io.gitlab.marcosfariasdev.tyba.core.library.seriesInfo
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.resolvedReadingMode
import io.gitlab.marcosfariasdev.tyba.ui.EmptyState
import io.gitlab.marcosfariasdev.tyba.ui.IconAction
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import io.gitlab.marcosfariasdev.tyba.ui.Terms
import io.gitlab.marcosfariasdev.tyba.ui.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.ui.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.ui.entryLabel
import io.gitlab.marcosfariasdev.tyba.ui.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.rememberPref
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** What opening a chapter came to. */
private sealed interface ChapterLoad {
    data object Loading : ChapterLoad
    data class Ready(val pages: Pages, val start: Int) : ChapterLoad
    data object Unsupported : ChapterLoad
    data class Failed(val message: String) : ChapterLoad
}

/** The chapters on either side of the open one; [known] once both were looked up. */
private data class Around(val previous: PlayItem? = null, val next: PlayItem? = null, val known: Boolean = false)

/**
 * The comic reader (ADR 0069), drawn over the whole app while [PlayerUi.reading] is set. Opening another chapter swaps [PlayerUi.reading],
 * so every chapter gets its own state; leaving closes it.
 */
@Composable
internal fun ReaderScreen(player: PlayerUi) {
    val chapter = player.reading ?: return
    // why: ADR 0050 overlays; the reader is edge to edge, so the bars keep clear of the system bars themselves
    Surface(Modifier.fillMaxSize(), color = Color.Black) {
        key(chapter.source, chapter.itemId) {
            ReaderChapter(player.library, chapter, onOpen = { player.reading = it }, onClose = { player.reading = null })
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ReaderChapter(library: Library, chapter: PlayItem, onOpen: (PlayItem) -> Unit, onClose: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    val load by produceState<ChapterLoad>(ChapterLoad.Loading, attempt) {
        value = ChapterLoad.Loading
        value = try {
            ChapterLoad.Ready(library.chapterPages(chapter.source, chapter.itemId), library.resumePage(chapter))
        } catch (e: CancellationException) {
            throw e
        } catch (e: PagesUnsupported) {
            ChapterLoad.Unsupported
        } catch (e: Exception) {
            ChapterLoad.Failed(e.errorText())
        }
    }
    val ref = chapter.entry
    // why: the work's reading-mode hint and its terms come with the series; a chapter with no series has neither, and needs no wait
    val series by produceState<Series?>(null, ref?.seriesId) { value = ref?.let { library.seriesInfo(chapter.source, it.seriesId).series } }
    val seriesKnown = ref == null || series != null
    val mode by remember(ref?.seriesId, series) {
        if (ref == null) library.pref(ReadingModePref) else library.readingMode(chapter.source, ref.seriesId, series?.resolvedReadingMode())
    }.collectAsState(null)
    val around by produceState(Around(), ref) {
        value = if (ref == null) Around(known = true) else Around(
            previous = neighbour { library.previousEntry(chapter.source, ref, chapter.itemId) }?.toPlayItem(chapter.source),
            next = neighbour { library.nextEntry(chapter.source, ref, chapter.itemId) }?.toPlayItem(chapter.source),
            known = true,
        )
    }
    val terms = series?.let { Terms.of(it) } ?: Terms.of(ContentType.COMIC)
    val workTitle = ref?.seriesTitle ?: series?.title ?: chapter.creatorName.orEmpty()
    val chapterLabel = ref?.let { entryLabel(terms, it.section, it.number) } ?: chapter.title
    val nextLabel = around.next?.let { n -> n.entry?.let { entryLabel(terms, it.section, it.number) } ?: n.title }

    var chrome by remember { mutableStateOf(true) }
    var settings by remember { mutableStateOf(false) }
    BackHandler(enabled = !settings) { onClose() }

    Box(Modifier.fillMaxSize()) {
        val ready = load as? ChapterLoad.Ready
        val readMode = mode
        when {
            ready != null && readMode != null && seriesKnown ->
                Pages(library, chapter, ready, readMode, around, nextLabel, { chrome = !chrome }, onOpen, onClose, chrome, workTitle, chapterLabel, settings) { settings = true }
            load is ChapterLoad.Unsupported -> Centered { EmptyState(Icons.AutoMirrored.Outlined.MenuBook, stringResource(Res.string.reader_cannot_open)) }
            load is ChapterLoad.Failed -> Centered {
                Text(stringResource(Res.string.reader_chapter_failed, (load as ChapterLoad.Failed).message), color = Color.White, textAlign = TextAlign.Center)
                Button({ attempt++ }, Modifier.padding(top = Spacing.md)) { Text(stringResource(Res.string.reader_retry)) }
            }
            else -> Centered { LoadingIndicator() }
        }
        if (ready == null) TopBar(workTitle, chapterLabel, onClose)
    }
    if (settings) ReaderSettings(library, chapter, mode ?: ReadingMode.PAGED_LTR) { settings = false }
}

private suspend fun <T> neighbour(find: suspend () -> T?): T? = try {
    find()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    println("(tyba.reader) chapter lookup failed: ${e.errorText()}")
    null
}

@Composable
private fun Centered(content: @Composable () -> Unit) =
    Column(Modifier.fillMaxSize().padding(Spacing.xl), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { content() }

/** How long the page has to stay before it is written to history, so paging through quickly writes once. */
private const val PROGRESS_DEBOUNCE_MS = 600L

/** Pages ahead of the one on screen that are fetched before they are needed. */
private const val PRELOAD_AHEAD = 3

@Composable
private fun Pages(
    library: Library,
    chapter: PlayItem,
    ready: ChapterLoad.Ready,
    mode: ReadingMode,
    around: Around,
    nextLabel: String?,
    toggleChrome: () -> Unit,
    onOpen: (PlayItem) -> Unit,
    onClose: () -> Unit,
    chrome: Boolean,
    workTitle: String,
    chapterLabel: String,
    settingsOpen: Boolean,
    openSettings: () -> Unit,
) {
    val pages = ready.pages
    val count = pages.images.size
    val context = LocalPlatformContext.current
    val loader = remember(context) { SingletonImageLoader.get(context) }
    val scope = rememberCoroutineScope()
    val sizes = remember(pages) { mutableStateListOf<PageSize?>().apply { pages.images.forEach { add(if (it.width != null && it.height != null) PageSize(it.width!!, it.height!!) else null) } } }
    val onSize = { i: Int, s: PageSize -> if (sizes.getOrNull(i) == null) sizes[i] = s }
    val gap = rememberPref(library, PageGapPref).value
    val perScreen = rememberPref(library, PagesPerScreenPref).value
    val fit = rememberPref(library, PageFitPref).value
    val firstAlone = rememberPref(library, FirstPageAlonePref).value
    // why: the page in reading order the reader is on; it outlives a change of mode or window, which re-pairs the screens around it
    var page by remember { mutableIntStateOf(ready.start.coerceIn(0, (count - 1).coerceAtLeast(0))) }
    var seen by remember { mutableIntStateOf(page) }
    var atEnd by remember { mutableStateOf(false) }

    val seenNow by rememberUpdatedState(seen)
    LaunchedEffect(seen) {
        delay(PROGRESS_DEBOUNCE_MS)
        if (count > 0) library.recordPageProgress(chapter, seen, count)
    }
    // why: leaving inside the debounce would lose the last page, so it is written once more on the library's scope, which outlives this screen
    DisposableEffect(Unit) { onDispose { if (count > 0) library.scope.launch { library.recordPageProgress(chapter, seenNow, count) } } }
    LaunchedEffect(page) {
        for (i in page + 1..minOf(page + PRELOAD_AHEAD, count - 1)) loader.enqueue(pageRequest(context, pages.images[i], pages.headers))
    }
    val next = around.next
    LaunchedEffect(next, page >= count - PRELOAD_AHEAD) {
        if (next == null || page < count - PRELOAD_AHEAD) return@LaunchedEffect
        val upcoming = neighbour { library.chapterPages(next.source, next.itemId) } ?: return@LaunchedEffect
        upcoming.images.take(2).forEach { loader.enqueue(pageRequest(context, it, upcoming.headers)) }
    }
    LaunchedEffect(atEnd, next) { if (atEnd && next != null) onOpen(next) }

    val rtl = mode == ReadingMode.PAGED_RTL
    val focus = remember { FocusRequester() }
    // why: the settings sheet takes the focus while open; the keys work again once it closes
    LaunchedEffect(settingsOpen) { if (!settingsOpen) focus.requestFocus() }
    val moves = remember { Moves() }

    BoxWithConstraints(
        Modifier.fillMaxSize().focusRequester(focus).focusable().onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val visualNext = if (rtl) Key.DirectionLeft else Key.DirectionRight
            val visualBack = if (rtl) Key.DirectionRight else Key.DirectionLeft
            when (e.key) {
                Key.PageDown, Key.Spacebar, Key.DirectionDown, visualNext -> moves.turn(1)
                Key.PageUp, Key.DirectionUp, visualBack -> moves.turn(-1)
                Key.MoveHome -> moves.go(0)
                Key.MoveEnd -> moves.go(count - 1)
                else -> return@onPreviewKeyEvent false
            }
            true
        },
    ) {
        val expanded = paneSizeClass(maxWidth).atLeastExpanded
        val landscape = maxWidth > maxHeight
        val spread = spreads(mode, perScreen, expanded, landscape)
        val known = sizes.toList()
        val layout = remember(known, spread, rtl, firstAlone) { readerLayout(known, spread, rtl, firstAlone) }
        val colPx = columnPx(maxWidth)
        val column = remember(known, colPx) { columnLayout(known, colPx) }
        val end: @Composable () -> Unit = { ChapterEnd(around, nextLabel, onClose) }

        val slider: Int
        val sliderMax: Int
        if (mode == ReadingMode.VERTICAL) {
            val list = rememberLazyListState(initialFirstVisibleItemIndex = column.itemOf(page))
            val zoom = remember { ColumnZoom() }
            val columnNow by rememberUpdatedState(column)
            LaunchedEffect(list) {
                snapshotFlow { list.firstVisibleItemIndex to (list.layoutInfo.visibleItemsInfo.lastOrNull()?.key == "footer" && !list.canScrollForward) }.collect { (first, bottom) ->
                    page = columnNow.pageAt(first)
                    seen = if (bottom) count - 1 else page
                    // why: a chapter short enough to fit the window shows its end at once; only scrolling down to it moves on
                    atEnd = bottom && (first > 0 || list.firstVisibleItemScrollOffset > 0)
                }
            }
            val viewport = constraints.maxHeight * SCREEN_STEP
            moves.go = { p -> scope.launch { list.scrollToItem(columnNow.itemOf(p)) } }
            moves.turn = { d -> scope.launch { list.animateScrollBy(viewport * d) } }
            slider = page
            sliderMax = count - 1
            VerticalReader(pages, column, sizes, gap, list, zoom, colPx, loader, { toggleChrome() }, onSize) { ColumnFooter(end) }
        } else {
            val layoutNow by rememberUpdatedState(layout)
            val pager = rememberPagerState(initialPage = layout.screenOf(page)) { layoutNow.screens.size + 1 }
            // why: a page's size lands while the pager turns to it; the turn's target, read against the screens it was made on, is the page to keep
            var pagedOn by remember { mutableStateOf(layout) }
            LaunchedEffect(layout) {
                val old = pagedOn
                pagedOn = layout
                followScreen(old, layout, pager.targetPage)?.let { pager.scrollToPage(it) }
            }
            LaunchedEffect(pager) {
                snapshotFlow { pager.settledPage }.collect { s ->
                    val l = layoutNow
                    if (s >= l.screens.size) { seen = count - 1; atEnd = true } else { atEnd = false; page = l.pageOf(s); seen = l.lastPageOf(s) }
                }
            }
            moves.go = { p -> scope.launch { pager.scrollToPage(layoutNow.screenOf(p)) } }
            moves.turn = { d -> scope.launch { pager.animateScrollToPage((pager.currentPage + d).coerceIn(0, pager.pageCount - 1)) } }
            slider = layout.screenOf(page)
            sliderMax = layout.screens.size - 1
            Box(Modifier.fillMaxSize().wheelTurns(pager) { moves.turn(it) }) {
                PagedReader(pages, layout, sizes, rtl, fit, pager, loader, { x ->
                    when (val z = tapZone(x, rtl)) {
                        0 -> toggleChrome()
                        else -> moves.turn(z)
                    }
                }, onSize, end)
            }
        }

        AnimatedVisibility(chrome, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) { TopBar(workTitle, chapterLabel, onClose) }
        AnimatedVisibility(chrome, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            BottomBar(
                slider, sliderMax, rtl, pageLabel = stringResource(Res.string.reader_page_progress, page + 1, count),
                onSlide = { s -> moves.go(if (mode == ReadingMode.VERTICAL) s else layout.pageOf(s)) },
                previous = around.previous?.let { p -> { onOpen(p) } }, next = around.next?.let { n -> { onOpen(n) } }, openSettings = openSettings,
            )
        }
    }
}

/** What the keys, the wheel, the slider and edge taps do in the current mode: [go] to a page in reading order, [turn] a screen on or back. */
private class Moves {
    var go: (Int) -> Unit = {}
    var turn: (Int) -> Unit = {}
}

/** The share of the viewport one key press scrolls in the vertical mode, leaving a strip of the last screen in view. */
private const val SCREEN_STEP = 0.9f

/** 1 for a tap that turns forward, -1 back, 0 for the middle (ADR 0069): the zones follow the reading direction. */
internal fun tapZone(x: Float, rtl: Boolean): Int = when {
    x < EDGE -> if (rtl) 1 else -1
    x > 1 - EDGE -> if (rtl) -1 else 1
    else -> 0
}

/** The mouse wheel turns one screen per burst in the paged modes; with Ctrl held it is left to zoomimage, which zooms. */
private fun Modifier.wheelTurns(key: Any, turn: (Int) -> Unit): Modifier = pointerInput(key) {
    var last = 0L
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type != PointerEventType.Scroll || e.keyboardModifiers.isCtrlPressed) continue
            val dy = e.changes.firstOrNull()?.scrollDelta?.y ?: 0f
            e.changes.forEach { it.consume() }
            val now = e.changes.firstOrNull()?.uptimeMillis ?: 0L
            if (dy != 0f && now - last > WHEEL_GAP_MS) { last = now; turn(if (dy > 0) 1 else -1) }
        }
    }
}

/** The share of the width at each side that turns the page on a tap (ADR 0069); the middle shows and hides the bars. */
private const val EDGE = 0.3f

/** One page per wheel burst: a wheel notch closer than this to the last one that turned a page is taken as the same scroll. */
private const val WHEEL_GAP_MS = 250L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBar(workTitle: String, chapterLabel: String, onClose: () -> Unit) {
    val bar = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
    Column(Modifier.fillMaxWidth().background(bar).testTag("reader-top-bar")) {
        WindowButtonStrip()
        TopAppBar(
            title = {
                Column {
                    Text(workTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    Text(chapterLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            navigationIcon = { IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.reader_close), onClose) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            windowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        )
    }
}

@Composable
private fun BottomBar(
    slider: Int,
    sliderMax: Int,
    rtl: Boolean,
    pageLabel: String,
    onSlide: (Int) -> Unit,
    previous: (() -> Unit)?,
    next: (() -> Unit)?,
    openSettings: () -> Unit,
) {
    val bar = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
    Surface(color = bar, contentColor = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxWidth().testTag("reader-bottom-bar")) {
        Row(
            Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = Spacing.sm).heightIn(min = 64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // why: right to left, the next chapter lies to the left, as the slider and the tap zones have it
            val left = if (rtl) next else previous
            val right = if (rtl) previous else next
            IconAction(Icons.Default.SkipPrevious, stringResource(if (rtl) Res.string.reader_next_chapter else Res.string.reader_previous_chapter), { left?.invoke() }, enabled = left != null)
            var dragging by remember { mutableStateOf<Float?>(null) }
            // why: right to left, the start of the chapter is on the right, so the slider runs that way too
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Slider(
                    value = dragging ?: slider.toFloat(),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = { dragging?.let { onSlide(it.toInt()) }; dragging = null },
                    valueRange = 0f..sliderMax.coerceAtLeast(1).toFloat(),
                    steps = (sliderMax - 1).coerceIn(0, 200),
                    enabled = sliderMax > 0,
                    modifier = Modifier.weight(1f).padding(horizontal = Spacing.sm).semantics { contentDescription = pageLabel },
                )
            }
            Text(pageLabel, style = MaterialTheme.typography.labelLarge, modifier = Modifier.widthIn(min = 64.dp), textAlign = TextAlign.Center)
            IconAction(Icons.Default.SkipNext, stringResource(if (rtl) Res.string.reader_previous_chapter else Res.string.reader_next_chapter), { right?.invoke() }, enabled = right != null)
            IconAction(Icons.Default.Tune, stringResource(Res.string.reader_settings), openSettings)
        }
    }
}

/** The last pager page or the column's footer: the next chapter opens from here, or the end of the work shows. */
@Composable
private fun ChapterEnd(around: Around, nextLabel: String?, onClose: () -> Unit) {
    Centered {
        when {
            !around.known -> LoadingIndicator()
            around.next != null -> {
                LoadingIndicator()
                Text(stringResource(Res.string.reader_next_up, nextLabel.orEmpty()), Modifier.padding(top = Spacing.md), color = Color.White)
            }
            else -> {
                Text(stringResource(Res.string.reader_end), style = MaterialTheme.typography.titleLarge, color = Color.White, textAlign = TextAlign.Center)
                Text(stringResource(Res.string.reader_end_hint), Modifier.padding(top = Spacing.sm), color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center)
                TextButton(onClose, Modifier.padding(top = Spacing.md)) { Text(stringResource(Res.string.reader_close)) }
            }
        }
    }
}

@Composable
private fun ColumnFooter(end: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().heightIn(min = 320.dp)) { end() }

/** A page that did not load: Retry, or why it never will (a format this platform cannot decode). */
@Composable
internal fun PageError(error: Throwable, retry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(Spacing.lg), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        if (unsupportedFormat(error)) {
            Text(stringResource(Res.string.reader_format_unsupported), color = Color.White, textAlign = TextAlign.Center)
        } else {
            Text(stringResource(Res.string.reader_page_failed), color = Color.White, textAlign = TextAlign.Center)
            Button(retry, Modifier.padding(top = Spacing.sm)) { Text(stringResource(Res.string.reader_retry)) }
        }
    }
}
