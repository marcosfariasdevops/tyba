package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_reader_broken
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_reader_drm
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_reader_end
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_reader_fixed_layout
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_reader_next
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_reader_not_on_device
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_reader_unsupported
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_close
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_next_failed
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_read_next
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_retry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BOOK_TEXT_SIZE_DEFAULT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BOOK_TEXT_SIZE_STEP
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookAlignmentPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookColumnWidthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookCustomFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookHyphenationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMarginsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookNote
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPageSlice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookParagraphSpacingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookReadingPace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookReadingTimeIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookStatusBarPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextSizePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookThemePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MeasuredBlock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Run
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.annotationExportEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.bookSpreadScreens
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.bookSpreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.chapterStart
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.cyclePagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.length
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.notePreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.offsetOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.pageOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.paginate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.positionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.screenOfPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.start
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.stepBookTextSize
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlightColor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderFullscreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderOrientationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.VolumeKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.VolumeKeysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.tapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.volumeKeyTurn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookSpeechStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PrefState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.AwaitedChapter
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.InfoWork
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.Lookup
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderInfoEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.TapZonesOverlay
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.awaitedStep
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.barsFloat
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.panelSpace
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.rememberReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.rememberTapZonesHint
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.tapZoneActions
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.random.Random
import kotlin.time.TimeSource

/** Where a chapter is measured and cut into pages; null measures off the main thread, and a test swaps in one that runs at once. */
val LocalBookMeasureDispatcher = staticCompositionLocalOf<CoroutineDispatcher?> { null }

/** How long the place has to stay before it is written to history, so turning pages quickly writes once. */
private const val BOOK_PROGRESS_DEBOUNCE_MS = 1_000L

/** The share of the viewport a key press or an edge tap scrolls in the scroll flow, as in the comic reader's vertical mode. */
private const val BOOK_SCROLL_STEP = 0.75f

/** The height of the end page in the scroll column, at least. */
private val BookEndMinHeight = 320.dp

/** Maximum number of prior offsets kept in the jump-back stack. */
private const val MAX_JUMP_HISTORY = 20

private class BookDisplayPrefs(
    val style: BookStyle,
    val flow: BookFlow,
    val pagesPerScreen: PrefState<PagesPerScreen>,
    val fontSize: PrefState<Int>,
    val zones: TapZones,
    val statusBar: Boolean,
    val fullscreen: PrefState<Boolean>,
    val volumeKeys: VolumeKeys,
)

/**
 * What the reader's parts below its destination read and write through [BookReaderViewModel]: the stores of the per-work settings ([prefs]) and of the
 * imported fonts ([books]), and its events as lambdas, so none of them sees the ViewModel.
 */
class BookReaderActions(
    val prefs: PrefStore,
    val books: LocalBookRepository,
    val open: suspend (start: Int?, watchStart: ReaderPosition?) -> BookReaderLoad,
    val timeIndex: suspend (BookDocument) -> BookReadingTimeIndex,
    val recordProgress: suspend (offset: Int, length: Int, atEnd: Boolean) -> Unit,
    val keepProgress: (offset: Int, length: Int, atEnd: Boolean) -> Unit,
    val toggleBookmark: (offset: Int, length: Int) -> Unit,
    val addHighlight: (start: Int, end: Int, quote: String, color: BookHighlightColor) -> Unit,
    val setHighlightColor: (id: String, color: BookHighlightColor) -> Unit,
    val deleteHighlight: (id: String) -> Unit,
    val setHighlightNote: (id: String, note: String?) -> Unit,
    val useDefaults: () -> Unit,
    val work: suspend () -> Series?,
    val lookNext: () -> Unit,
    val info: ReaderInfoEvents,
)

private fun BookReaderViewModel.actions() = BookReaderActions(
    prefs,
    books,
    ::open,
    ::readingTimeIndex,
    ::recordProgress,
    ::keepProgress,
    ::toggleBookmark,
    ::addHighlight,
    ::setHighlightColor,
    ::deleteHighlight,
    ::setHighlightNote,
    ::useDefaults,
    ::work,
    ::lookNext,
    info,
)

/**
 * The book reader (docs/reader.md, docs/reader.md), drawn over the whole app while [PlayerUi.readingBook] is set. Opening the next entry swaps [PlayerUi.readingBook],
 * so every entry gets its own state; leaving closes it. [together] is Watch together's session and start, from App.
 */
@Composable
fun BookReaderScreen(player: PlayerUi, together: WatchControls) {
    val item = player.readingBook ?: return
    key(item.source, item.itemId) { BookEntryScreen(player, together, item) }
}

