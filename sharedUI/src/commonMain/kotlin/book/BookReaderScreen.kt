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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMarginsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookNotOnDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPageSlice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextSizePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookThemePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MeasuredBlock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.length
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.offsetOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.openBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.pageOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.paginate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.positionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.start
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.nextEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.nextUnreadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.recordBookProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.resumeOffset
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedui.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.TapZonesOverlay
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.rememberReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.rememberTapZonesHint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_reader_broken
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_reader_drm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_reader_end
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_reader_fixed_layout
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_reader_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_reader_not_on_device
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_reader_unsupported
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_read_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_retry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Where a chapter is measured and cut into pages; null measures off the main thread, and a test swaps in one that runs at once. */
internal val LocalBookMeasureDispatcher = staticCompositionLocalOf<CoroutineDispatcher?> { null }

/** What opening the book came to. */
private sealed interface BookReaderLoad {
    data object Loading : BookReaderLoad

    class Ready(val book: OpenedBook, val startOffset: Int) : BookReaderLoad

    data object Unsupported : BookReaderLoad

    data object NotOnDevice : BookReaderLoad

    class Refused(val reason: BookRejection) : BookReaderLoad

    class Failed(val message: String) : BookReaderLoad
}

/** How long the place has to stay before it is written to history, so turning pages quickly writes once. */
private const val BOOK_PROGRESS_DEBOUNCE_MS = 1_000L

/** The share of the viewport a key press or an edge tap scrolls in the scroll flow, as in the comic reader's vertical mode. */
private const val BOOK_SCROLL_STEP = 0.75f

/** The height of the end page in the scroll column, at least. */
private val BookEndMinHeight = 320.dp

/**
 * The book reader (ADR 0124), drawn over the whole app while [PlayerUi.readingBook] is set. Opening the next entry swaps [PlayerUi.readingBook],
 * so every entry gets its own state; leaving closes it.
 */
@Composable
internal fun BookReaderScreen(player: PlayerUi) {
    val item = player.readingBook ?: return
    val library = player.library
    // why: the screen stays on while a book is open, as for a comic; one flag for the whole reader
    DisposableEffect(library) {
        library.reading.value = true
        onDispose { library.reading.value = false }
    }
    key(item.source, item.itemId) { BookReaderEntry(player, item) }
}

@Composable
private fun BookReaderEntry(player: PlayerUi, item: PlayItem) {
    val library = player.library
    val flow = rememberReaderPref(library, BookFlowPref, item).value
    val zones = rememberReaderPref(library, TapZonesPref, item).value
    val style = bookStyle(
        rememberReaderPref(library, BookFontPref, item).value,
        rememberReaderPref(library, BookTextSizePref, item).value,
        rememberReaderPref(library, BookLineSpacingPref, item).value,
        rememberReaderPref(library, BookMarginsPref, item).value,
        rememberReaderPref(library, BookThemePref, item).value,
    )
    var attempt by remember { mutableIntStateOf(0) }
    val load by produceState<BookReaderLoad>(BookReaderLoad.Loading, attempt) {
        value = BookReaderLoad.Loading
        val result = openForReading(library, item)
        value = result
        awaitDispose { (result as? BookReaderLoad.Ready)?.book?.close() }
    }
    val close = { player.readingBook = null }
    BackHandler { close() }
    Surface(Modifier.fillMaxSize(), color = style.background, contentColor = style.content) {
        when (val state = load) {
            BookReaderLoad.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
            is BookReaderLoad.Ready -> BookReaderReady(player, item, state.book, state.startOffset, style, flow, zones, close)
            BookReaderLoad.Unsupported -> BookReaderMessage(stringResource(Res.string.book_reader_unsupported), close)
            BookReaderLoad.NotOnDevice -> BookReaderMessage(stringResource(Res.string.book_reader_not_on_device), close)
            is BookReaderLoad.Refused -> BookReaderMessage(stringResource(state.reason.message()), close)
            is BookReaderLoad.Failed -> BookReaderMessage(state.message, close) { attempt++ }
        }
    }
}

private fun BookRejection.message() = when (this) {
    BookRejection.DRM -> Res.string.book_reader_drm
    BookRejection.FIXED_LAYOUT -> Res.string.book_reader_fixed_layout
    BookRejection.TOO_LARGE, BookRejection.BROKEN, BookRejection.NOT_EPUB -> Res.string.book_reader_broken
}

