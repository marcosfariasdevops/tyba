package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.WorkReaderSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionWalk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.byEntry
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What opening a chapter came to. */
sealed interface ChapterLoad {
    data object Loading : ChapterLoad
    data class Ready(val pages: Pages, val start: Int) : ChapterLoad
    data object Unsupported : ChapterLoad
    data class Failed(val message: String, val reason: LoadFailure, val error: Throwable) : ChapterLoad
}

/** The chapters on either side of the open one; [known] once both were looked up. */
data class Around(val previous: PlayItem? = null, val next: PlayItem? = null, val known: Boolean = false)

/** The chapter [chapter] the reader opens, on [startPage] (null: where history left it); public, so the platform modules' Koin checks can name it. */
data class ReaderOpen(val chapter: PlayItem, val startPage: Int?)

/**
 * What the comic reader draws for its open chapter (docs/reader.md). [series] is null until the work's header answers (or for a chapter with no work),
 * [mode] null until the reading mode is known; [imagesBlocked] is true until the data saver's state is known, so a metered start fetches nothing ahead;
 * [overridden] is whether the work holds reader settings of its own, for Use defaults.
 */
@Immutable
data class ReaderUiState(
    val load: ChapterLoad = ChapterLoad.Loading,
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

    /** The watch session this device takes part in, if any. */
    val session: StateFlow<SessionControl?> = watchTogether.session

    /** What the chapter's Info does. */
    val info: ReaderInfoEvents = ReaderInfoEvents(linkTrust.events(), itemActions.menuEvents()) { viewModelScope.launch { prefs.set(SfwModePref, false) } }

    private val load = MutableStateFlow<ChapterLoad>(ChapterLoad.Loading)
    private var loading: Job? = null
    private val work = MutableStateFlow<Series?>(null)
    private val seen = MutableStateFlow<Int?>(null)

    private val mode: StateFlow<ReadingMode?> = work.flatMapLatest { s ->
        if (ref == null) prefs.pref(ReadingModePref) else workReader.readingMode(chapter.source, ref.seriesId, s?.resolvedReadingMode())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    private val around: StateFlow<Around> = if (ref == null) {
        MutableStateFlow(Around(known = true))
    } else {
        workReader.setting(SkipReadPref, chapter.source, ref.seriesId).distinctUntilChanged().mapLatest { skipRead ->
            Around(
                previous = neighbour { series.readerPrevious(chapter.source, ref, chapter.itemId) }?.toPlayItem(chapter.source),
                next = neighbour { series.readerNext(chapter.source, ref, chapter.itemId, skipRead) }?.toPlayItem(chapter.source),
                known = true,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), Around())
    }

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
    suspend fun pagesOf(item: PlayItem): Pages? = neighbour { series.chapterPages(item.source, item.itemId) }

    /**
     * The chapters of the volume the open one is in, one release each: the open one, else its language's, else the first of the work's reading order the source
     * can open. Null when they cannot be had.
     */
    suspend fun chapters(): List<PlayItem>? = ref?.let { r ->
        neighbour {
            val all = SectionWalk(series, chapter.source, r).load(chapter.itemId, cached = true).rest().items
            val language = all.firstOrNull { it.id == chapter.itemId }?.language
            all.byEntry(series.languageOrder(chapter.source, r.seriesId)).mapNotNull { entry -> entry.translations.toOpen(chapter.itemId, language)?.toPlayItem(chapter.source) }
        }
    }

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
        load.value = ChapterLoad.Loading
        loading = viewModelScope.launch {
            load.value = runCatchingExceptions {
                ChapterLoad.Ready(series.chapterPages(chapter.source, chapter.itemId), startPage ?: history.resumePage(chapter))
            }.getOrElse { e ->
                if (e is PagesUnsupported) ChapterLoad.Unsupported else ChapterLoad.Failed(e.errorText(), watchLoadFailure(e), e)
            }
        }
    }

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

/** The release of one entry that a tap opens: the one being read, else the first in [language] the source can open, else the first it can open. */
private fun List<Item>.toOpen(current: String, language: String?): Item? = firstOrNull { it.id == current } ?: filter { it.unavailable == null }.let { open ->
    open.firstOrNull { language != null && it.language.equals(language, ignoreCase = true) } ?: open.firstOrNull()
}

private suspend fun <T> neighbour(find: suspend () -> T?): T? = runCatchingExceptions {
    find()
}.getOrElse { e ->
    println("(tyba.reader) chapter lookup failed: ${e.errorText()}")
    null
}
