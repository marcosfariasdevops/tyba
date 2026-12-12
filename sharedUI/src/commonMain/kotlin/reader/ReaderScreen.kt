package io.gitlab.marcosfariasdev.tyba.sharedui.reader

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
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.size.Scale
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.resolvedReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CropBordersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FirstPageAlonePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GrayscalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InvertColorsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageChipPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageDimPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageGapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackground
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackgroundPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderFullscreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderOrientationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SplitWidePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeKeysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ZoomStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.bookmarksOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.chapterPages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.missingChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.networkImagesBlocked
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.readerNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.readerPrevious
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.readingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.recordPageProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.resumePage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.seriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toggleChapterBookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.volumeKeyTurn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedui.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.WatchSessionChip
import io.gitlab.marcosfariasdev.tyba.sharedui.WatchStartOverflow
import io.gitlab.marcosfariasdev.tyba.sharedui.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberWatchStart
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_bookmark_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_bookmark_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_cannot_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_chapter_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_format_unsupported
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fullscreen_enter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fullscreen_exit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_next_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_open_browser
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_page_action_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_page_chip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_page_copied
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_page_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_page_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_page_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_previous_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_retry
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** What opening a chapter came to. */
private sealed interface ChapterLoad {
    data object Loading : ChapterLoad
    data class Ready(val pages: Pages, val start: Int) : ChapterLoad
    data object Unsupported : ChapterLoad
    data class Failed(val message: String, val reason: LoadFailure) : ChapterLoad
}

/** The chapters on either side of the open one; [known] once both were looked up. */
private data class Around(val previous: PlayItem? = null, val next: PlayItem? = null, val known: Boolean = false)

/**
 * The comic reader (docs/reader.md), drawn over the whole app while [PlayerUi.reading] is set. Opening another chapter swaps [PlayerUi.reading],
 * so every chapter gets its own state; leaving closes it.
 */
