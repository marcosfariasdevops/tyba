package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPageSlice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MeasuredBlock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.bookSpreadScreens
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.chapterStart
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.length
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.offsetOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.pageOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.positionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.screenOfPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val WATCH_BOOK_DEBOUNCE_MS = 300L
private const val WATCH_BOOK_SWIPE_FRACTION = 0.15f

internal fun BookDocument.watchPosition(position: BookPosition): ReaderPosition = ReaderPosition(position.chapter, (offsetOf(position) - chapterStart(position.chapter)).toLong())

internal fun BookDocument.bookPosition(position: ReaderPosition): BookPosition? {
    val chapter = chapters.getOrNull(position.section) ?: return null
    // why: resolving an empty chapter through the document offset would land in a neighbouring chapter sharing that offset
    if (chapter.length == 0) return BookPosition(position.section, 0)
    val offset = position.offset.coerceIn(0, (chapter.length - 1).toLong()).toInt()
    return positionOf(chapterStart(position.section) + offset)
}

internal fun BookDocument.sessionBookPosition(state: SessionState): BookPosition? {
    state.reader?.let { return bookPosition(it) }
    return positionOf(state.positionMillis.coerceIn(0, length.toLong()).toInt())
}

internal fun watchScreenOf(position: BookPosition, measured: List<MeasuredBlock>, pages: List<BookPageSlice>, screens: List<BookScreen>): Int = screens.screenOfPage(pages.pageOf(measured, position.block, position.char))

internal fun watchScreenChange(
    position: BookPosition,
    measured: List<MeasuredBlock>,
    pages: List<BookPageSlice>,
    screens: List<BookScreen>,
    shown: Int,
): Int? = watchScreenOf(position, measured, pages, screens).takeUnless { it == shown }

private fun SessionState?.isBook(source: String, itemId: String): Boolean = this?.item?.let { it.type == ContentType.BOOK && it.source == source && it.itemId == itemId } == true

internal class WatchBook(
    val control: SessionControl,
    private val source: String,
    private val itemId: String,
    private val scope: CoroutineScope,
) {
    private var pending: Job? = null
    var correction by mutableIntStateOf(0)
        private set

    fun request(resolve: suspend () -> Command.Page?) {
        val before = control.state.value
        if (!before.isBook(source, itemId)) return
        pending?.cancel()
        pending = scope.launch {
            delay(WATCH_BOOK_DEBOUNCE_MS)
            if (!stillAt(before?.reader)) return@launch
            val page = resolve() ?: return@launch
            if (!stillAt(before?.reader)) return@launch
            // why: a later gesture may replace an unsent turn, but must not cancel a command already being written
            pending = null
            // why: a turn away and back within the debounce lands where the session already is, so there is nothing to send
            if (page.item != null || page.position != before?.reader) control.command(page)
        }
    }

    fun reject() {
        pending?.cancel()
        correction++
    }

    fun matches(state: SessionState?): Boolean = state.isBook(source, itemId)

    private fun stillAt(position: ReaderPosition?): Boolean {
        val current = control.state.value
        return matches(current) && current?.reader == position
    }
}

@Composable
internal fun rememberWatchBook(library: Library, item: PlayItem): WatchBook? {
    val control by library.watchTogether.session.collectAsState()
    val session = control ?: return null
    val state by session.state.collectAsState()
    if (!state.isBook(item.source, item.itemId)) return null
    return key(session, item.source, item.itemId) {
        val scope = rememberCoroutineScope()
        val watch = remember { WatchBook(session, item.source, item.itemId, scope) }
        LaunchedEffect(watch) { session.rejections.collect { watch.reject() } }
        watch
    }
}

@Composable
internal fun WatchBookReadiness(watch: WatchBook, readiness: Readiness) {
    val state by watch.control.state.collectAsState()
    val reported = state?.participants?.firstOrNull { it.id == watch.control.selfId }?.readiness
    LaunchedEffect(watch, reported, readiness) {
        if (reported != readiness && watch.matches(watch.control.state.value)) watch.control.ready(readiness)
    }
}

internal fun BookChapter.edgePosition(chapter: Int, forward: Boolean): BookPosition {
    if (forward) return BookPosition(chapter, 0)
    val block = blocks.lastIndex.coerceAtLeast(0)
    return BookPosition(chapter, block, blocks.getOrNull(block)?.length ?: 0)
}

internal fun WatchBook.jump(doc: BookDocument, position: BookPosition, rtl: Boolean, measure: suspend (Int) -> BookPagedLayout) {
    if (position.chapter !in doc.chapters.indices) return
    request {
        val layout = measure(position.chapter)
        val screens = bookSpreadScreens(layout.pages.size, layout.spread, rtl)
        val index = watchScreenOf(position, layout.measured, layout.pages, screens)
        Command.Page(doc.watchPosition(layout.screenStart(screens[index])))
    }
}

@Composable
internal fun WatchBookPager(
    watch: WatchBook,
    doc: BookDocument,
    pager: PagerState,
    layout: BookPagedLayout,
    screens: List<BookScreen>,
    lead: Int,
    target: BookPosition?,
    moves: BookReaderMoves,
    onLeave: (Boolean) -> Unit,
) {
    LaunchedEffect(pager, target, watch.correction) {
        if (target != null) {
            val screen = watchScreenChange(target, layout.measured, layout.pages, screens, pager.settledPage - lead)
            if (screen != null) pager.scrollToPage(lead + screen)
        }
    }
    SideEffect {
        fun request(screen: Int) {
            watch.request {
                screens.getOrNull(screen)?.takeUnless { screen == pager.settledPage - lead }?.let {
                    Command.Page(doc.watchPosition(layout.screenStart(it)))
                }
            }
        }
        moves.turn = { direction ->
            val screen = pager.settledPage - lead + direction
            if (screen in screens.indices) {
                request(screen)
            } else if (screen >= 0 || lead > 0) {
                onLeave(direction > 0)
            }
        }
        moves.first = { request(0) }
        moves.last = { request(screens.lastIndex) }
        moves.local = { position -> request(watchScreenOf(position, layout.measured, layout.pages, screens)) }
    }
    DisposableEffect(moves, pager) {
        onDispose {
            moves.turn = {}
            moves.first = {}
            moves.last = {}
            moves.local = null
        }
    }
}

/** Turns on a horizontal swipe without dragging the page; [turn] is read at the end of each swipe. */
internal fun Modifier.watchBookSwipe(rtl: Boolean, turn: State<(Int) -> Unit>): Modifier = pointerInput(rtl) {
    var distance = 0f
    // why: the pager moves only when the host applies a turn, so the swipe submits a direction without dragging the page
    detectHorizontalDragGestures(
        onDragStart = { distance = 0f },
        onHorizontalDrag = { _, delta -> distance += delta },
        onDragEnd = {
            if (abs(distance) >= size.width * WATCH_BOOK_SWIPE_FRACTION) {
                turn.value(if ((distance > 0) == rtl) 1 else -1)
            }
        },
    )
}