/** One open entry of the book reader, with its [viewModel]. */
// why: the reader is an overlay of App, whose owner keeps a ViewModel under its key until the app ends, so each opening takes a key of its own (saved, so a
// restored reader finds its ViewModel again) and starts from the book as it is stored. Each opening's ViewModel then stays in that owner until the app
// ends; an accepted cost (its flows stop once nothing collects them) until the readers get an owner of their own with the rest of #959
@Composable
private fun BookEntryScreen(
    player: PlayerUi,
    together: WatchControls,
    item: PlayItem,
    session: Long = rememberSaveable(item.source, item.itemId) { Random.nextLong() },
    viewModel: BookReaderViewModel = koinViewModel(key = "book-reader-${item.source}-${item.itemId}-$session", parameters = bookReaderParameters(item)),
) {
    // why: the screen stays on while a book is open, as for a comic; the next entry's reader sets it again in the same frame this one clears it
    DisposableEffect(viewModel) {
        viewModel.setReading(true)
        onDispose { viewModel.setReading(false) }
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = remember(viewModel) { viewModel.actions() }
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    BookReaderEntry(player, together, item, state, actions, extensions, device)
}

@Composable
private fun BookReaderEntry(
    player: PlayerUi,
    together: WatchControls,
    item: PlayItem,
    uiState: BookReaderUiState,
    actions: BookReaderActions,
    extensions: ExtensionRepository,
    device: DeviceState,
) {
    val prefStore = actions.prefs
    val watch = rememberWatchBook(uiState.session, item)
    val preferredFlow = rememberReaderPref(prefStore, BookFlowPref, item).value
    val flow = if (watch == null) preferredFlow else BookFlow.PAGED
    val pagesPerScreen = rememberReaderPref(prefStore, BookPagesPerScreenPref, item)
    val fontSize = rememberReaderPref(prefStore, BookTextSizePref, item)
    val zones = rememberReaderPref(prefStore, TapZonesPref, item).value
    val statusBar = rememberReaderPref(prefStore, BookStatusBarPref, item).value
    val fullscreen = rememberReaderPref(prefStore, ReaderFullscreenPref, item)
    val orientation = rememberReaderPref(prefStore, ReaderOrientationPref, item).value
    val volumeKeys = rememberReaderPref(prefStore, VolumeKeysPref, item).value
    val custom = rememberCustomFont(actions.books, rememberReaderPref(prefStore, BookCustomFontPref, item).value)
    val hyphenate = rememberReaderPref(prefStore, BookHyphenationPref, item).value && hyphenationSupported
    val style = bookStyle(
        rememberReaderPref(prefStore, BookFontPref, item).value,
        fontSize.value,
        rememberReaderPref(prefStore, BookLineSpacingPref, item).value,
        rememberReaderPref(prefStore, BookMarginsPref, item).value,
        rememberReaderPref(prefStore, BookThemePref, item).value,
        rememberReaderPref(prefStore, BookAlignmentPref, item).value,
        rememberReaderPref(prefStore, BookParagraphSpacingPref, item).value,
        rememberReaderPref(prefStore, BookColumnWidthPref, item).value,
        (custom as? CustomFont.Ready)?.family,
    )
    val windowMode = player.platform.windowMode
    DisposableEffect(windowMode, fullscreen.value) {
        if (fullscreen.value) windowMode.setImmersive(true)
        onDispose { if (fullscreen.value) windowMode.setImmersive(false) }
    }
    DisposableEffect(windowMode, orientation) {
        windowMode.setReaderOrientation(orientation)
        onDispose { windowMode.setReaderOrientation(null) }
    }
    var attempt by remember { mutableIntStateOf(0) }
    val start = remember(item) { player.readingBookStart }
    val watchStart = remember(item) { player.readingBookWatchStart }
    val load by produceState<BookReaderLoad>(BookReaderLoad.Loading, attempt) {
        value = BookReaderLoad.Loading
        val result = actions.open(start, watchStart)
        value = result
        awaitDispose { (result as? BookReaderLoad.Ready)?.book?.close() }
    }
    var pageShown by remember(watch, load) { mutableStateOf(false) }
    if (watch != null) {
        val readiness = when (load) {
            BookReaderLoad.Loading -> Readiness.Loading
            is BookReaderLoad.Ready -> if (pageShown) Readiness.Ready else Readiness.Loading
            BookReaderLoad.NotOnDevice -> Readiness.Failed(LoadFailure.NOT_FOUND)
            else -> Readiness.Failed(LoadFailure.OTHER)
        }
        WatchBookReadiness(watch, readiness)
    }
    val close = { player.readingBook = null }
    var infoOpen by remember { mutableStateOf(false) }
    val language = (load as? BookReaderLoad.Ready)?.book?.document?.language
    val prefs = BookDisplayPrefs(remember(style, language, hyphenate) { style.hyphenated(language, hyphenate) }, flow, pagesPerScreen, fontSize, zones, statusBar, fullscreen, volumeKeys)
    Surface(Modifier.fillMaxSize(), color = style.background, contentColor = style.content) {
        when (val state = load) {
            is BookReaderLoad.Ready -> BookReaderReady(player, together, item, state.book, state.startOffset, prefs, watch, uiState, actions, close, infoOpen, { infoOpen = it }) { pageShown = true }

            // why: the bar takes its own height, so it never covers the message in a short window
            else -> Column(Modifier.fillMaxSize()) {
                BackHandler { if (infoOpen) infoOpen = false else close() }
                BookTopBar(item.entry?.seriesTitle ?: item.title, null, close, onInfo = { infoOpen = true })
                Box(Modifier.weight(1f)) {
                    when (state) {
                        BookReaderLoad.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }

                        BookReaderLoad.Unsupported -> BookReaderMessage(stringResource(ReaderRes.string.book_reader_unsupported), close)

                        BookReaderLoad.NotOnDevice -> BookReaderMessage(stringResource(ReaderRes.string.book_reader_not_on_device), close)

                        is BookReaderLoad.Refused -> BookReaderMessage(stringResource(state.reason.message()), close)

                        is BookReaderLoad.Failed -> if (diagnoseSourceError(state.error) != SourceErrorKind.OTHER) {
                            BookReaderRecovery(state.error, { attempt++ }, close, extensions, device)
                        } else {
                            BookReaderMessage(state.message, close) { attempt++ }
                        }
                    }
                }
            }
        }
    }
    if (infoOpen) {
        val work by produceState(InfoWork(loading = item.entry != null), item, actions) { value = InfoWork(actions.work()) }
        ReaderInfo(item, work, extensions, actions.info, player, close, onDismiss = { infoOpen = false }, document = (load as? BookReaderLoad.Ready)?.book?.document)
    }
}

private fun BookRejection.message() = when (this) {
    BookRejection.DRM -> ReaderRes.string.book_reader_drm
    BookRejection.FIXED_LAYOUT -> ReaderRes.string.book_reader_fixed_layout
    BookRejection.TOO_LARGE, BookRejection.BROKEN, BookRejection.NOT_EPUB -> ReaderRes.string.book_reader_broken
}

/** A recognized failed open with the shared source diagnostic and action, Retry for the same open, and Close. */
@Composable
private fun BookReaderRecovery(error: Throwable, retry: () -> Unit, close: () -> Unit, extensions: ExtensionRepository, device: DeviceState) {
    Column(
        Modifier.fillMaxSize().padding(Spacing.xl).testTag("book-message"),
        verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SourceRecovery(error, retry, extensions, device)
        OutlinedButton(close) { Text(stringResource(ReaderRes.string.reader_close)) }
    }
}

