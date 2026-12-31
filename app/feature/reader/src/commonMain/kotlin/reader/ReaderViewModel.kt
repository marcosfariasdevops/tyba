package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.resolvedReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.OpenedChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.WorkReaderSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What opening a chapter came to. */
sealed interface ChapterLoad {
    /** [percent] is how much of the chapter is here, for one that comes whole before it opens. */
    data class Loading(val percent: Int? = null) : ChapterLoad

    /** [mayKeep] is false where its publisher forbids that a copy of a page stays, and until that is known. */
    data class Ready(val pages: Pages, val start: Int, val mayKeep: Boolean = false) : ChapterLoad
    data object Unsupported : ChapterLoad
    data class Failed(val message: String, val reason: LoadFailure, val error: Throwable) : ChapterLoad
}

/** The chapters on either side of the open one, [before] and [after] it. */
@Immutable
data class Around(val before: Neighbour = Neighbour(), val after: Neighbour = Neighbour()) {
    val previous: PlayItem? get() = before.item
    val next: PlayItem? get() = after.item
}

/** The chapter [chapter] the reader opens, on [startPage] (null: where history left it); public, so the platform modules' Koin checks can name it. */
data class ReaderOpen(val chapter: PlayItem, val startPage: Int?)

/**
 * What the comic reader draws for its open chapter (docs/reader.md). [series] is null until the work's header answers (or for a chapter with no work),
 * [mode] null until the reading mode is known; [imagesBlocked] is true until the data saver's state is known, so a metered start fetches nothing ahead;
 * [overridden] is whether the work holds reader settings of its own, for Use defaults.
 */
@Immutable
data class ReaderUiState(
    val load: ChapterLoad = ChapterLoad.Loading(),
    val series: Series? = null,
    val mode: ReadingMode? = null,
    val around: Around = Around(),
    val marks: List<Bookmark> = emptyList(),
    val imagesBlocked: Boolean = true,
    val overridden: Boolean = false,
)