private suspend fun openForReading(library: Library, item: PlayItem): BookReaderLoad = try {
    val book = library.openBook(item.source, item.itemId, title = item.title)
    BookReaderLoad.Ready(book, library.resumeOffset(item))
} catch (e: CancellationException) {
    throw e
} catch (ignored: BookUnsupported) {
    BookReaderLoad.Unsupported
} catch (ignored: BookNotOnDevice) {
    BookReaderLoad.NotOnDevice
} catch (e: BookRejected) {
    BookReaderLoad.Refused(e.reason)
} catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
    // why: the failure is reported, never fatal here; CancellationException is rethrown above
    BookReaderLoad.Failed(e.errorText())
}

/** A centred message with Close and, when there is [retry], Retry. */
@Composable
private fun BookReaderMessage(message: String, close: () -> Unit, retry: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(Spacing.xl).testTag("book-message"),
        verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyState(Icons.AutoMirrored.Outlined.MenuBook, message)
        if (retry != null) Button(retry) { Text(stringResource(Res.string.reader_retry)) }
        OutlinedButton(close) { Text(stringResource(Res.string.reader_close)) }
    }
}

/** What the keys, the slider and edge taps do in the current flow: [turn] a page or a screen on or back, [goTo] a place. */
private class BookReaderMoves {
    var turn: (Int) -> Unit = {}
    var first: () -> Unit = {}
    var last: () -> Unit = {}
    var goTo: (BookPosition) -> Unit = {}

    /** The open chapter's own jump inside it, while its pages are on screen. */
    var local: ((BookPosition) -> Unit)? = null
}

/** The next entry of [item]'s work, or null: none for a book on this device and none when the lookup fails. */
@Composable
private fun rememberNextBookEntry(library: Library, item: PlayItem): PlayItem? {
    val ref = item.entry
    val skipRead = rememberReaderPref(library, SkipReadPref, item).value
    val next by produceState<PlayItem?>(null, ref, skipRead) {
        value = if (ref == null || item.source == LOCAL_SOURCE) {
            null
        } else {
            bookNeighbour { if (skipRead) library.nextUnreadEntry(item.source, ref, item.itemId) else library.nextEntry(item.source, ref, item.itemId) }?.toPlayItem(item.source)
        }
    }
    return next
}

private suspend fun <T> bookNeighbour(find: suspend () -> T?): T? = try {
    find()
} catch (e: CancellationException) {
    throw e
} catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
    // why: the failure is reported, never fatal here; CancellationException is rethrown above
    println("(tyba.reader) book entry lookup failed: ${e.errorText()}")
    null
}

