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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.size.Scale
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_bookmark_add
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_bookmark_remove
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_cannot_open
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_chapter_failed
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_close
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_format_unsupported
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_fullscreen_enter
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_fullscreen_exit
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_next_chapter
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_open_browser
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_page_action_failed
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_page_chip
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_page_copied
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_page_failed
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_page_saved
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_previous_chapter
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_retry
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_settings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.CropBordersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.FirstPageAlonePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.GrayscalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.InvertColorsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageChipPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageDimPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageFitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageGapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderBackground
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderBackgroundPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderFullscreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderOrientationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.SplitWidePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.VolumeKeysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ZoomStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.missingChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.tapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.volumeKeyTurn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchSessionChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pageFileName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_page_progress
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import kotlin.random.Random

/**
 * The comic reader (docs/reader.md), drawn over the whole app while [PlayerUi.reading] is set. Opening another chapter swaps [PlayerUi.reading],
 * so every chapter gets its own state, a [ReaderViewModel] of its own; leaving closes it. [together] is Watch together's session and start, from App.
 */
@Composable
fun ReaderScreen(player: PlayerUi, together: WatchControls) {
    val chapter = player.reading ?: return
    // why: Koin keeps a ViewModel under its key until App's owner is cleared, so each opening of a chapter takes a key of its own and starts afresh, as
    // the chapter's remembered state did. The key is saved, so a configuration change finds the same chapter state again. Each opening's ViewModel then
    // stays in that owner, pages included, until the app ends; an accepted cost until the readers get an owner of their own with the rest of #959
    val opening = rememberSaveable(chapter.source, chapter.itemId) { Random.nextLong() }
    ReaderChapterScreen(player, together, chapter, opening)
}

/** The reader over [chapter], with the [ReaderViewModel] of this [opening] of it; what holds while any chapter is open (the screen on, the window) stays across chapters. */
@Composable
private fun ReaderChapterScreen(
    player: PlayerUi,
    together: WatchControls,
    chapter: PlayItem,
    opening: Long,
    viewModel: ReaderViewModel = koinViewModel(key = "reader-$opening", parameters = readerParameters(ReaderOpen(chapter, player.readingStartPage))),
) {
    val prefs = viewModel.prefs
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    val current by rememberUpdatedState(viewModel)
    // why: the screen stays on while any chapter is open; one flag for the whole reader, so turning to the next chapter does not drop it
    DisposableEffect(Unit) {
        current.setReading(true)
        onDispose { current.setReading(false) }
    }
    val (surface, content) = readerColors(rememberReaderPref(prefs, ReaderBackgroundPref, chapter).value)
    // why: the window is only taken over while a chapter is open, and handed back when the reader leaves or the setting goes off
    val windowMode = player.platform.windowMode
    val fullscreen = rememberReaderPref(prefs, ReaderFullscreenPref, chapter).value
    DisposableEffect(windowMode, fullscreen) {
        if (fullscreen) windowMode.setImmersive(true)
        onDispose { if (fullscreen) windowMode.setImmersive(false) }
    }
    // why: an app-only brightness holds while a chapter is open and the screen's own comes back when the reader leaves (docs/reader.md)
    ReaderBrightness(player.platform.levels, rememberPref(prefs, SystemBrightnessPref).value)
    // why: Android holds the orientation only while a chapter is open (the player's own fullscreen still wins); the device rotates freely again on leaving
    val orientation = rememberReaderPref(prefs, ReaderOrientationPref, chapter).value
    DisposableEffect(windowMode, orientation) {
        windowMode.setReaderOrientation(orientation)
        onDispose { windowMode.setReaderOrientation(null) }
    }
    val events = remember(viewModel) {
        ChapterEvents(viewModel::retry, viewModel::toggleBookmark, viewModel::seen, viewModel::leave, viewModel::pagesOf, viewModel::resetToDefaults, viewModel.info)
    }
    // why: docs/ui.md overlays; the reader is edge to edge, so the bars keep clear of the system bars themselves
    Surface(Modifier.fillMaxSize(), color = surface, contentColor = content) {
        key(chapter.source, chapter.itemId) {
            // why: collected inside the chapter's key, so a new chapter's first frame starts from its own ViewModel's state and never draws the last chapter's
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val session by viewModel.session.collectAsStateWithLifecycle()
            ReaderChapter(
                prefs,
                player,
                together,
                state,
                session,
                events,
                chapter,
                extensions,
                device,
                onOpen = { item, startPage ->
                    player.readingStartPage = startPage
                    player.reading = item
                },
                onClose = { player.reading = null },
            )
        }
    }
}

/** The chapter the [ReaderViewModel] is made for, as the Koin parameter [comicReaderModule] reads. */
private fun readerParameters(open: ReaderOpen): ParametersDefinition = { parametersOf(open) }