/**
 * The comic reader's state for one opened chapter (docs/reader.md): its pages and where to start, the work's header and reading mode, the chapters on
 * either side, its bookmarks, the data saver, and the page read, written to history. One is made per opening, so a new chapter starts afresh as it did
 * when this state was remembered in the screen. [prefs] is the store the reader's per-work settings are read and written through; [session] the watch
 * session the reader follows. [background] outlives the reader, so the last page is written once more after it leaves.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class ReaderViewModel(
    private val series: SeriesRepository,
    private val history: HistoryRepository,
    private val bookmarks: BookmarkRepository,
    private val workReader: WorkReaderSettings,
    networkPolicy: NetworkPolicy,
    private val device: DeviceState,
    watchTogether: WatchTogether,
    val prefs: PrefStore,
    private val background: CoroutineScope,
    linkTrust: LinkTrustUseCase,
    itemActions: ItemActions,
    open: ReaderOpen,
) : ViewModel() {
    private val chapter = open.chapter
    private val startPage = open.startPage
    private val ref = chapter.entry
    private val chapterWalk = ref?.let { ReaderChapterWalk(series, chapter, it) }

    /** The watch session this device takes part in, if any. */
    val session: StateFlow<SessionControl?> = watchTogether.session

    /** What the chapter's Info does. */
    val info: ReaderInfoEvents = ReaderInfoEvents(linkTrust.events(), itemActions.menuEvents()) { viewModelScope.launch { prefs.set(SfwModePref, false) } }

    private val load = MutableStateFlow<ChapterLoad>(ChapterLoad.Loading())
    private var loading: Job? = null
    private var opened: OpenedChapter? = null
    private val work = MutableStateFlow<Series?>(null)
    private val seen = MutableStateFlow<Int?>(null)

    private val mode: StateFlow<ReadingMode?> = work.flatMapLatest { s ->
        if (ref == null) prefs.pref(ReadingModePref) else workReader.readingMode(chapter.source, ref.seriesId, s?.resolvedReadingMode())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    // why: a chapter with no work has none beside it
    private val before = ref?.let { r -> NeighbourLookup(chapter.source, chapter.sourceId, flowOf(Unit)) { _, further -> series.readerPrevious(chapter.source, r, chapter.itemId, further) } }
    private val after = ref?.let { r ->
        NeighbourLookup(chapter.source, chapter.sourceId, workReader.setting(SkipReadPref, chapter.source, r.seriesId)) { skipRead, further ->
            series.readerNext(chapter.source, r, chapter.itemId, skipRead, further)
        }
    }

    // why: uiState already waits before it stops, and a lookup can be many requests, so it ends as soon as uiState does
    private val around: StateFlow<Around> = combine(before.orNone(), after.orNone(), ::Around).stateIn(viewModelScope, SharingStarted.WhileSubscribed(), Around())

    private val marks = bookmarks.of(chapter).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), emptyList())
    private val imagesBlocked = networkPolicy.networkImagesBlocked().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), true)
    private val overridden = (ref?.let { workReader.overridden(chapter.source, it.seriesId) } ?: flowOf(false))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), false)

    private val chapterState = combine(load, work, mode, around) { l, s, m, a -> ReaderUiState(l, s, m, a) }

    val uiState: StateFlow<ReaderUiState> = combine(chapterState, marks, imagesBlocked, overridden) { s, b, blocked, o -> s.copy(marks = b, imagesBlocked = blocked, overridden = o) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), ReaderUiState())

    init {
        loadPages()
        // why: the work's reading-mode hint and its terms come with the series; a chapter with no series has neither, and needs no wait
        if (ref != null) viewModelScope.launch { work.value = series.info(chapter.source, ref.seriesId).series }
        // why: the page has to stay a moment before it is written, so paging through quickly writes once
        viewModelScope.launch { seen.filterNotNull().debounce(PROGRESS_DEBOUNCE_MS).collect { record(it) } }
    }

    /** Loads the chapter's pages again, after a failure. */
    fun retry() = loadPages()

    /**
     * Asks the source for the pages' addresses again, after a page failed: a signed address expires while the pages are still kept. What
     * cannot be asked (offline, a comic file) leaves the pages as they are.
     */
    suspend fun renewPages() {
        val open = load.value as? ChapterLoad.Ready ?: return
        val fresh = runCatchingExceptions { series.chapterPages(chapter.source, chapter.itemId, fresh = true) }.getOrElse { e ->
            println("(tyba.reader) asking for the pages again failed: ${e.errorText()}")
            return
        }
        if (fresh == open.pages) return
        // why: another page count is another edition of the chapter, which the open screens cannot be laid over
        if (fresh.images.size != open.pages.images.size) return loadPages()
        load.update { if (it is ChapterLoad.Ready) it.copy(pages = fresh) else it }
    }

    /** Goes on looking for the previous chapter, past the pages near this one or the page that failed. */
    fun lookPrevious() {
        before?.further()
    }

    /** Goes on looking for the next chapter, past the pages near this one or the page that failed. */
    fun lookNext() {
        after?.further()
    }

    /** Adds or removes the bookmark on [page]. */
    fun toggleBookmark(page: Int) {
        viewModelScope.launch { bookmarks.toggleChapter(chapter, page) }
    }

    /** The reader is on [page] in reading order; it is written to history once it has stayed there a moment. */
    fun seen(page: Int) {
        seen.value = page
    }

    /** The reader left the chapter on [page]: it is written at once, on a scope that outlives the reader, so leaving inside the wait loses nothing. */
    fun leave(page: Int) {
        background.launch { record(page) }
    }

    /** The pages of [item], to fetch the first ones of the next chapter ahead; null when they cannot be had. */
    suspend fun pagesOf(item: PlayItem): Pages? = runCatchingExceptions {
        series.chapterPages(item.source, item.itemId)
    }.getOrElse { e ->
        println("(tyba.reader) next chapter's pages failed: ${e.errorText()}")
        null
    }

    /**
     * The chapters of the volume the open one is in, loaded as far as the open one, or with [further] as far as another chapter than those there are
     * (docs/reader.md). A chapter outside a volume has none.
     */
    suspend fun chapters(further: Boolean = false): ReaderChapterList = chapterWalk?.load(further) ?: ReaderChapterList(emptyList(), reached = false, ChapterListEnd.ALL)

    /** Drops the work's own reader settings, so it follows Settings › Reading again. */
    fun resetToDefaults() {
        val seriesId = ref?.seriesId ?: return
        viewModelScope.launch { workReader.reset(chapter.source, seriesId) }
    }

    /** Whether a chapter is open, so the screen stays on under the keep-awake setting. */
    fun setReading(open: Boolean) {
        device.reading.value = open
    }

    private fun loadPages() {
        loading?.cancel()
        load.value = ChapterLoad.Loading()
        loading = viewModelScope.launch {
            load.value = runCatchingExceptions {
                val start = startPage ?: history.resumePage(chapter)
                val open = series.openChapter(chapter.source, chapter.itemId) { done, total -> load.value = ChapterLoad.Loading(percentOf(done, total)) }
                opened?.close()
                opened = open
                ChapterLoad.Ready(open.pages, start)
            }.getOrElse { e ->
                if (e is PagesUnsupported) ChapterLoad.Unsupported else ChapterLoad.Failed(e.errorText(), watchLoadFailure(e), e)
            }
            if (load.value !is ChapterLoad.Ready) return@launch
            val keep = series.mayKeepPages(chapter.source, chapter.itemId)
            load.update { if (it is ChapterLoad.Ready) it.copy(mayKeep = keep) else it }
        }
    }

    override fun onCleared() {
        val left = opened ?: return
        // why: a chapter of a comic file is a folder of pages to delete
        background.launch { left.close() }
    }

    private fun percentOf(done: Long, total: Long): Int? = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else null

    private suspend fun record(page: Int) {
        val count = (load.value as? ChapterLoad.Ready)?.pages?.images?.size ?: return
        if (count > 0) history.recordPageProgress(chapter, page, count)
    }

    private companion object {
        /** How long the page has to stay before it is written to history, so paging through quickly writes once. */
        const val PROGRESS_DEBOUNCE_MS = 600L

        // why: the state keeps following through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
