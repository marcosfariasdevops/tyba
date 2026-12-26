package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookNotOnDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookReadingTimeIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.chapterStart
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlightColor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.WorkReaderSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.Neighbour
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.NeighbourLookup
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderInfoEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.orNone
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What opening the book came to. */
sealed interface BookReaderLoad {
    data object Loading : BookReaderLoad

    class Ready(val book: OpenedBook, val startOffset: Int) : BookReaderLoad

    data object Unsupported : BookReaderLoad

    data object NotOnDevice : BookReaderLoad

    class Refused(val reason: BookRejection) : BookReaderLoad

    class Failed(val message: String, val error: Throwable) : BookReaderLoad
}

/**
 * What the book reader draws besides the book itself (docs/reader.md): the open book's [bookmarks] and [highlights], the [next] entry of its work
 * (none for a book on this device), the watch-together [session] and whether the work's
 * reader settings are [overridden], which enables Use defaults.
 */
data class BookReaderUiState(
    val bookmarks: List<Bookmark> = emptyList(),
    val highlights: List<BookHighlight> = emptyList(),
    val next: Neighbour = Neighbour(),
    val session: SessionControl? = null,
    val overridden: Boolean = false,
)

/**
 * The book reader's state for one open [item] (docs/reader.md): its bookmarks, highlights and notes over [bookmarkRepository], the place kept in [history],
 * the next entry from [series], the watch-together session and the reading flag of [device]. [prefs] and [books] are what the reader's parts read in place:
 * the per-work settings and the imported fonts.
 */
class BookReaderViewModel(
    private val item: PlayItem,
    val books: LocalBookRepository,
    private val history: HistoryRepository,
    private val bookmarkRepository: BookmarkRepository,
    private val series: SeriesRepository,
    private val device: DeviceState,
    watchTogether: WatchTogether,
    private val workReader: WorkReaderSettings,
    val prefs: PrefStore,
    private val io: CoroutineDispatcher,
    private val background: CoroutineScope,
    linkTrust: LinkTrustUseCase,
    itemActions: ItemActions,
) : ViewModel() {
    private val seriesId = item.entry?.seriesId

    // why: the same value rememberReaderPref gives the screen: the work's own when it has one, else the default
    private val skipRead: Flow<Boolean> = seriesId?.let { workReader.setting(SkipReadPref, item.source, it) } ?: prefs.pref(SkipReadPref)

    private val nextLookup = item.entry?.takeIf { item.source != LOCAL_SOURCE }?.let { ref ->
        NeighbourLookup(item.source, item.sourceId, skipRead) { skip, further -> series.readerNext(item.source, ref, item.itemId, skip, further) }
    }

    // why: a value first, so a slow lookup over an extension never holds back the bookmarks and the session
    private val next: Flow<Neighbour> = nextLookup.orNone().onStart { emit(Neighbour()) }

    private val overridden: Flow<Boolean> = seriesId?.let { workReader.overridden(item.source, it) } ?: flowOf(false)

    // why: the session starts at its current value, so a book opened inside a session is paged from its first frame
    val uiState: StateFlow<BookReaderUiState> = combine(bookmarkRepository.of(item), bookmarkRepository.highlightsOf(item), next, watchTogether.session, overridden) { marks, rows, n, session, work ->
        BookReaderUiState(marks, rows, n, session, work)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), BookReaderUiState(session = watchTogether.session.value))

    /** What the book's Info does. */
    val info: ReaderInfoEvents = ReaderInfoEvents(linkTrust.events(), itemActions.menuEvents()) { viewModelScope.launch { prefs.set(SfwModePref, false) } }

    /** The header of the work this book is an entry of, for its Info; null for a book of its own. */
    // why: asked for only when Info opens, so reading fetches nothing more; a book on this device is left out, as its header is read out of the file
    suspend fun work(): Series? = item.entry?.takeIf { item.source != LOCAL_SOURCE }?.let { series.info(item.source, it.seriesId).series }

    /** Opens the book at [start], the place in [watchStart] or where history left it. */
    // why: the opened book holds its file open, so the screen that shows it owns it and closes it when it leaves; the ViewModel only opens it
    suspend fun open(start: Int?, watchStart: ReaderPosition?): BookReaderLoad = runCatchingExceptions {
        val book = books.open(item.source, item.itemId, title = item.title)
        BookReaderLoad.Ready(book, watchStart?.let { book.document.sessionOffset(it) } ?: start ?: history.resumeOffset(item))
    }.getOrElse { e ->
        when (e) {
            is BookUnsupported -> BookReaderLoad.Unsupported
            is BookNotOnDevice -> BookReaderLoad.NotOnDevice
            is BookRejected -> BookReaderLoad.Refused(e.reason)
            else -> BookReaderLoad.Failed(e.errorText(), e)
        }
    }

    /** Goes on looking for the next entry, past the pages near this one or the page that failed. */
    fun lookNext() {
        nextLookup?.further()
    }

    /** How long the rest of [doc] takes to read, indexed off the main thread. */
    suspend fun readingTimeIndex(doc: BookDocument): BookReadingTimeIndex = withContext(io) { BookReadingTimeIndex(doc) }

    /** Keeps the screen on while a book is open. */
    fun setReading(on: Boolean) {
        device.reading.value = on
    }

    /** Writes the place to history: [offset] in a book of [length], [atEnd] once its end page is shown. */
    suspend fun recordProgress(offset: Int, length: Int, atEnd: Boolean) = history.recordBookProgress(item, offset, length, atEnd)

    /** Writes the place once more as the reader leaves. */
    // why: leaving inside the debounce would lose the last place, so it is written on the background scope, which outlives the screen and this ViewModel's work
    fun keepProgress(offset: Int, length: Int, atEnd: Boolean) {
        background.launch { history.recordBookProgress(item, offset, length, atEnd) }
    }

    /** Adds or removes the bookmark of the page at [offset] in a book of [length]. */
    fun toggleBookmark(offset: Int, length: Int) {
        viewModelScope.launch { bookmarkRepository.toggleBook(item, offset, length) }
    }

    /** Highlights [quote], from [start] to [end], in [color]. */
    fun addHighlight(start: Int, end: Int, quote: String, color: BookHighlightColor) {
        viewModelScope.launch { bookmarkRepository.addHighlight(item, start, end, quote, color) }
    }

    fun setHighlightColor(id: String, color: BookHighlightColor) {
        viewModelScope.launch { bookmarkRepository.setHighlightColor(id, color) }
    }

    fun deleteHighlight(id: String) {
        viewModelScope.launch { bookmarkRepository.deleteHighlight(id) }
    }

    /** Sets the note of a highlight; a blank one removes it. */
    fun setHighlightNote(id: String, note: String?) {
        viewModelScope.launch { bookmarkRepository.setHighlightNote(id, note) }
    }

    /** Drops this work's own reader settings (Use defaults). */
    fun useDefaults() {
        val work = seriesId ?: return
        viewModelScope.launch { workReader.reset(item.source, work) }
    }

    private companion object {
        // why: the state keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}

/** The offset in this document of a watch-together [position], clamped to its chapter. */
private fun BookDocument.sessionOffset(position: ReaderPosition): Int {
    val chapter = position.section.coerceIn(0, chapters.lastIndex.coerceAtLeast(0))
    val length = chapterStart(chapter + 1) - chapterStart(chapter)
    return chapterStart(chapter) + position.offset.coerceIn(0L, length.toLong()).toInt()
}