/** What the reader asks of its [ReaderViewModel], as plain functions, so no composable below the destination holds the ViewModel. */
private class ChapterEvents(
    val retry: () -> Unit,
    val bookmark: (page: Int) -> Unit,
    val seen: (page: Int) -> Unit,
    val leave: (page: Int) -> Unit,
    val pagesOf: suspend (PlayItem) -> Pages?,
    val resetToDefaults: () -> Unit,
    val info: ReaderInfoEvents,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ReaderChapter(
    prefs: PrefStore,
    player: PlayerUi,
    together: WatchControls,
    state: ReaderUiState,
    session: SessionControl?,
    events: ChapterEvents,
    chapter: PlayItem,
    extensions: ExtensionRepository,
    device: DeviceState,
    onOpen: (PlayItem, Int?) -> Unit,
    onClose: () -> Unit,
) {
    val watch = rememberWatchReader(session, chapter)
    val scope = rememberCoroutineScope()
    val openChapter: (PlayItem, Int?) -> Unit = { item, start ->
        if (watch == null) onOpen(item, start) else scope.launch { watch.turn(ComicPosition(0), item) }
    }
    val load = state.load
    val ref = chapter.entry
    val series = state.series
    val seriesKnown = ref == null || series != null
    val around = state.around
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
    var info by remember { mutableStateOf(false) }
    val zones = rememberReaderPref(prefs, TapZonesPref, chapter).value
    val zonesHint = rememberTapZonesHint(prefs, zones)
    BackHandler(enabled = !settings && !info) { onClose() }

    Box(Modifier.fillMaxSize()) {
        val ready = load as? ChapterLoad.Ready
        val readMode = state.mode
        if (ready == null || readMode == null || !seriesKnown || ready.pages.images.isEmpty()) {
            val status = when (load) {
                is ChapterLoad.Failed -> Readiness.Failed(load.reason)
                ChapterLoad.Unsupported -> Readiness.Failed(LoadFailure.OTHER)
                is ChapterLoad.Ready -> if (load.pages.images.isEmpty()) Readiness.Failed(LoadFailure.NOT_FOUND) else Readiness.Loading
                ChapterLoad.Loading -> Readiness.Loading
            }
            watch.ReportReadiness(status)
        }
        when {
            ready != null && readMode != null && seriesKnown -> Pages(
                prefs,
                player,
                together,
                state.marks,
                state.imagesBlocked,
                events,
                chapter,
                ready,
                readMode,
                around,
                ends,
                watch,
                { chrome = !chrome },
                openChapter,
                onClose,
                chrome,
                workTitle,
                chapterLabel,
                settings || info,
                { info = true },
            ) { settings = true }

            load is ChapterLoad.Unsupported -> Centered { EmptyState(Icons.AutoMirrored.Outlined.MenuBook, stringResource(ReaderRes.string.reader_cannot_open)) }

            load is ChapterLoad.Failed -> if (diagnoseSourceError(load.error) != SourceErrorKind.OTHER) {
                Centered { SourceRecovery(load.error, events.retry, extensions, device) }
            } else {
                Centered {
                    Text(stringResource(ReaderRes.string.reader_chapter_failed, load.message), textAlign = TextAlign.Center)
                    Button(events.retry, Modifier.padding(top = Spacing.md)) { Text(stringResource(ReaderRes.string.reader_retry)) }
                }
            }

            else -> Centered { LoadingIndicator() }
        }
        if (ready == null) TopBar(workTitle, chapterLabel, onClose, onInfo = { info = true })
        if (ready != null && readMode != null && seriesKnown) TapZonesOverlay(zonesHint, zones, readMode)
    }
    if (settings) {
        ReaderSettings(prefs, player.platform.levels, chapter, state.mode ?: ReadingMode.PAGED_LTR, state.overridden, events.resetToDefaults, onShowZones = zonesHint::show) { settings = false }
    }
    if (info) ReaderInfo(chapter, InfoWork(series, loading = !seriesKnown), extensions, events.info, player, onClose, onDismiss = { info = false })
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

@Composable
private fun Centered(content: @Composable () -> Unit) = Column(Modifier.fillMaxSize().padding(Spacing.xl), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { content() }

@Composable
private fun Pages(
    prefs: PrefStore,
    player: PlayerUi,
    together: WatchControls,
    marks: List<Bookmark>,
    imagesBlocked: Boolean,
    events: ChapterEvents,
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
    sheetOpen: Boolean,
    openInfo: () -> Unit,
    openSettings: () -> Unit,
) {
    val actions = player.platform.pageActions
    val pages = ready.pages
    val count = pages.images.size
    val context = LocalPlatformContext.current
    val loader = remember(context) { SingletonImageLoader.get(context) }
    val scope = rememberCoroutineScope()
    val sizes = remember(pages) {
        mutableStateListOf<PageSize?>().apply {
            pages.images.forEach { add(it.layoutSize()) }
        }
    }
    val onSize = { i: Int, s: PageSize -> if (sizes.getOrNull(i) == null) sizes[i] = s }
    val gap = rememberReaderPref(prefs, PageGapPref, chapter).value
    val perScreen = rememberReaderPref(prefs, PagesPerScreenPref, chapter).value
    val fit = rememberReaderPref(prefs, PageFitPref, chapter).value
    val firstAlone = rememberReaderPref(prefs, FirstPageAlonePref, chapter).value
    val zoomStart = rememberReaderPref(prefs, ZoomStartPref, chapter).value
    val zones = rememberReaderPref(prefs, TapZonesPref, chapter).value
    val pageChip = rememberReaderPref(prefs, PageChipPref, chapter).value
    val splitWide = rememberReaderPref(prefs, SplitWidePagesPref, chapter).value
    val cropBorders = rememberReaderPref(prefs, CropBordersPref, chapter).value
    val grayscale = rememberReaderPref(prefs, GrayscalePref, chapter).value
    val invert = rememberReaderPref(prefs, InvertColorsPref, chapter).value
    val dim = rememberReaderPref(prefs, PageDimPref, chapter).value
    val fullscreen = rememberReaderPref(prefs, ReaderFullscreenPref, chapter)
    val volumeKeys = rememberReaderPref(prefs, VolumeKeysPref, chapter).value
    // why: what a request found of a page's borders; it lands from a Coil thread, so the layout is drawn again once it is known
    val cropped = remember(pages) { mutableStateMapOf<Int, PageSize>() }
    val scanned = { i: Int, scan: PageScan ->
        if (sizes.getOrNull(i) == null) sizes[i] = scan.original
        cropped[i] = scan.cropped
    }
    val snack = remember { SnackbarHostState() }
    var menu by remember { mutableStateOf<PageMenuTarget?>(null) }
    val pageActions = remember(actions) { actions.available() }
    val runAction = { action: PageAction, p: Int ->
        scope.launch {
            val png = pagePng(loader, context, pages.images[p], pages.headers, chapter.source)
            val name = pageFileName(workTitle, chapterLabel, p + 1)
            val failed = getString(ReaderRes.string.reader_page_action_failed)
            val message = when {
                png == null -> failed
                action == PageAction.SAVE -> actions.save(png, name)?.let { getString(ReaderRes.string.reader_page_saved, it) } ?: failed
                action == PageAction.SHARE -> if (actions.share(png, name)) null else failed
                else -> if (actions.copy(png, name)) getString(ReaderRes.string.reader_page_copied) else failed
            }
            message?.let { snack.showSnackbar(it) }
        }
        Unit
    }
    // why: the page in reading order the reader is on; it outlives a change of mode or window, which re-pairs the screens around it
    var page by remember { mutableIntStateOf((watch?.position?.page ?: ready.start).coerceIn(0, (count - 1).coerceAtLeast(0))) }
    var seen by remember { mutableIntStateOf(page) }
    // why: going back past a chapter's first page opens the one before it at its end, whatever the pairing or splitting of its screens turns out to be (docs/player.md)
    // why: it holds only while the reader stays on the last screen; once they leave it, a change of mode or layout keeps the page they are on
    var openedAtEnd by remember { mutableStateOf(watch == null && ready.start == LAST_PAGE) }
    var atEnd by remember { mutableStateOf(false) }

    val seenNow by rememberUpdatedState(seen)
    DisposableEffect(seen) {
        events.seen(seen)
        onDispose {}
    }
    // why: leaving inside the wait would lose the last page, so it is written once more as the chapter goes
    DisposableEffect(Unit) { onDispose { events.leave(seenNow) } }
    val next = around.next
    LaunchedEffect(next, page >= count - PRELOAD_AHEAD, imagesBlocked) {
        if (next == null || imagesBlocked || page < count - PRELOAD_AHEAD) return@LaunchedEffect
        val upcoming = events.pagesOf(next) ?: return@LaunchedEffect
        upcoming.images.take(2).forEach { loader.enqueue(pageRequest(context, it, upcoming.headers, source = next.source)) }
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
    // why: the settings and Info take the focus while open; the keys work again once they close
    DisposableEffect(sheetOpen) {
        if (!sheetOpen) focus.requestFocus()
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
                val step = volumeKeyTurn(volumeKeys, volume, player.platform.engine.state.value.playing) ?: return@onPreviewKeyEvent false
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
                    columnPreloads(context, pages, column, last, shown, drawing, colPx, chapter.source).forEach { loader.enqueue(it) }
                }
            }
            VerticalReader(pages, column, shown, drawing, gap, list, zoom, colPx, loader, onTap, onSize, onMenu, canOpen, chapter.source, { ColumnEdge(start) }) { ColumnEdge(end) }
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
                    if (viewport.width > 0) pagedPreloads(context, pages, layout, preloadScreens(layout, settled), shown, drawing, rtl, fit, viewport, chapter.source).forEach { loader.enqueue(it) }
                }
            }
            slider = layout.screenOf(page)
            sliderMax = layout.screens.size - 1
            Box(Modifier.fillMaxSize().wheelTurns(pager) { moves.turn(it) }) {
                PagedReader(pages, layout, sizes, shown, drawing, rtl, fit, zoomStart, pager, loader, { x -> onTap(x, 0.5f) }, onSize, onMenu, start, end, chapter.source)
            }
        }

        if (dim.alpha > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim.alpha)).testTag("reader-dim"))
        BrightnessDim(player.platform.levels)
        AnimatedVisibility(!chrome && pageChip, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            PageChip(stringResource(ReaderRes.string.reader_page_chip, page + 1, count))
        }
        AnimatedVisibility(chrome, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            TopBar(
                workTitle,
                chapterLabel,
                onClose,
                bookmarked = marks.any { it.positionMillis == page.toLong() },
                onBookmark = { events.bookmark(page) },
                fullscreen = fullscreen.value,
                onFullscreen = { fullscreen.set(!fullscreen.value) },
                onInfo = openInfo,
                onWatch = together.start(chapter, reader = { ReaderPosition(page, 0L) }),
                together = together,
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
                pageLabel = stringResource(CoreRes.string.reader_page_progress, page + 1, count),
                onSlide = { s -> moves.go(if (mode == ReadingMode.VERTICAL) s else layout.pageOf(s)) },
                previous = around.previous?.let { p -> { onOpen(p, LAST_PAGE) } },
                next = around.next?.let { n -> { onOpen(n, null) } },
                openSettings = openSettings,
            )
        }
        ReaderPlayer(player, rememberPref(prefs, ReaderPlayerTuckPref), chrome)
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
fun TopBar(
    workTitle: String,
    chapterLabel: String,
    onClose: () -> Unit,
    bookmarked: Boolean? = null,
    onBookmark: () -> Unit = {},
    fullscreen: Boolean? = null,
    onFullscreen: () -> Unit = {},
    onInfo: (() -> Unit)? = null,
    onWatch: (() -> Unit)? = null,
    together: WatchControls = WatchControls.None,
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
            navigationIcon = { IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(ReaderRes.string.reader_close), onClose) },
            actions = {
                if (bookmarked != null) {
                    val label = stringResource(if (bookmarked) ReaderRes.string.reader_bookmark_remove else ReaderRes.string.reader_bookmark_add)
                    Tip(label, TooltipAnchorPosition.Below) {
                        IconToggleButton(bookmarked, { onBookmark() }, Modifier.testTag("reader-bookmark")) {
                            Icon(if (bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, label)
                        }
                    }
                }
                if (fullscreen != null) {
                    IconAction(
                        if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        stringResource(if (fullscreen) ReaderRes.string.reader_fullscreen_exit else ReaderRes.string.reader_fullscreen_enter),
                        onFullscreen,
                        Modifier.testTag("reader-fullscreen"),
                    )
                }
                ReaderMore(onInfo, onWatch)
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            windowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        )
        WatchSessionChip(together, Modifier.align(Alignment.CenterHorizontally))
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
            IconAction(Icons.Default.SkipPrevious, stringResource(if (rtl) ReaderRes.string.reader_next_chapter else ReaderRes.string.reader_previous_chapter), { left?.invoke() }, enabled = left != null)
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
            IconAction(Icons.Default.SkipNext, stringResource(if (rtl) ReaderRes.string.reader_previous_chapter else ReaderRes.string.reader_next_chapter), { right?.invoke() }, enabled = right != null)
            IconAction(Icons.Default.Tune, stringResource(ReaderRes.string.reader_settings), openSettings)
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
fun PageError(error: Throwable, url: String?, retry: () -> Unit) {
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxSize().padding(Spacing.lg), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        val unsupported = unsupportedFormat(error)
        Text(stringResource(if (unsupported) ReaderRes.string.reader_format_unsupported else ReaderRes.string.reader_page_failed), textAlign = TextAlign.Center)
        Row(Modifier.padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (!unsupported) Button(retry) { Text(stringResource(ReaderRes.string.reader_retry)) }
            // why: a downloaded page is a file URI, which a browser would not show any better than the reader
            if (url != null && isWebUrl(url)) OutlinedButton({ uri.openWeb(url) }) { Text(stringResource(ReaderRes.string.reader_open_browser)) }
        }
    }
}