/** A centred message with Close and, when there is [retry], Retry. */
@Composable
private fun BookReaderMessage(message: String, close: () -> Unit, retry: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(Spacing.xl).testTag("book-message"),
        verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // why: EmptyState fills the height it gets, which left none for the buttons under it; it takes its content's height, and scrolls when that does not fit
        EmptyState(Icons.AutoMirrored.Outlined.MenuBook, message, Modifier.weight(1f, fill = false).height(IntrinsicSize.Min))
        if (retry != null) Button(retry) { Text(stringResource(ReaderRes.string.reader_retry)) }
        OutlinedButton(close) { Text(stringResource(ReaderRes.string.reader_close)) }
    }
}

/** What the keys, the slider and edge taps do in the current flow: [turn] a page or a screen on or back, [goTo] a place. */
class BookReaderMoves {
    var turn: (Int) -> Unit = {}
    var first: () -> Unit = {}
    var last: () -> Unit = {}
    var goTo: (BookPosition) -> Unit = {}
    var follow: (BookPosition) -> Unit = {}

    /** The open chapter's own jump inside it, while its pages are on screen. */
    var local: ((BookPosition) -> Unit)? = null
}

/** What stands beside the page, or over it on a small window. */
private enum class BookPanel { SETTINGS, CONTENTS }