@OptIn(FlowPreview::class)
@Composable
private fun BookReaderReady(
    player: PlayerUi,
    item: PlayItem,
    book: OpenedBook,
    startOffset: Int,
    style: BookStyle,
    flow: BookFlow,
    zones: TapZones,
    close: () -> Unit,
) {
    val library = player.library
    val doc = book.document
    val length = doc.length
    var offset by remember { mutableIntStateOf(startOffset.coerceIn(0, length)) }
    var atEnd by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    var settingsOpen by remember { mutableStateOf(false) }
    var tocOpen by remember { mutableStateOf(false) }
    val moves = remember { BookReaderMoves() }
    val uri = LocalUriHandler.current
    val zonesHint = rememberTapZonesHint(library, zones)

    val offsetNow by rememberUpdatedState(offset)
    val atEndNow by rememberUpdatedState(atEnd)
    LaunchedEffect(library, item) {
        snapshotFlow { offset to atEnd }.debounce(BOOK_PROGRESS_DEBOUNCE_MS).collect { (at, end) -> library.recordBookProgress(item, at, length, end) }
    }
    // why: leaving inside the debounce would lose the last place, so it is written once more on the library's scope, which outlives this screen
    DisposableEffect(library, item) { onDispose { library.scope.launch { library.recordBookProgress(item, offsetNow, length, atEndNow) } } }

    val onLink = remember(doc, uri) {
        { target: String ->
            if (isWebUrl(target)) {
                uri.openWeb(target)
            } else {
                bookLinkTarget(doc, doc.positionOf(offsetNow).chapter, target)?.let { moves.goTo(it) }
            }
            Unit
        }
    }
    val next = rememberNextBookEntry(library, item)
    val terms = Terms.of(ContentType.BOOK)
    val nextLabel = next?.let { n -> n.entry?.let { entryLabel(terms, it.section, it.number) } ?: n.title }
    val readNext: () -> Unit = { next?.let { player.readingBook = it } }
    val endPage: @Composable (Modifier) -> Unit = { BookEndPage(nextLabel, readNext, close, it) }
    val onRead = { at: Int, end: Boolean ->
        offset = at
        atEnd = end
    }

    val rtl = flow == BookFlow.PAGED && doc.rightToLeft
    val focus = remember { FocusRequester() }
    // why: a sheet takes the focus while it is open, and the keys turn pages again once it closes
    DisposableEffect(settingsOpen, tocOpen) {
        if (!settingsOpen && !tocOpen) focus.requestFocus()
        onDispose {}
    }
    val tapMode = when {
        flow == BookFlow.SCROLL -> ReadingMode.VERTICAL
        rtl -> ReadingMode.PAGED_RTL
        else -> ReadingMode.PAGED_LTR
    }
    Box(
        Modifier.fillMaxSize().focusRequester(focus).focusable().onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val visualNext = if (rtl) Key.DirectionLeft else Key.DirectionRight
            val visualBack = if (rtl) Key.DirectionRight else Key.DirectionLeft
            when (e.key) {
                Key.PageDown, Key.Spacebar, Key.DirectionDown, visualNext -> moves.turn(1)
                Key.PageUp, Key.DirectionUp, visualBack -> moves.turn(-1)
                Key.MoveHome -> moves.first()
                Key.MoveEnd -> moves.last()
                else -> return@onPreviewKeyEvent false
            }
            true
        },
    ) {
        Box(
            // why: the page is read, not pointed at; its tap zones turn pages like the arrow keys, so the pointer stays an arrow
            Modifier.fillMaxSize().pointerHoverIcon(PointerIcon.Default).pointerInput(zones, tapMode) {
                detectTapGestures { at ->
                    when (tapAction(zones, tapMode, at.x / size.width, at.y / size.height)) {
                        TapAction.MENU -> chrome = !chrome
                        TapAction.NEXT -> moves.turn(1)
                        TapAction.PREVIOUS -> moves.turn(-1)
                    }
                }
            },
        ) {
            if (flow == BookFlow.SCROLL) {
                BookScrollMode(book, style, offset, moves, onLink, onRead, endPage)
            } else {
                BookPagedMode(book, style, offset, rtl, moves, onLink, onRead, endPage)
            }
        }
        val workTitle = item.entry?.seriesTitle ?: doc.title
        val chapterTitle = doc.chapters.getOrNull(doc.positionOf(offset).chapter)?.title?.takeIf { it != workTitle }
        AnimatedVisibility(chrome, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) { BookTopBar(workTitle, chapterTitle, close) }
        AnimatedVisibility(chrome, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            BookBottomBar(offset, length, rtl, { moves.goTo(doc.positionOf(it)) }, onToc = { tocOpen = true }.takeIf { doc.toc.isNotEmpty() }, onSettings = { settingsOpen = true })
        }
        TapZonesOverlay(zonesHint, zones, tapMode)
    }
    if (settingsOpen) BookSettingsSheet(library, item, onShowZones = zonesHint::show) { settingsOpen = false }
    if (tocOpen) BookTocSheet(doc.toc, doc.positionOf(offset), { moves.goTo(it) }) { tocOpen = false }
}

/**
 * Where a link's [target] leads in [doc]: the chapter whose href is the part before `#` (the chapter [current] when that is empty) and the block
 * its anchor names. Null for a target that is not in the book.
 */
internal fun bookLinkTarget(doc: BookDocument, current: Int, target: String): BookPosition? {
    val href = target.substringBefore('#')
    val fragment = target.substringAfter('#', "")
    val chapter = if (href.isEmpty()) current else doc.chapters.indexOfFirst { it.href == href }
    val found = doc.chapters.getOrNull(chapter) ?: return null
    return BookPosition(chapter, found.anchors[fragment] ?: 0)
}