@Composable
internal fun ReaderScreen(player: PlayerUi) {
    val chapter = player.reading ?: return
    val library = player.library
    // why: the screen stays on while any chapter is open; one flag for the whole reader, so turning to the next chapter does not drop it
    DisposableEffect(library) {
        library.reading.value = true
        onDispose { library.reading.value = false }
    }
    val (surface, content) = readerColors(rememberReaderPref(library, ReaderBackgroundPref, chapter).value)
    // why: the window is only taken over while a chapter is open, and handed back when the reader leaves or the setting goes off
    val windowMode = player.platform.windowMode
    val fullscreen = rememberReaderPref(library, ReaderFullscreenPref, chapter).value
    DisposableEffect(windowMode, fullscreen) {
        if (fullscreen) windowMode.setImmersive(true)
        onDispose { if (fullscreen) windowMode.setImmersive(false) }
    }
    // why: an app-only brightness holds while a chapter is open and the screen's own comes back when the reader leaves (docs/reader.md)
    ReaderBrightness(player.platform.levels, rememberPref(library, SystemBrightnessPref).value)
    // why: Android holds the orientation only while a chapter is open (the player's own fullscreen still wins); the device rotates freely again on leaving
    val orientation = rememberReaderPref(library, ReaderOrientationPref, chapter).value
    DisposableEffect(windowMode, orientation) {
        windowMode.setReaderOrientation(orientation)
        onDispose { windowMode.setReaderOrientation(null) }
    }
    // why: docs/ui.md overlays; the reader is edge to edge, so the bars keep clear of the system bars themselves
    Surface(Modifier.fillMaxSize(), color = surface, contentColor = content) {
        key(chapter.source, chapter.itemId) {
            ReaderChapter(
                player.library,
                player.platform.pageActions,
                { player.platform.engine.state.value.playing },
                chapter,
                player.readingStartPage,
                onOpen = { item, startPage ->
                    player.readingStartPage = startPage
                    player.reading = item
                },
                onClose = { player.reading = null },
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ReaderChapter(library: Library, actions: PageActions, mediaPlaying: () -> Boolean, chapter: PlayItem, startPage: Int?, onOpen: (PlayItem, Int?) -> Unit, onClose: () -> Unit) {
    val watch = rememberWatchReader(library, chapter)
    val scope = rememberCoroutineScope()
    val openChapter: (PlayItem, Int?) -> Unit = { item, start ->
        if (watch == null) onOpen(item, start) else scope.launch { watch.turn(ComicPosition(0), item) }
    }
    var attempt by remember { mutableIntStateOf(0) }
    val load by produceState<ChapterLoad>(ChapterLoad.Loading, attempt) {
        value = ChapterLoad.Loading
        value = try {
            ChapterLoad.Ready(library.chapterPages(chapter.source, chapter.itemId), startPage ?: library.resumePage(chapter))
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: PagesUnsupported) {
            ChapterLoad.Unsupported
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            ChapterLoad.Failed(e.errorText(), watchLoadFailure(e))
        }
    }
    val ref = chapter.entry
    // why: the work's reading-mode hint and its terms come with the series; a chapter with no series has neither, and needs no wait
    val series by produceState<Series?>(null, ref?.seriesId) { value = ref?.let { library.seriesInfo(chapter.source, it.seriesId).series } }
    val seriesKnown = ref == null || series != null
    val mode by remember(ref?.seriesId, series) {
        if (ref == null) library.pref(ReadingModePref) else library.readingMode(chapter.source, ref.seriesId, series?.resolvedReadingMode())
    }.collectAsState(null)
    val skipRead = rememberReaderPref(library, SkipReadPref, chapter).value
    val around by produceState(Around(), ref, skipRead) {
        value = if (ref == null) {
            Around(known = true)
        } else {
            Around(
                previous = neighbour { library.readerPrevious(chapter.source, ref, chapter.itemId) }?.toPlayItem(chapter.source),
                next = neighbour { library.readerNext(chapter.source, ref, chapter.itemId, skipRead) }?.toPlayItem(chapter.source),
                known = true,
            )
        }
    }
    val terms = series?.let { Terms.of(it) } ?: Terms.of(ContentType.COMIC)
    val workTitle = ref?.seriesTitle ?: series?.title ?: chapter.creatorName.orEmpty()
    val chapterLabel = ref?.let { entryLabel(terms, it.section, it.number) } ?: chapter.title
    val previousLabel = around.previous?.let { p -> p.entry?.let { entryLabel(terms, it.section, it.number) } ?: p.title }
    val nextLabel = around.next?.let { n -> n.entry?.let { entryLabel(terms, it.section, it.number) } ?: n.title }
    val number = ref?.number
    val ends = Ends(
        start = Edge(previousLabel, missingChapters(around.previous?.entry?.number, number), around.known),
        end = Edge(nextLabel, missingChapters(number, around.next?.entry?.number), around.known),
    )

    var chrome by remember { mutableStateOf(true) }
    var settings by remember { mutableStateOf(false) }
    val zones = rememberReaderPref(library, TapZonesPref, chapter).value
    val zonesHint = rememberTapZonesHint(library, zones)
    BackHandler(enabled = !settings) { onClose() }

    Box(Modifier.fillMaxSize()) {
        val ready = load as? ChapterLoad.Ready
        val readMode = mode
        if (ready == null || readMode == null || !seriesKnown || ready.pages.images.isEmpty()) {
            val status = when (val result = load) {
                is ChapterLoad.Failed -> Readiness.Failed(result.reason)
                ChapterLoad.Unsupported -> Readiness.Failed(LoadFailure.OTHER)
                is ChapterLoad.Ready -> if (result.pages.images.isEmpty()) Readiness.Failed(LoadFailure.NOT_FOUND) else Readiness.Loading
                ChapterLoad.Loading -> Readiness.Loading
            }
            watch.ReportReadiness(status)
        }
        when {
            ready != null && readMode != null && seriesKnown ->
                Pages(library, actions, mediaPlaying, chapter, ready, readMode, around, ends, watch, { chrome = !chrome }, openChapter, onClose, chrome, workTitle, chapterLabel, settings) { settings = true }

            load is ChapterLoad.Unsupported -> Centered { EmptyState(Icons.AutoMirrored.Outlined.MenuBook, stringResource(Res.string.reader_cannot_open)) }

            load is ChapterLoad.Failed -> Centered {
                Text(stringResource(Res.string.reader_chapter_failed, (load as ChapterLoad.Failed).message), textAlign = TextAlign.Center)
                Button({ attempt++ }, Modifier.padding(top = Spacing.md)) { Text(stringResource(Res.string.reader_retry)) }
            }

            else -> Centered { LoadingIndicator() }
        }
        if (ready == null) TopBar(workTitle, chapterLabel, onClose)
        if (ready != null && readMode != null && seriesKnown) TapZonesOverlay(zonesHint, zones, readMode)
    }
    if (settings) ReaderSettings(library, chapter, mode ?: ReadingMode.PAGED_LTR, onShowZones = zonesHint::show) { settings = false }
}

/** The transition pages on both sides of the open chapter. */
private data class Ends(val start: Edge, val end: Edge)

/** The reading surface and the colour drawn on it (docs/reader.md). */
@Composable
@ReadOnlyComposable
private fun readerColors(background: ReaderBackground): Pair<Color, Color> = when (background) {
    ReaderBackground.BLACK -> Color.Black to Color.White
    ReaderBackground.WHITE -> Color.White to Color.Black
    ReaderBackground.GRAY -> Color(0xFF808080) to Color.White
    ReaderBackground.THEME -> MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurface
}

private suspend fun <T> neighbour(find: suspend () -> T?): T? = try {
    find()
} catch (e: CancellationException) {
    throw e
} catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
    // why: the failure is reported, never fatal here; CancellationException is rethrown above
    println("(tyba.reader) chapter lookup failed: ${e.errorText()}")
    null
}

@Composable
private fun Centered(content: @Composable () -> Unit) = Column(Modifier.fillMaxSize().padding(Spacing.xl), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { content() }

/** How long the page has to stay before it is written to history, so paging through quickly writes once. */
private const val PROGRESS_DEBOUNCE_MS = 600L

@Composable
private fun Pages(
    library: Library,
    actions: PageActions,
    mediaPlaying: () -> Boolean,
    chapter: PlayItem,
    ready: ChapterLoad.Ready,
    mode: ReadingMode,
    around: Around,
    ends: Ends,
    watch: WatchReader?,
    toggleChrome: () -> Unit,
    onOpen: (PlayItem, Int?) -> Unit,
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
    val sizes = remember(pages) {
        mutableStateListOf<PageSize?>().apply {
            pages.images.forEach {
                val w = it.width
                val h = it.height
                add(if (w != null && h != null) PageSize(w, h) else null)
            }
        }
    }
    val onSize = { i: Int, s: PageSize -> if (sizes.getOrNull(i) == null) sizes[i] = s }
    val gap = rememberReaderPref(library, PageGapPref, chapter).value
    val perScreen = rememberReaderPref(library, PagesPerScreenPref, chapter).value
    val fit = rememberReaderPref(library, PageFitPref, chapter).value
    val firstAlone = rememberReaderPref(library, FirstPageAlonePref, chapter).value
    val zoomStart = rememberReaderPref(library, ZoomStartPref, chapter).value
    val zones = rememberReaderPref(library, TapZonesPref, chapter).value
    val pageChip = rememberReaderPref(library, PageChipPref, chapter).value
    val splitWide = rememberReaderPref(library, SplitWidePagesPref, chapter).value
    val cropBorders = rememberReaderPref(library, CropBordersPref, chapter).value
    val grayscale = rememberReaderPref(library, GrayscalePref, chapter).value
    val invert = rememberReaderPref(library, InvertColorsPref, chapter).value
    val dim = rememberReaderPref(library, PageDimPref, chapter).value
    val fullscreen = rememberReaderPref(library, ReaderFullscreenPref, chapter)
    val volumeKeys = rememberReaderPref(library, VolumeKeysPref, chapter).value
    // why: what a request found of a page's borders; it lands from a Coil thread, so the layout is drawn again once it is known
    val cropped = remember(pages) { mutableStateMapOf<Int, PageSize>() }
    val scanned = { i: Int, scan: PageScan ->
        if (sizes.getOrNull(i) == null) sizes[i] = scan.original
        cropped[i] = scan.cropped
    }
    val marks by remember(chapter.source, chapter.itemId) { library.bookmarksOf(chapter) }.collectAsState(emptyList())
    val snack = remember { SnackbarHostState() }
    var menu by remember { mutableStateOf<PageMenuTarget?>(null) }
    val pageActions = remember(actions) { actions.available() }
    val runAction = { action: PageAction, p: Int ->
        scope.launch {
            val png = pagePng(loader, context, pages.images[p], pages.headers)
            val name = pageFileName(workTitle, chapterLabel, p + 1)
            val failed = getString(Res.string.reader_page_action_failed)
            val message = when {
                png == null -> failed
                action == PageAction.SAVE -> actions.save(png, name)?.let { getString(Res.string.reader_page_saved, it) } ?: failed
                action == PageAction.SHARE -> if (actions.share(png, name)) null else failed
                else -> if (actions.copy(png, name)) getString(Res.string.reader_page_copied) else failed
            }
            message?.let { snack.showSnackbar(it) }
        }
        Unit
    }
    // why: until the data saver's state is known nothing is preloaded, so a metered start does not fetch pages ahead
    val imagesBlocked by remember(library) { library.networkImagesBlocked() }.collectAsState(true)
    // why: the page in reading order the reader is on; it outlives a change of mode or window, which re-pairs the screens around it
    var page by remember { mutableIntStateOf((watch?.position?.page ?: ready.start).coerceIn(0, (count - 1).coerceAtLeast(0))) }
    var seen by remember { mutableIntStateOf(page) }
    // why: going back past a chapter's first page opens the one before it at its end, whatever the pairing or splitting of its screens turns out to be (docs/player.md)
    // why: it holds only while the reader stays on the last screen; once they leave it, a change of mode or layout keeps the page they are on
    var openedAtEnd by remember { mutableStateOf(watch == null && ready.start == LAST_PAGE) }
    var atEnd by remember { mutableStateOf(false) }

    val seenNow by rememberUpdatedState(seen)
    LaunchedEffect(seen) {
        delay(PROGRESS_DEBOUNCE_MS)
        if (count > 0) library.recordPageProgress(chapter, seen, count)
    }
    // why: leaving inside the debounce would lose the last page, so it is written once more on the library's scope, which outlives this screen
    DisposableEffect(Unit) { onDispose { if (count > 0) library.scope.launch { library.recordPageProgress(chapter, seenNow, count) } } }
    val next = around.next
    LaunchedEffect(next, page >= count - PRELOAD_AHEAD, imagesBlocked) {
        if (next == null || imagesBlocked || page < count - PRELOAD_AHEAD) return@LaunchedEffect
        val upcoming = neighbour { library.chapterPages(next.source, next.itemId) } ?: return@LaunchedEffect
        upcoming.images.take(2).forEach { loader.enqueue(pageRequest(context, it, upcoming.headers)) }
    }
    val nextNow by rememberUpdatedState(next)
    val watchNow by rememberUpdatedState(watch)
    val openNow by rememberUpdatedState(onOpen)
    val opened = remember { BooleanArray(1) }
    // why: the settle past the end page and a layout change can both ask for the next chapter; it opens once
    val openNext = {
        nextNow?.let {
            if (watchNow != null || !opened[0]) {
                if (watchNow == null) opened[0] = true
                openNow(it, null)
            }
        }
        Unit
    }

    val rtl = mode == ReadingMode.PAGED_RTL
    val focus = remember { FocusRequester() }
    // why: the settings sheet takes the focus while open; the keys work again once it closes
    DisposableEffect(settingsOpen) {
        if (!settingsOpen) focus.requestFocus()
        onDispose {}
    }
    val moves = remember { Moves() }
    val onTap = { x: Float, y: Float ->
        when (tapAction(zones, mode, x, y)) {
            TapAction.MENU -> toggleChrome()
            TapAction.NEXT -> moves.turn(1)
            TapAction.PREVIOUS -> moves.turn(-1)
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().tapZoneActions({ moves.turn(it) }, toggleChrome).focusRequester(focus).focusable().onPreviewKeyEvent { e ->
            val volume = when (e.key) {
                Key.VolumeUp -> true
                Key.VolumeDown -> false
                else -> null
            }
            if (volume != null) {
                // why: both edges of the key are taken, or the system would still adjust the volume on the release
                val step = volumeKeyTurn(volumeKeys, volume, mediaPlaying()) ?: return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyDown) moves.turn(step)
                return@onPreviewKeyEvent true
            }
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val visualNext = if (rtl) Key.DirectionLeft else Key.DirectionRight
            val visualBack = if (rtl) Key.DirectionRight else Key.DirectionLeft
            when (e.key) {
                Key.PageDown, Key.Spacebar, Key.DirectionDown, visualNext -> moves.turn(1)
                Key.PageUp, Key.DirectionUp, visualBack -> moves.turn(-1)
                Key.F11 -> fullscreen.set(!fullscreen.value)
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
        // why: a wide page on a window that is not wider than it is tall would be shrunk to a strip, so it is read in two halves
        val split = splitWide && mode != ReadingMode.VERTICAL && !spread && !landscape
        val layout = remember(known, spread, rtl, firstAlone, split) { readerLayout(known, spread, rtl, firstAlone, split) }
        val axes = if (!cropBorders) {
            null
        } else if (mode == ReadingMode.VERTICAL) {
            CropAxes.SIDES
        } else {
            CropAxes.ALL
        }
        val shown = if (axes == null) known else known.mapIndexed { i, size -> cropped[i] ?: size }
        val drawing = remember(axes, grayscale, invert, watch) { PageDrawing(axes, pageColorFilter(grayscale, invert), watch, scanned) }
        val onMenu = { target: PageMenuTarget -> if (pageActions.isNotEmpty()) menu = target }
        val colPx = columnPx(maxWidth)
        val column = remember(known, colPx) { columnLayout(known, colPx) }
        val end: @Composable () -> Unit = { TransitionPage(true, chapterLabel, ends.end, { around.next?.let { onOpen(it, null) } }, onClose) }
        val start: @Composable () -> Unit = { TransitionPage(false, chapterLabel, ends.start, { around.previous?.let { onOpen(it, LAST_PAGE) } }, onClose) }

        val slider: Int
        val sliderMax: Int
        if (mode == ReadingMode.VERTICAL) {
            // why: item 0 is the start transition page, so the column opens at the chapter's page below it
            val list = rememberLazyListState(initialFirstVisibleItemIndex = (if (openedAtEnd) column.items.size - 1 else column.itemOf(page)) + LEAD)
            val zoom = remember { ColumnZoom() }
            val columnNow by rememberUpdatedState(column)
            var scrolled by remember { mutableStateOf(false) }
            val canOpen = next != null && ends.end.missing == 0
            LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress }.collect { if (it) scrolled = true } }
            LaunchedEffect(list) {
                snapshotFlow {
                    val info = list.layoutInfo
                    val footer = info.visibleItemsInfo.firstOrNull { it.key == "footer" }
                    Triple(list.firstVisibleItemIndex, footer != null && footer.offset + footer.size <= info.viewportEndOffset, scrolled)
                }.collect { (first, bottom, moved) ->
                    page = columnNow.pageAt((first - LEAD).coerceAtLeast(0))
                    if (!bottom && first - LEAD < columnNow.items.size - 1) openedAtEnd = false
                    seen = if (bottom) count - 1 else page
                    // why: a chapter short enough to fit the window shows its end at once; only scrolling down to it moves on
                    atEnd = bottom && moved
                }
            }
            // why: the footer is a stop; scrolling a whole screen past it, onto the loading item after it, opens the next chapter
            LaunchedEffect(list, canOpen) {
                if (!canOpen) return@LaunchedEffect
                snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.key == "beyond" && !list.canScrollForward && scrolled }.collect { if (it) openNext() }
            }
            val viewport = constraints.maxHeight * SCREEN_STEP
            val gapPx = with(LocalDensity.current) { gap.dp.roundToPx() }
            if (count > 0) watch.FollowColumn(list, column, shown, colPx, gapPx)
            moves.go = { p ->
                scope.launch {
                    val target = ComicPosition(p)
                    if (watch == null || watch.position == target) list.scrollToItem(columnNow.itemOf(p) + LEAD) else watch.turn(target)
                }
            }
            moves.turn = { d -> if (d > 0 && atEnd && canOpen) openNext() else scope.launch { list.animateScrollBy(viewport * d) } }
            slider = page
            sliderMax = count - 1
            LaunchedEffect(list, column, shown, drawing, colPx, imagesBlocked) {
                if (imagesBlocked) return@LaunchedEffect
                snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull { it.index >= LEAD }?.index?.minus(LEAD) ?: 0 }.collect { last ->
                    columnPreloads(context, pages, column, last, shown, drawing, colPx).forEach { loader.enqueue(it) }
                }
            }
            VerticalReader(pages, column, shown, drawing, gap, list, zoom, colPx, loader, onTap, onSize, onMenu, canOpen, { ColumnEdge(start) }) { ColumnEdge(end) }
        } else {
            val layoutNow by rememberUpdatedState(layout)
            // why: a page past the end page exists only when a turn may open the next chapter, so a swipe onto it opens it (#253)
            val beyond by rememberUpdatedState(turnOpensNext(endPagerPage(layout), 1, layout, next != null, ends.end.missing))
            val pager = rememberPagerState(initialPage = layout.screenAtStart(if (openedAtEnd) LAST_PAGE else page) + LEAD) { endPagerPage(layoutNow) + 1 + (if (beyond) 1 else 0) }
            // why: a page's size lands while the pager turns to it; the turn's target, read against the screens it was made on, is the page to keep
            var pagedOn by remember { mutableStateOf(layout) }
            LaunchedEffect(layout) {
                val old = pagedOn
                pagedOn = layout
                if (watchNow == null && pager.targetPage >= LEAD) followScreen(old, layout, pager.targetPage - LEAD, openedAtEnd)?.let { pager.scrollToPage(it + LEAD) }
            }
            LaunchedEffect(pager) {
                var before = pager.settledPage
                snapshotFlow { pager.settledPage to layoutNow }.collect { (settled, l) ->
                    val s = settled - LEAD
                    openedAtEnd = stillOpenedAtEnd(openedAtEnd, settled != before, s, l.screens.size)
                    before = settled
                    when {
                        s >= l.screens.size -> {
                            seen = count - 1
                            atEnd = true
                        }

                        s < 0 -> {
                            atEnd = false
                            page = 0
                            seen = 0
                        }

                        else -> {
                            atEnd = false
                            page = l.pageOf(s)
                            seen = l.lastPageOf(s)
                        }
                    }
                }
            }
            LaunchedEffect(pager) {
                snapshotFlow { pager.settledPage }.collect { if (it > endPagerPage(layoutNow)) openNext() }
            }
            if (count > 0) watch.FollowPaged(pager, layout)
            moves.go = { p -> scope.launch { watchNow.movePaged(pager, layoutNow, layoutNow.screenOf(p) + LEAD, animate = false) } }
            moves.turn = { d ->
                if (turnOpensNext(pager.currentPage, d, layoutNow, next != null, ends.end.missing)) {
                    openNext()
                } else {
                    val target = (pager.currentPage + d).coerceIn(0, pager.pageCount - 1)
                    scope.launch { watchNow.movePaged(pager, layoutNow, target, animate = true) }
                }
            }
            LaunchedEffect(pager, layout, shown, drawing, rtl, fit, imagesBlocked) {
                if (imagesBlocked) return@LaunchedEffect
                // why: the pager's measured page, not the outer constraints, is the size the drawn request resolves to; nothing is preloaded before it is measured
                snapshotFlow { (pager.settledPage - LEAD) to pager.pageViewport() }.collect { (settled, viewport) ->
                    if (viewport.width > 0) pagedPreloads(context, pages, layout, preloadScreens(layout, settled), shown, drawing, rtl, fit, viewport).forEach { loader.enqueue(it) }
                }
            }
            slider = layout.screenOf(page)
            sliderMax = layout.screens.size - 1
            Box(Modifier.fillMaxSize().wheelTurns(pager) { moves.turn(it) }) {
                PagedReader(pages, layout, sizes, shown, drawing, rtl, fit, zoomStart, pager, loader, { x -> onTap(x, 0.5f) }, onSize, onMenu, start, end)
            }
        }

        if (dim.alpha > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim.alpha)).testTag("reader-dim"))
        BrightnessDim(LocalPlayerUi.current.platform.levels)
        AnimatedVisibility(!chrome && pageChip, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            PageChip(stringResource(Res.string.reader_page_chip, page + 1, count))
        }
        AnimatedVisibility(chrome, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            TopBar(
                workTitle,
                chapterLabel,
                onClose,
                bookmarked = marks.any { it.positionMillis == page.toLong() },
                onBookmark = { scope.launch { library.toggleChapterBookmark(chapter, page) } },
                fullscreen = fullscreen.value,
                onFullscreen = { fullscreen.set(!fullscreen.value) },
                onWatch = rememberWatchStart(chapter, reader = { ReaderPosition(page, 0L) }),
            )
        }
        menu?.let { target ->
            PageMenu(target, pageActions, { action ->
                menu = null
                runAction(action, target.page)
            }, { menu = null })
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom)).padding(bottom = SNACK_ABOVE_BAR))
        AnimatedVisibility(chrome, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            BottomBar(
                slider,
                sliderMax,
                rtl,
                pageLabel = stringResource(Res.string.reader_page_progress, page + 1, count),
                onSlide = { s -> moves.go(if (mode == ReadingMode.VERTICAL) s else layout.pageOf(s)) },
                previous = around.previous?.let { p -> { onOpen(p, LAST_PAGE) } },
                next = around.next?.let { n -> { onOpen(n, null) } },
                openSettings = openSettings,
            )
        }
        ReaderPlayer(LocalPlayerUi.current, chrome)
    }
}