@OptIn(FlowPreview::class)
@Composable
private fun BookReaderReady(
    player: PlayerUi,
    together: WatchControls,
    item: PlayItem,
    book: OpenedBook,
    startOffset: Int,
    prefs: BookDisplayPrefs,
    watch: WatchBook?,
    uiState: BookReaderUiState,
    actions: BookReaderActions,
    close: () -> Unit,
    infoOpen: Boolean,
    openInfo: (Boolean) -> Unit,
    onPageShown: () -> Unit,
) {
    val doc = book.document
    val selection = remember(item, doc) { BookSelection() }
    val savedInteraction = rememberBookTextInteraction(uiState.highlights, selection)
    val saveNotes = rememberBookNotesSaver()
    var editingNote by remember(item) { mutableStateOf<BookHighlight?>(null) }
    val workTitle = item.entry?.seriesTitle ?: doc.title
    val length = doc.length
    var offset by remember { mutableIntStateOf(startOffset.coerceIn(0, length)) }
    var atEnd by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    var panel by remember { mutableStateOf<BookPanel?>(null) }
    val toggle = { which: BookPanel -> panel = which.takeIf { it != panel } }
    var searchOpen by remember { mutableStateOf(false) }
    val find = {
        panel = null
        searchOpen = true
    }
    var note by remember { mutableStateOf<BookNote?>(null) }
    val timeIndex by produceState<BookReadingTimeIndex?>(null, doc) {
        value = actions.timeIndex(doc)
    }
    val pace = remember(doc) { BookReadingPace() }
    val marks = rememberBookBookmarks(uiState.bookmarks) { at -> actions.toggleBookmark(at, length) }
    var pageProgress by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    val jumpHistory = remember { mutableStateListOf<Int>() }
    val moves = remember(watch, prefs.flow) { BookReaderMoves() }
    val speech = player.platform.bookReadAloud
    val speechState = speech?.state?.collectAsStateWithLifecycle()?.value?.let { state ->
        if (state.document === doc) state else state.copy(status = BookSpeechStatus.IDLE, sentence = null, followOffset = null)
    }
    var speechControlsOpen by remember { mutableStateOf(false) }
    val sentence = speechState?.sentence
    val followOffset = speechState?.followOffset
    val textInteraction = if (sentence == null) {
        savedInteraction
    } else {
        savedInteraction.copy(
            highlights = savedInteraction.highlights + BookTextHighlight(sentence, prefs.style.content.copy(alpha = SPEECH_SENTENCE_ALPHA)),
            followOffset = followOffset.takeIf { prefs.flow == BookFlow.SCROLL },
        )
    }
    DisposableEffect(speech, doc) { onDispose { speech?.stop(doc) } }
    DisposableEffect(followOffset, prefs.flow, watch) {
        if (followOffset != null && watch == null) moves.follow(doc.positionOf(followOffset))
        onDispose {}
    }
    DisposableEffect(speechState?.status) {
        val status = speechState?.status
        if (status != BookSpeechStatus.STARTING && status?.message() != null) speechControlsOpen = true
        onDispose {}
    }
    val uri = LocalUriHandler.current
    val zonesHint = rememberTapZonesHint(actions.prefs, prefs.zones)

    val offsetNow by rememberUpdatedState(offset)
    val atEndNow by rememberUpdatedState(atEnd)
    LaunchedEffect(actions, item) {
        snapshotFlow { offset to atEnd }.debounce(BOOK_PROGRESS_DEBOUNCE_MS).collect { (at, end) -> actions.recordProgress(at, length, end) }
    }
    // why: leaving inside the debounce would lose the last place, so it is written once more as the screen leaves, on a scope that outlives it
    DisposableEffect(actions, item) { onDispose { actions.keepProgress(offsetNow, length, atEndNow) } }

    val jumpWithHistory = { target: BookPosition ->
        val targetOffset = doc.offsetOf(target)
        if (targetOffset != offsetNow) {
            jumpHistory += offsetNow
            if (jumpHistory.size > MAX_JUMP_HISTORY) jumpHistory.removeAt(0)
        }
        pace.reset()
        moves.goTo(target)
    }
    val jumpBack = {
        if (jumpHistory.isNotEmpty()) {
            pace.reset()
            moves.goTo(doc.positionOf(jumpHistory.removeAt(jumpHistory.lastIndex)))
        }
    }

    val onLink: (Int, Run) -> Unit = remember(doc, uri, pace, moves) {
        linkAction@{ chapter: Int, run: Run ->
            val target = run.link ?: return@linkAction
            if (isWebUrl(target)) {
                pace.reset()
                uri.openWeb(target)
            } else {
                val preview = doc.notePreview(chapter, target, run.noteReference)
                if (preview != null) note = preview else bookLinkTarget(doc, chapter, target)?.let(jumpWithHistory)
            }
        }
    }
    val next = uiState.next.item
    // why: opening the book looks only a few pages on for the next entry; the rest of the way waits until its end page
    SideEffect(atEnd, uiState.next.lookup) { if (atEnd && uiState.next.lookup == Lookup.PAUSED) actions.lookNext() }
    val terms = Terms.of(ContentType.BOOK)
    val nextLabel = next?.let { n -> n.entry?.let { entryLabel(terms, it.section, it.number) } ?: n.title }
    val readNext: () -> Unit = {
        next?.let {
            if (watch == null) {
                player.readingBookStart = null
                player.readingBookWatchStart = null
                player.readingBook = it
            } else {
                watch.request { Command.Page(ReaderPosition(0, 0), it.toWire()) }
            }
        }
    }
    // why: a next entry asked for with its button before it was found opens once it is, unless the reader turned the page meanwhile
    val awaited = remember(offset) { AwaitedChapter() }
    val stepOn = awaitedStep(uiState.next, end = true, awaited, actions.lookNext) { readNext() }
    val endPage: @Composable (Modifier) -> Unit = { BookEndPage(nextLabel, uiState.next.lookup, readNext, actions.lookNext, close, it) }
    val onRead = { at: Int, end: Boolean ->
        if (panel == null && !infoOpen && note == null) {
            timeIndex?.let { pace.advance(it, at, bookReadingClock()) }
        }
        offset = at
        atEnd = end
        if (watch != null) onPageShown()
    }

    val currentChapter = doc.positionOf(offset).chapter
    val prevChapterAction: (() -> Unit)? = if (currentChapter > 0) {
        { jumpWithHistory(BookPosition(currentChapter - 1, 0)) }
    } else {
        null
    }
    val nextChapterAction: (() -> Unit)? = when {
        currentChapter < doc.chapters.lastIndex -> {
            { jumpWithHistory(BookPosition(currentChapter + 1, 0)) }
        }

        else -> stepOn
    }

    val handleEscape = {
        when {
            selection.active -> selection.clear()
            searchOpen -> searchOpen = false
            note != null -> note = null
            infoOpen -> openInfo(false)
            panel != null -> panel = null
            prefs.fullscreen.value -> prefs.fullscreen.set(false)
            else -> close()
        }
    }
    BackHandler { handleEscape() }

    val rtl = prefs.flow == BookFlow.PAGED && doc.rightToLeft
    val focus = remember { FocusRequester() }
    // why: a panel takes the focus while it is open, and the keys turn pages again once it closes
    DisposableEffect(panel, searchOpen, note != null, speechControlsOpen, infoOpen) {
        if (panel == null && !searchOpen && note == null && !speechControlsOpen && !infoOpen) focus.requestFocus() else pace.reset()
        onDispose {}
    }
    val tapMode = when {
        prefs.flow == BookFlow.SCROLL -> ReadingMode.VERTICAL
        rtl -> ReadingMode.PAGED_RTL
        else -> ReadingMode.PAGED_LTR
    }
    val onZoom = { delta: Int -> prefs.fontSize.set(stepBookTextSize(prefs.fontSize.value, delta)) }
    Box(
        Modifier.fillMaxSize().tapZoneActions({ moves.turn(it) }, { chrome = !chrome }).focusRequester(focus).focusable().onPreviewKeyEvent { e ->
            if (searchOpen) return@onPreviewKeyEvent false
            val volume = when (e.key) {
                Key.VolumeUp -> true
                Key.VolumeDown -> false
                else -> null
            }
            if (volume != null) {
                // why: both edges of the key are taken, or the system would still adjust the volume on the release
                val step = volumeKeyTurn(prefs.volumeKeys, volume, player.platform.engine.state.value.playing) ?: return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyDown) moves.turn(step)
                return@onPreviewKeyEvent true
            }
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val action = bookKeyAction(e.key, e.isCtrlPressed || e.isMetaPressed, e.isShiftPressed, e.isAltPressed, rtl) ?: return@onPreviewKeyEvent false
            when (action) {
                BookKeyAction.NEXT_PAGE -> moves.turn(1)

                BookKeyAction.PREV_PAGE -> moves.turn(-1)

                BookKeyAction.FIRST_PAGE -> {
                    pace.reset()
                    moves.first()
                }

                BookKeyAction.LAST_PAGE -> {
                    pace.reset()
                    moves.last()
                }

                BookKeyAction.NEXT_CHAPTER -> nextChapterAction?.invoke()

                BookKeyAction.PREV_CHAPTER -> prevChapterAction?.invoke()

                BookKeyAction.FONT_INCREASE -> onZoom(BOOK_TEXT_SIZE_STEP)

                BookKeyAction.FONT_DECREASE -> onZoom(-BOOK_TEXT_SIZE_STEP)

                BookKeyAction.FONT_RESET -> prefs.fontSize.set(BOOK_TEXT_SIZE_DEFAULT)

                BookKeyAction.FIND -> find()

                BookKeyAction.TOGGLE_FULLSCREEN -> prefs.fullscreen.set(!prefs.fullscreen.value)

                BookKeyAction.TOGGLE_TOC -> toggle(BookPanel.CONTENTS)

                BookKeyAction.TOGGLE_BOOKMARK -> marks.toggle(offsetNow)

                BookKeyAction.TOGGLE_SETTINGS -> toggle(BookPanel.SETTINGS)

                BookKeyAction.CYCLE_SPREAD -> if (prefs.flow == BookFlow.PAGED) prefs.pagesPerScreen.set(cyclePagesPerScreen(prefs.pagesPerScreen.value))

                BookKeyAction.TOGGLE_CHROME -> chrome = !chrome

                BookKeyAction.JUMP_BACK -> jumpBack()

                BookKeyAction.ESCAPE -> handleEscape()
            }
            true
        },
    ) {
        Box(
            // why: the page is read, not pointed at; its tap zones turn pages like the arrow keys, so the pointer stays an arrow
            Modifier.fillMaxSize().pointerHoverIcon(PointerIcon.Default).pointerInput(prefs.zones, tapMode, moves) {
                detectTapGestures { at ->
                    // why: the page stays in use beside an open panel, so a tap on it gives it the keys back
                    focus.requestFocus()
                    when (tapAction(prefs.zones, tapMode, at.x / size.width, at.y / size.height)) {
                        TapAction.MENU -> chrome = !chrome
                        TapAction.NEXT -> moves.turn(1)
                        TapAction.PREVIOUS -> moves.turn(-1)
                    }
                }
            },
        ) {
            CompositionLocalProvider(LocalBookTextInteraction provides textInteraction) {
                if (prefs.flow == BookFlow.SCROLL) {
                    BookScrollMode(book, prefs.style, prefs.statusBar, offset, moves, onLink, onRead, endPage, item.source)
                } else {
                    key(watch) {
                        BookPagedMode(
                            book, prefs.style, prefs.pagesPerScreen.value, prefs.statusBar, offset, rtl, moves, onLink, onRead,
                            onPageProgress = { pageProgress = it },
                            onZoom = onZoom,
                            endPage = endPage,
                            watch = watch,
                            readNext = readNext,
                            source = item.source,
                        )
                    }
                }
            }
        }
        val chapterTitle = doc.chapters.getOrNull(currentChapter)?.title?.takeIf { it != workTitle }
        // why: a book from a file is one entry of its own, whose number says nothing
        val entryLabel = item.entry?.takeIf { item.source != LOCAL_SOURCE }?.let { entryLabel(terms, it.section, it.number) }
        val remaining = timeIndex?.remaining(offset, pace.wordsPerMinute)
        val beside = panelSpace(panel != null)
        // why: a start made anew at each turn of the page would draw the top bar again with it
        val watchStart = remember(together, item, doc) {
            together.start(item, reader = {
                val section = doc.positionOf(offsetNow).chapter
                ReaderPosition(section, (offsetNow - doc.chapterStart(section)).toLong())
            })
        }
        AnimatedVisibility(!chrome && prefs.statusBar, Modifier.align(Alignment.BottomCenter).padding(end = beside), enter = fadeIn(), exit = fadeOut()) {
            val range = if (prefs.flow == BookFlow.PAGED) pageProgress?.let { it.first to it.second } else null
            val totalPages = if (prefs.flow == BookFlow.PAGED) pageProgress?.third ?: 0 else 0
            BookStatusBar(chapterTitle, range, totalPages, bookPercent(offset, length), prefs.style.content, remaining)
        }
        AnimatedVisibility(chrome && !selection.active, Modifier.align(Alignment.TopCenter).padding(end = beside), enter = fadeIn(), exit = fadeOut()) {
            BookTopBar(
                workTitle,
                chapterTitle,
                close,
                entryLabel = entryLabel,
                canJumpBack = jumpHistory.isNotEmpty(),
                onJumpBack = jumpBack,
                fullscreen = prefs.fullscreen.value,
                onFullscreen = { prefs.fullscreen.set(!prefs.fullscreen.value) },
                onReadAloud = { speechControlsOpen = true }.takeIf { speech != null },
                onFind = find,
                bookmarked = marks.onPage(offsetNow),
                onBookmark = { marks.toggle(offsetNow) },
                onInfo = { openInfo(true) },
                onWatch = watchStart,
                together = together,
                beside = beside,
            )
        }
        AnimatedVisibility(chrome, Modifier.align(Alignment.BottomCenter).padding(end = beside), enter = fadeIn(), exit = fadeOut()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (remaining != null && remaining.chapterMinutes > 0 && barsFloat()) BookTimeLeft(remaining.chapterMinutes)
                BookBottomBar(
                    offset,
                    length,
                    rtl,
                    { jumpWithHistory(doc.positionOf(it)) },
                    onToc = { toggle(BookPanel.CONTENTS) },
                    onSettings = { toggle(BookPanel.SETTINGS) },
                    onPreviousChapter = prevChapterAction,
                    onNextChapter = nextChapterAction,
                )
            }
        }
        if (selection.active) {
            BookSelectionActions(actions, doc, selection, Modifier.align(Alignment.TopCenter).padding(end = beside)) { row ->
                selection.clear()
                editingNote = row
            }
        }
        TapZonesOverlay(zonesHint, prefs.zones, tapMode)
        Box(Modifier.matchParentSize().padding(end = beside)) { ReaderPlayer(player, rememberPref(actions.prefs, ReaderPlayerTuckPref), chrome, teach = !zonesHint.visible) }
        if (searchOpen) {
            BookSearch(
                doc,
                onDismiss = { searchOpen = false },
                onPick = {
                    chrome = true
                    jumpWithHistory(doc.positionOf(it))
                },
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
    if (speechControlsOpen && speech != null && speechState != null) {
        BookSpeechControls(
            speechState,
            onPlay = { speech.play(doc, item.entry?.seriesTitle ?: doc.title, item, offsetNow) },
            onPause = speech::pause,
            onStop = { speech.stop(doc) },
            onSpeed = speech::setSpeed,
            onTimer = speech::setTimer,
            onClose = { speechControlsOpen = false },
        )
    }
    if (panel == BookPanel.SETTINGS) {
        BookSettingsSheet(item, actions.prefs, actions.books, uiState.overridden, actions.useDefaults, onShowZones = zonesHint::show, sessionPaged = watch != null) { panel = null }
    }
    if (panel == BookPanel.CONTENTS) {
        val highlights = uiState.highlights
        val rows = bookBookmarkRows(doc, marks.marks.value, length)
        BookTocSheet(
            doc.toc,
            doc.positionOf(offset),
            jumpWithHistory,
            onDismiss = { panel = null },
            bookmarks = rows,
            onPickBookmark = { jumpWithHistory(doc.positionOf(it.offset)) },
            startOnBookmarks = doc.toc.isEmpty(),
        ) { closeSheet ->
            BookNotesList(
                highlights,
                onPick = { row -> closeSheet { jumpWithHistory(doc.positionOf(row.startOffset)) } },
                onEdit = { row -> closeSheet { editingNote = row } },
                onExport = { format -> saveNotes(format, doc.annotationExportEntries(workTitle, highlights)) },
            )
        }
    }
    editingNote?.let { row ->
        BookNoteEditor(
            row,
            onSave = { note ->
                editingNote = null
                actions.setHighlightNote(row.id, note)
            },
            onDismiss = { editingNote = null },
        )
    }
    note?.let { preview ->
        BookNoteSheet(
            preview.text,
            onOpen = {
                note = null
                jumpWithHistory(preview.position)
            },
            onDismiss = { note = null },
        )
    }
}

/** Opacity of the sentence being read aloud, over the text color. */
private const val SPEECH_SENTENCE_ALPHA = 0.18f

// why: tests swap the clock so the pace can be driven without waiting in real time
var bookReadingClock: () -> Long = TimeSource.Monotonic.markNow().let { start -> { start.elapsedNow().inWholeMilliseconds } }

/**
 * Where a link's [target] leads in [doc]: the chapter whose href is the part before `#` (the chapter [current] when that is empty) and the block
 * its anchor names. Null for a target that is not in the book.
 */
fun bookLinkTarget(doc: BookDocument, current: Int, target: String): BookPosition? {
    val href = target.substringBefore('#')
    val fragment = target.substringAfter('#', "")
    val chapter = if (href.isEmpty()) current else doc.chapters.indexOfFirst { it.href == href }
    val found = doc.chapters.getOrNull(chapter) ?: return null
    return BookPosition(chapter, found.anchors[fragment] ?: 0)
}

/** The page after the last one (docs/player.md: a stop, never automatic): the next entry to read, the end of the book, or that the [lookup] of the entry failed, which [look] repeats. */
@Composable
private fun BookEndPage(nextLabel: String?, lookup: Lookup, readNext: () -> Unit, look: () -> Unit, close: () -> Unit, modifier: Modifier) {
    Column(
        modifier.padding(Spacing.xl).testTag("book-end"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
    ) {
        when {
            nextLabel != null -> {
                Text(stringResource(ReaderRes.string.book_reader_next, nextLabel), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Button(readNext) { Text(stringResource(ReaderRes.string.reader_read_next)) }
            }

            lookup == Lookup.KNOWN -> {
                Text(stringResource(ReaderRes.string.book_reader_end), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                OutlinedButton(close) { Text(stringResource(ReaderRes.string.reader_close)) }
            }

            lookup == Lookup.FAILED -> {
                Text(stringResource(ReaderRes.string.reader_next_failed), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Button(look) { Text(stringResource(ReaderRes.string.reader_retry)) }
            }

            else -> LoadingIndicator()
        }
    }
}

/** Where a chapter opens: at a place in it, or at its first or last page (after a turn across the chapter's edge). */
private sealed interface BookLanding {
    data class At(val block: Int, val char: Int) : BookLanding

    data object First : BookLanding

    data object Last : BookLanding
}

/** One chapter measured and cut into pages for one window, spread mode and style; [chapter], [widthPx], [heightPx], [spread] and [style] say what it is valid for. */
class BookPagedLayout(
    val chapter: Int,
    val widthPx: Int,
    val heightPx: Int,
    val spread: Boolean,
    val style: BookStyle,
    val measured: List<MeasuredBlock>,
    val pages: List<BookPageSlice>,
) {
    fun screenStart(screen: BookScreen): BookPosition {
        val (block, char) = pages[screen.firstPage].start(measured)
        return BookPosition(chapter, block, char)
    }
}

@Composable
private fun BookPagedMode(
    book: OpenedBook,
    style: BookStyle,
    perScreen: PagesPerScreen,
    statusBar: Boolean,
    offset: Int,
    rtl: Boolean,
    moves: BookReaderMoves,
    onLink: (Int, Run) -> Unit,
    onRead: (Int, Boolean) -> Unit,
    onPageProgress: (Triple<Int, Int, Int>?) -> Unit,
    onZoom: (Int) -> Unit,
    endPage: @Composable (Modifier) -> Unit,
    watch: WatchBook?,
    readNext: () -> Unit,
    source: String? = null,
    measureDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    val doc = book.document
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val measureOn = LocalBookMeasureDispatcher.current ?: measureDispatcher
    val session = watch?.control?.state?.collectAsStateWithLifecycle()?.value
    val target = session?.let { doc.sessionBookPosition(it) }
    var localChapter by remember { mutableIntStateOf(doc.positionOf(offset).chapter) }
    var landing by remember { mutableStateOf<BookLanding>(doc.positionOf(offset).let { BookLanding.At(it.block, it.char) }) }
    val chapter = target?.chapter ?: localChapter
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val topInset = with(density) { bars.getTop(this).toDp() }
    val bottomInset = with(density) { bars.getBottom(this).toDp() }
    val statusReserve = if (statusBar) BookStatusBarHeight else 0.dp
    val pageTop = bookPageTopPadding(style, topInset)
    val pageBottom = bookPageBottomPadding(style, bottomInset, statusReserve)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val expanded = paneSizeClass(maxWidth).atLeastExpanded
        val landscape = maxWidth > maxHeight
        val spread = bookSpreads(BookFlow.PAGED, perScreen, expanded, landscape)
        val widthPx = bookColumnWidthPx(constraints.maxWidth, style, density, spread)
        val topPx = with(density) { pageTop.roundToPx() }
        val bottomPx = with(density) { pageBottom.roundToPx() }
        val heightPx = (constraints.maxHeight - topPx - bottomPx).coerceAtLeast(1)
        suspend fun measure(index: Int): BookPagedLayout {
            val entry = doc.chapters[index]
            return withContext(measureOn) {
                val measured = measureChapter(entry, style, measurer, widthPx, heightPx.toFloat(), density)
                BookPagedLayout(index, widthPx, heightPx, spread, style, measured, paginate(measured, heightPx.toFloat()))
            }
        }
        val current = doc.chapters.getOrNull(chapter)
        val layout by produceState<BookPagedLayout?>(null, doc, chapter, widthPx, heightPx, spread, style) {
            value = if (current == null) null else measure(chapter)
        }
        SideEffect {
            moves.goTo = { p ->
                val local = moves.local
                when {
                    p.chapter == chapter && local != null -> local(p)

                    watch == null -> {
                        landing = BookLanding.At(p.block, p.char)
                        localChapter = p.chapter
                    }

                    else -> watch.jump(doc, p, rtl, ::measure)
                }
            }
            moves.follow = moves.goTo
        }
        val ready = layout?.takeIf {
            it.chapter == chapter && it.widthPx == widthPx && it.heightPx == heightPx && it.spread == spread && it.style == style
        }
        when {
            current == null -> {
                onPageProgress(null)
                if (watch != null) SideEffect { onRead(doc.length, true) }
                endPage(Modifier.fillMaxSize())
            }

            ready == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }

            else -> key(ready) {
                BookPager(
                    book, ready, pageTop, pageBottom, landing, rtl, moves, onLink, onRead, onPageProgress, onZoom, endPage,
                    watch = watch,
                    target = target,
                    onPlace = { block, char -> landing = BookLanding.At(block, char) },
                    onLeave = { forward ->
                        val neighbour = chapter + if (forward) 1 else -1
                        val entry = doc.chapters.getOrNull(neighbour)
                        if (watch == null) {
                            landing = if (forward) BookLanding.First else BookLanding.Last
                            localChapter = neighbour
                        } else if (entry != null) {
                            moves.goTo(entry.edgePosition(neighbour, forward))
                        } else if (forward) {
                            readNext()
                        }
                    },
                    source = source,
                )
            }
        }
    }
}

@Composable
private fun BookPager(
    book: OpenedBook,
    layout: BookPagedLayout,
    pageTop: Dp,
    pageBottom: Dp,
    landing: BookLanding,
    rtl: Boolean,
    moves: BookReaderMoves,
    onLink: (Int, Run) -> Unit,
    onRead: (Int, Boolean) -> Unit,
    onPageProgress: (Triple<Int, Int, Int>?) -> Unit,
    onZoom: (Int) -> Unit,
    endPage: @Composable (Modifier) -> Unit,
    watch: WatchBook?,
    target: BookPosition?,
    onPlace: (Int, Int) -> Unit,
    onLeave: (Boolean) -> Unit,
    source: String? = null,
) {
    val doc = book.document
    val chapter = layout.chapter
    val pages = layout.pages
    val screens = remember(pages, layout.spread, rtl) { bookSpreadScreens(pages.size, layout.spread, rtl) }
    // why: a screen before the first and one after the last stand for the neighbouring chapters; the first chapter has no screen before, so a swipe back stops there
    val lead = if (chapter > 0) 1 else 0
    val lastChapter = chapter >= doc.chapters.lastIndex
    val count = lead + screens.size + 1
    val firstPage = when (landing) {
        is BookLanding.At -> pages.pageOf(layout.measured, landing.block, landing.char)
        BookLanding.First -> 0
        BookLanding.Last -> pages.lastIndex
    }
    val firstScreen = target?.let { watchScreenOf(it, layout.measured, pages, screens) } ?: screens.screenOfPage(firstPage)
    val pager = rememberPagerState(initialPage = (lead + firstScreen).coerceIn(0, count - 1)) { count }
    val scope = rememberCoroutineScope()
    val readNow by rememberUpdatedState(onRead)
    val pageProgressNow by rememberUpdatedState(onPageProgress)
    val placeNow by rememberUpdatedState(onPlace)
    val leaveNow by rememberUpdatedState(onLeave)
    LaunchedEffect(pager, watch) {
        snapshotFlow {
            val settled = pager.settledPage
            settled.takeIf { watch == null || pager.layoutInfo.visiblePagesInfo.any { it.index == settled } }
        }.filterNotNull().collect { settled ->
            val i = settled - lead
            when {
                i < 0 -> leaveNow(false)

                i >= screens.size -> {
                    pageProgressNow(null)
                    if (lastChapter) readNow(doc.length, true) else leaveNow(true)
                }

                else -> {
                    val screen = screens[i]
                    val position = layout.screenStart(screen)
                    placeNow(position.block, position.char)
                    pageProgressNow(Triple(screen.firstPage + 1, screen.lastPage + 1, pages.size))
                    readNow(doc.offsetOf(position), lastChapter && screen.lastPage == pages.lastIndex)
                }
            }
        }
    }
    if (watch == null) {
        SideEffect {
            moves.turn = { d -> scope.launch { pager.animateScrollToPage((pager.currentPage + d).coerceIn(0, count - 1)) } }
            moves.first = { scope.launch { pager.scrollToPage(lead) } }
            moves.last = { scope.launch { pager.scrollToPage(lead + screens.lastIndex.coerceAtLeast(0)) } }
            moves.local = { p ->
                val screen = lead + screens.screenOfPage(pages.pageOf(layout.measured, p.block, p.char))
                if (screen != pager.settledPage || pager.isScrollInProgress) scope.launch { pager.scrollToPage(screen) }
            }
        }
        DisposableEffect(pager) { onDispose { moves.local = null } }
    } else {
        WatchBookPager(watch, doc, pager, layout, screens, lead, target, moves, onLeave)
    }
    val pagePadding = Modifier.padding(top = pageTop, bottom = pageBottom)
    val swipeTurn = rememberUpdatedState<(Int) -> Unit> { moves.turn(it) }
    val swipe = if (watch == null) Modifier else Modifier.watchBookSwipe(rtl, swipeTurn)
    HorizontalPager(
        pager,
        Modifier.fillMaxSize().then(swipe).bookWheelTurns(pager, { moves.turn(it) }, onZoom).testTag("book-pager"),
        reverseLayout = rtl,
        userScrollEnabled = watch == null,
    ) { index ->
        val i = index - lead
        when {
            i in screens.indices -> {
                val screen = screens[i]
                if (layout.spread) {
                    BookSpreadPage(
                        book,
                        doc.chapters[chapter],
                        layout.measured,
                        screen.left?.let(pages::getOrNull),
                        screen.right?.let(pages::getOrNull),
                        layout.style,
                        { run -> onLink(chapter, run) },
                        pagePadding,
                        source = source,
                    )
                } else {
                    BookPage(book, doc.chapters[chapter], layout.measured, pages[screen.firstPage], layout.style, { run -> onLink(chapter, run) }, pagePadding, source = source)
                }
            }

            i >= screens.size && lastChapter -> endPage(Modifier.fillMaxSize())

            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        }
    }
}

/** The first item index of each chapter in the scroll column, and the number of blocks last; chapters without blocks share their successor's index. */
private fun BookDocument.blockStarts(): IntArray {
    val starts = IntArray(chapters.size + 1)
    for (i in chapters.indices) starts[i + 1] = starts[i] + chapters[i].blocks.size
    return starts
}

/** The chapter that owns column item [index]. */
private fun IntArray.chapterOfItem(index: Int): Int {
    var lo = 0
    var hi = size - 2
    while (lo < hi) {
        val mid = (lo + hi + 1) ushr 1
        if (this[mid] <= index) lo = mid else hi = mid - 1
    }
    return lo.coerceAtLeast(0)
}

@Composable
private fun BookScrollMode(
    book: OpenedBook,
    style: BookStyle,
    statusBar: Boolean,
    offset: Int,
    moves: BookReaderMoves,
    onLink: (Int, Run) -> Unit,
    onRead: (Int, Boolean) -> Unit,
    endPage: @Composable (Modifier) -> Unit,
    source: String? = null,
) {
    val doc = book.document
    val starts = remember(doc) { doc.blockStarts() }
    val total = starts.last()
    fun indexOf(p: BookPosition): Int = if (doc.chapters.isEmpty()) 0 else (starts[doc.clampedChapter(p.chapter)] + p.block).coerceIn(0, total)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = remember { indexOf(doc.positionOf(offset)) })
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val topInset = with(density) { bars.getTop(this).toDp() }
    val bottomInset = with(density) { bars.getBottom(this).toDp() }
    val layouts = remember(doc, style) { mutableStateMapOf<Int, TextLayoutResult>() }
    var jumpJob by remember { mutableStateOf<Job?>(null) }
    fun itemTopGapPx(index: Int, chapter: Int, block: Int): Int = with(density) {
        val gap = if (index == starts[chapter] && chapter > 0) style.paragraphGap * CHAPTER_BREAK_GAPS else 0.dp
        gap.roundToPx() + style.gapBefore(doc.chapters[chapter].blocks[block]).roundToPx()
    }
    val readNow by rememberUpdatedState(onRead)
    LaunchedEffect(list, doc, style, density) {
        snapshotFlow {
            val info = list.layoutInfo
            val visible = info.visibleItemsInfo
            val first = visible.firstOrNull()
            val at = when {
                first == null || doc.chapters.isEmpty() -> 0

                first.index >= total -> doc.length

                else -> {
                    val chapter = starts.chapterOfItem(first.index)
                    val block = first.index - starts[chapter]
                    val item = doc.chapters[chapter].blocks[block]
                    // why: the drawn text of a list item starts with its marker; a position counts only the block's own text
                    val into = layouts[first.index]?.let { layout ->
                        val y = list.firstVisibleItemScrollOffset - itemTopGapPx(first.index, chapter, block)
                        item.canonicalOffset(layout.getLineStart(layout.getLineForVerticalPosition(y.toFloat())))
                    } ?: 0
                    doc.offsetOf(BookPosition(chapter, block, into))
                }
            }
            val end = visible.any { it.index >= total } || visible.any { it.index == total - 1 && it.offset + it.size <= info.viewportEndOffset }
            at to end
        }.collect { (at, end) -> readNow(at, end) }
    }
    SideEffect {
        moves.turn = { d -> scope.launch { list.animateScrollBy(list.layoutInfo.viewportSize.height * BOOK_SCROLL_STEP * d) } }
        moves.first = { scope.launch { list.scrollToItem(0) } }
        moves.last = { scope.launch { list.scrollToItem(total) } }
        moves.follow = { p ->
            val index = indexOf(p)
            if (list.layoutInfo.visibleItemsInfo.none { it.index == index }) moves.goTo(p)
        }
        moves.goTo = { p ->
            jumpJob?.cancel()
            jumpJob = scope.launch {
                val index = indexOf(p)
                list.scrollToItem(index)
                val chapter = doc.clampedChapter(p.chapter)
                val block = doc.chapters.getOrNull(chapter)?.blocks?.getOrNull(p.block)
                if (p.char > 0 && index < total && block != null && block.length > 1) {
                    val layout = snapshotFlow { layouts[index] }.filterNotNull().first()
                    val line = layout.getLineForOffset(block.drawnOffset(p.char).coerceAtMost(layout.layoutInput.text.length))
                    val y = layout.getLineTop(line).toInt() + itemTopGapPx(index, chapter, p.block)
                    list.scrollToItem(index, y)
                }
            }
        }
    }
    val topPadding = bookPageTopPadding(style, topInset)
    val bottomPadding = bookPageBottomPadding(style, bottomInset, if (statusBar) BookStatusBarHeight else 0.dp)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("book-scroll"),
            list,
            contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
        ) {
            items(total, key = { i ->
                val chapter = starts.chapterOfItem(i)
                (chapter.toLong() shl BLOCK_KEY_SHIFT) or (i - starts[chapter]).toLong()
            }) { i ->
                val chapter = starts.chapterOfItem(i)
                val block = i - starts[chapter]
                // why: a chapter break is a larger gap before the chapter's first block
                val gap = if (block == 0 && chapter > 0) style.paragraphGap * CHAPTER_BREAK_GAPS else 0.dp
                DisposableEffect(layouts, i) { onDispose { layouts.remove(i) } }
                BookBlock(
                    book,
                    doc.chapters[chapter].blocks[block],
                    style,
                    { run -> onLink(chapter, run) },
                    Modifier.padding(top = gap),
                    blockStart = doc.offsetOf(BookPosition(chapter, block)),
                    onTextLayout = { layouts[i] = it },
                    source = source,
                )
            }
            item(key = -1L) { endPage(Modifier.fillMaxWidth().heightIn(min = BookEndMinHeight)) }
        }
        ListScrollbar(list, Modifier.align(Alignment.CenterEnd))
    }
}

private const val BLOCK_KEY_SHIFT = 32
private const val CHAPTER_BREAK_GAPS = 4