/** The page after the last one (ADR 0096: a stop, never automatic): the next entry to read, or the end of the book. */
@Composable
private fun BookEndPage(nextLabel: String?, readNext: () -> Unit, close: () -> Unit, modifier: Modifier) {
    Column(
        modifier.padding(Spacing.xl).testTag("book-end"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
    ) {
        if (nextLabel != null) {
            Text(stringResource(Res.string.book_reader_next, nextLabel), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Button(readNext) { Text(stringResource(Res.string.reader_read_next)) }
        } else {
            Text(stringResource(Res.string.book_reader_end), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            OutlinedButton(close) { Text(stringResource(Res.string.reader_close)) }
        }
    }
}

/** Where a chapter opens: at a place in it, or at its first or last page (after a turn across the chapter's edge). */
private sealed interface BookLanding {
    data class At(val block: Int, val char: Int) : BookLanding

    data object First : BookLanding

    data object Last : BookLanding
}

/** One chapter measured and cut into pages for one window and style; [chapter], [widthPx], [heightPx] and [style] say what it is valid for. */
private class BookPagedLayout(
    val chapter: Int,
    val widthPx: Int,
    val heightPx: Int,
    val style: BookStyle,
    val measured: List<MeasuredBlock>,
    val pages: List<BookPageSlice>,
)

@Composable
private fun BookPagedMode(
    book: OpenedBook,
    style: BookStyle,
    offset: Int,
    rtl: Boolean,
    moves: BookReaderMoves,
    onLink: (String) -> Unit,
    onRead: (Int, Boolean) -> Unit,
    endPage: @Composable (Modifier) -> Unit,
    measureDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    val doc = book.document
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val measureOn = LocalBookMeasureDispatcher.current ?: measureDispatcher
    var chapter by remember { mutableIntStateOf(doc.positionOf(offset).chapter) }
    var landing by remember { mutableStateOf<BookLanding>(doc.positionOf(offset).let { BookLanding.At(it.block, it.char) }) }
    val jump = { p: BookPosition ->
        landing = BookLanding.At(p.block, p.char)
        chapter = p.chapter
    }
    // why: the pager of the open chapter takes a jump inside it; any other jump, or one while the chapter is measured, opens its chapter at the place
    SideEffect {
        moves.goTo = { p ->
            val local = moves.local
            if (p.chapter == chapter && local != null) local(p) else jump(p)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = bookColumnWidthPx(constraints.maxWidth, style, density)
        val heightPx = (constraints.maxHeight - with(density) { 2 * style.margin.roundToPx() }).coerceAtLeast(1)
        val current = doc.chapters.getOrNull(chapter)
        val layout by produceState<BookPagedLayout?>(null, doc, chapter, widthPx, heightPx, style) {
            value = null
            if (current != null) {
                value = withContext(measureOn) {
                    val measured = measureChapter(current, style, measurer, widthPx, heightPx.toFloat(), density)
                    BookPagedLayout(chapter, widthPx, heightPx, style, measured, paginate(measured, heightPx.toFloat()))
                }
            }
        }
        val ready = layout?.takeIf { it.chapter == chapter && it.widthPx == widthPx && it.heightPx == heightPx && it.style == style }
        when {
            current == null -> endPage(Modifier.fillMaxSize())

            ready == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }

            else -> key(ready) {
                BookPager(
                    book, ready, landing, rtl, moves, onLink, onRead, endPage,
                    onPlace = { block, char -> landing = BookLanding.At(block, char) },
                    onLeave = { forward ->
                        landing = if (forward) BookLanding.First else BookLanding.Last
                        chapter += if (forward) 1 else -1
                    },
                )
            }
        }
    }
}

@Composable
private fun BookPager(
    book: OpenedBook,
    layout: BookPagedLayout,
    landing: BookLanding,
    rtl: Boolean,
    moves: BookReaderMoves,
    onLink: (String) -> Unit,
    onRead: (Int, Boolean) -> Unit,
    endPage: @Composable (Modifier) -> Unit,
    onPlace: (Int, Int) -> Unit,
    onLeave: (Boolean) -> Unit,
) {
    val doc = book.document
    val chapter = layout.chapter
    val pages = layout.pages
    // why: a page before the first and one after the last stand for the neighbouring chapters; the first chapter has no page before, so a swipe back stops there
    val lead = if (chapter > 0) 1 else 0
    val lastChapter = chapter >= doc.chapters.lastIndex
    val count = lead + pages.size + 1
    val firstPage = when (landing) {
        is BookLanding.At -> pages.pageOf(layout.measured, landing.block, landing.char)
        BookLanding.First -> 0
        BookLanding.Last -> pages.lastIndex
    }
    val pager = rememberPagerState(initialPage = (lead + firstPage).coerceIn(0, count - 1)) { count }
    val scope = rememberCoroutineScope()
    val readNow by rememberUpdatedState(onRead)
    val placeNow by rememberUpdatedState(onPlace)
    val leaveNow by rememberUpdatedState(onLeave)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { settled ->
            val i = settled - lead
            when {
                i < 0 -> leaveNow(false)

                i >= pages.size -> if (lastChapter) readNow(doc.length, true) else leaveNow(true)

                else -> {
                    val (block, char) = pages[i].start(layout.measured)
                    placeNow(block, char)
                    readNow(doc.offsetOf(BookPosition(chapter, block, char)), lastChapter && i == pages.lastIndex)
                }
            }
        }
    }
    SideEffect {
        moves.turn = { d -> scope.launch { pager.animateScrollToPage((pager.currentPage + d).coerceIn(0, count - 1)) } }
        moves.first = { scope.launch { pager.scrollToPage(lead) } }
        moves.last = { scope.launch { pager.scrollToPage(lead + pages.lastIndex) } }
        moves.local = { p -> scope.launch { pager.scrollToPage(lead + pages.pageOf(layout.measured, p.block, p.char)) } }
    }
    DisposableEffect(pager) { onDispose { moves.local = null } }
    HorizontalPager(pager, Modifier.fillMaxSize().testTag("book-pager"), reverseLayout = rtl) { index ->
        val i = index - lead
        when {
            i in pages.indices -> BookPage(book, doc.chapters[chapter], layout.measured, pages[i], layout.style, onLink, Modifier.padding(vertical = layout.style.margin))
            i >= pages.size && lastChapter -> endPage(Modifier.fillMaxSize())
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
    offset: Int,
    moves: BookReaderMoves,
    onLink: (String) -> Unit,
    onRead: (Int, Boolean) -> Unit,
    endPage: @Composable (Modifier) -> Unit,
) {
    val doc = book.document
    val starts = remember(doc) { doc.blockStarts() }
    val total = starts.last()
    fun indexOf(p: BookPosition): Int = if (doc.chapters.isEmpty()) 0 else (starts[p.chapter.coerceIn(0, doc.chapters.lastIndex)] + p.block).coerceIn(0, total)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = remember { indexOf(doc.positionOf(offset)) })
    val scope = rememberCoroutineScope()
    val readNow by rememberUpdatedState(onRead)
    LaunchedEffect(list, doc) {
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
                    val shown = doc.chapters[chapter].blocks[block]
                    val into = if (first.size > 0) (list.firstVisibleItemScrollOffset.toFloat() / first.size * shown.length).toInt() else 0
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
        moves.goTo = { p -> scope.launch { list.scrollToItem(indexOf(p)) } }
    }
    LazyColumn(Modifier.fillMaxSize().testTag("book-scroll"), list, contentPadding = PaddingValues(vertical = style.margin)) {
        items(total, key = { i ->
            val chapter = starts.chapterOfItem(i)
            (chapter.toLong() shl BLOCK_KEY_SHIFT) or (i - starts[chapter]).toLong()
        }) { i ->
            val chapter = starts.chapterOfItem(i)
            val block = i - starts[chapter]
            // why: a chapter break is a larger gap before the chapter's first block
            val gap = if (block == 0 && chapter > 0) style.paragraphGap * CHAPTER_BREAK_GAPS else 0.dp
            BookBlock(book, doc.chapters[chapter].blocks[block], style, onLink, Modifier.padding(top = gap))
        }
        item(key = -1L) { endPage(Modifier.fillMaxWidth().heightIn(min = BookEndMinHeight)) }
    }
}

private const val BLOCK_KEY_SHIFT = 32
private const val CHAPTER_BREAK_GAPS = 4