/** What the keys, the wheel, the slider and edge taps do in the current mode: [go] to a page in reading order, [turn] a screen on or back. */
private class Moves {
    var go: (Int) -> Unit = {}
    var turn: (Int) -> Unit = {}
}

/** How far above the bottom edge a message sits, clear of the bottom bar. */
private val SNACK_ABOVE_BAR = 72.dp

/** The share of the viewport one key press or edge tap scrolls in the vertical mode, leaving a strip of the last screen in view (docs/reader.md). */
private const val SCREEN_STEP = 0.75f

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
            if (dy != 0f && now - last > WHEEL_GAP_MS) {
                last = now
                turn(if (dy > 0) 1 else -1)
            }
        }
    }
}

/** One page per wheel burst: a wheel notch closer than this to the last one that turned a page is taken as the same scroll. */
private const val WHEEL_GAP_MS = 250L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TopBar(
    workTitle: String,
    chapterLabel: String,
    onClose: () -> Unit,
    bookmarked: Boolean? = null,
    onBookmark: () -> Unit = {},
    fullscreen: Boolean? = null,
    onFullscreen: () -> Unit = {},
    onWatch: (() -> Unit)? = null,
) {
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
            actions = {
                if (bookmarked != null) {
                    val label = stringResource(if (bookmarked) Res.string.reader_bookmark_remove else Res.string.reader_bookmark_add)
                    Tip(label, TooltipAnchorPosition.Below) {
                        IconToggleButton(bookmarked, { onBookmark() }, Modifier.testTag("reader-bookmark")) {
                            Icon(if (bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, label)
                        }
                    }
                }
                if (fullscreen != null) {
                    IconAction(
                        if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        stringResource(if (fullscreen) Res.string.reader_fullscreen_exit else Res.string.reader_fullscreen_enter),
                        onFullscreen,
                        Modifier.testTag("reader-fullscreen"),
                    )
                }
                onWatch?.let { WatchStartOverflow(it) }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            windowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        )
        WatchSessionChip(Modifier.align(Alignment.CenterHorizontally))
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
                    onValueChangeFinished = {
                        dragging?.let { onSlide(it.toInt()) }
                        dragging = null
                    },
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

/** A transition page in the column: the header before the first page and the footer after the last. */
@Composable
private fun ColumnEdge(page: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().heightIn(min = 320.dp)) { page() }

/** "7 / 20" while the bars are hidden (docs/reader.md, [PageChipPref]). */
@Composable
private fun PageChip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.8f),
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom)).padding(bottom = Spacing.md).testTag("reader-page-chip"),
    ) { Text(text, Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs), style = MaterialTheme.typography.labelLarge) }
}

/** A page that did not load: Retry, or why it never will (a format this platform cannot decode), and Open in browser for a web page [url]. */
@Composable
internal fun PageError(error: Throwable, url: String?, retry: () -> Unit) {
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxSize().padding(Spacing.lg), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        val unsupported = unsupportedFormat(error)
        Text(stringResource(if (unsupported) Res.string.reader_format_unsupported else Res.string.reader_page_failed), textAlign = TextAlign.Center)
        Row(Modifier.padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (!unsupported) Button(retry) { Text(stringResource(Res.string.reader_retry)) }
            // why: a downloaded page is a file URI, which a browser would not show any better than the reader
            if (url != null && isWebUrl(url)) OutlinedButton({ uri.openWeb(url) }) { Text(stringResource(Res.string.reader_open_browser)) }
        }
    }
}
