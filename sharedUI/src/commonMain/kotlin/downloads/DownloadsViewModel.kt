package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DEFAULT_ARCHIVE_CAP_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadSubtitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadsRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SeriesDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.downloadKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.seriesDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.usedBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.Torrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOnPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetRows
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The archive cap (Settings › Downloads & storage), which the Archive section shows beside the bytes used. */
// why: this one flow is all of the settings Downloads reads, so the ViewModel takes it and not the whole PrefStore, and a test fakes it with a lambda
internal fun interface ArchiveCap {
    fun observe(): Flow<Long>
}

/**
 * What Downloads draws (docs/ui.md). [rows] is null until the first query answers, so the first frame is a skeleton and not "nothing downloaded";
 * [selectedKey] is the series whose chapters are open, null once it has none left. The dialogs that are open hold what they would delete: one row
 * ([confirmDelete]), the read chapters of the open series ([confirmRead]) or all of its chapters ([confirmAll]). [items] is each row's item state by its
 * download key, [density] the layout of the list and [hiddenBy] the setting that hides every stored row, when one does. [shown] is what [filter] and the search
 * leave of the rows, in the order of [sort], and [narrowed] whether either of them is on; [installed] names the sources. [free] is what is left where the
 * downloads go, in bytes, null while that is not known.
 */
@Immutable
internal data class DownloadsUiState(
    val rows: List<DownloadEntry>? = null,
    val series: List<SeriesDownloads> = emptyList(),
    val filter: FacetFilterState = FacetFilterState(),
    val selectedKey: String? = null,
    val cap: Long = DEFAULT_ARCHIVE_CAP_BYTES,
    val confirmDelete: DownloadEntry? = null,
    val confirmRead: List<DownloadEntry> = emptyList(),
    val confirmAll: Boolean = false,
    val items: Map<String, MediaItemUi> = emptyMap(),
    val density: FeedDensity = LayoutScreen.DOWNLOADS.default,
    val hiddenBy: HiddenBy? = null,
    val shown: ShownDownloads = ShownDownloads(),
    val sort: DownloadSort = DownloadSort.RECENT,
    val narrowed: Boolean = false,
    val installed: List<InstalledExtension> = emptyList(),
    val free: Long? = null,
) {
    val selected: SeriesDownloads? get() = series.firstOrNull { it.key == selectedKey }
}

private fun sayingWhy(rows: List<DownloadEntry>, hold: TorrentHold?) = if (hold == null) rows else rows.map { if (it.source == TORRENT_SOURCE && it.status == DownloadStatus.QUEUED) it.copy(error = hold.error) else it }

/** The download whose subtitles are asked for: what was [found] (null while the source is asked), which of the offered ones are [picked], and why it failed. */
internal data class SubtitlePick(val entry: DownloadEntry, val found: DownloadSubtitles? = null, val picked: Set<Int> = emptySet(), val saving: Boolean = false, val error: String? = null, val blurred: Boolean = false)

/**
 * The Downloads section's state over [downloads] (docs/ui.md): the rows and the series made of them, the search, the filters and the order, the series that
 * is open and the confirm dialogs. All but the rows and the subtitles asked for live in [handle], so they survive process death.
 */
internal class DownloadsViewModel(
    private val downloads: DownloadsRepository,
    archiveCap: ArchiveCap,
    private val handle: SavedStateHandle,
    private val prefs: PrefStore,
    items: ItemStatusUseCase,
    installed: InstalledSourcesUseCase,
    layout: LayoutDensityUseCase,
    gate: ContentGateUseCase,
    actions: ItemActions,
    torrents: Torrents,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher], for narrowing and sorting the rows in memory. */
    defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    /** What an item's menu does on the video rows. */
    val menu: ItemMenuEvents = actions.menuEvents()

    private val density = layout.density(LayoutScreen.DOWNLOADS)

    /** What narrows the rows by media, source and status. */
    val filters = FacetFilters(handle)

    private val queryFlow = handle.getMutableStateFlow(QUERY, "")

    /** The search query. */
    // why: a text field must read its text synchronously, so the field reads Compose state; a StateFlow collected in the UI would lag a keystroke and move the cursor
    var query: String by mutableStateOf(queryFlow.value)
        private set

    private val sort = handle.getMutableStateFlow(SORT, DownloadSort.RECENT.name)
    private val selected = handle.getMutableStateFlow(SELECTED, "")
    private val deleting = handle.getMutableStateFlow(DELETING, "")
    private val reading = handle.getMutableStateFlow(READING, emptyList<String>())
    private val deletingAll = handle.getMutableStateFlow(DELETING_ALL, false)

    private val dialogs = combine(deleting, reading, deletingAll) { one, read, all -> Dialogs(one, read.toSet(), all) }
    private val view = combine(filters.state, queryFlow, sort, selected, dialogs) { f, q, s, key, d -> View(f, q, sortOf(s), key, d) }
    private val loaded = combine(downloads.downloads(), combine(prefs.pref(TorrentsOnPref), torrents.access) { on, access -> torrentHold(torrents.available, on, access) }, ::sayingWhy).map { rows -> Loaded(rows, seriesDownloads(rows), FacetRows(rows, DownloadEntry::facets)) }
        .flowOn(defaultDispatcher).shareIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), replay = 1)

    // why: a running download writes its progress many times a second, and a step is under what the card's tenth of a gigabyte shows, so the volume is asked again
    // only once the files have grown by one, or once they have moved to another volume, which leaves their size as it was
    private val free: Flow<Long?> = combine(loaded.map { usedBytes(it.rows) / FREE_STEP }.distinctUntilChanged(), prefs.pref(DownloadLocationPref).distinctUntilChanged()) { _, _ -> downloads.freeBytes() }
        .onStart { emit(null) }
    private val chrome = combine(items.statuses(), density, gate.hiddenBy(StoredList.Downloads), installed.sources(), free, ::Chrome)

    // why: no value until the rows and the cap have both answered, so uiState keeps its initial null rows until then and the cap never flashes its default
    val uiState: StateFlow<DownloadsUiState> = combine(loaded, archiveCap.observe(), view, chrome) { l, cap, v, c ->
        val rows = l.rows
        // why: an episode left alone is a row of its own in the list, but the page it is on stays open while it has any
        val series = if (v.selected.isEmpty() || l.series.any { it.key == v.selected }) l.series else seriesDownloads(rows, open = v.selected)
        val open = series.firstOrNull { it.key == v.selected }
        val state = DownloadsUiState(
            rows,
            series,
            l.facets.offered(v.filter, StatusOrder),
            open?.key,
            cap,
            rows.firstOrNull { downloadKey(it.source, it.itemId) == v.dialogs.deleting },
            if (open == null) emptyList() else rows.filter { downloadKey(it.source, it.itemId) in v.dialogs.reading },
            v.dialogs.deletingAll && open != null,
            rows.associate { downloadKey(it.source, it.itemId) to c.statuses.of(it.toPlayItem()) },
            c.density,
            c.hiddenBy,
            shownDownloads(l.facets.narrowed(v.filter.picks), series, v.query, v.sort),
            v.sort,
            v.filter.picks.activeCount > 0 || v.query.isNotBlank(),
            c.sources.installed.orEmpty(),
            c.free,
        )
        Built(state, v.selected)
    }.flowOn(defaultDispatcher).onEach { b ->
        // why: deleting a series' last chapter leaves nothing to show, so its detail closes, and with it the dialogs that were about it; a state built
        // before a tap can arrive after it, and says nothing of the series the tap opened
        if (b.selected.isNotEmpty() && b.selected == selected.value && b.state.selectedKey == null) select(null)
    }.map { it.state }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), DownloadsUiState(filter = filters.now, density = density.value))

    fun search(text: String) {
        query = text
        queryFlow.value = text
    }

    /** Orders the list by [s]; the download queue keeps its own order. */
    fun sortBy(s: DownloadSort) {
        sort.value = s.name
    }

    /** Opens the downloads of the series under [key], or closes them for null. */
    fun select(key: String?) {
        selected.value = key.orEmpty()
        if (key == null) {
            reading.value = ArrayList()
            deletingAll.value = false
        }
    }

    fun pause(e: DownloadEntry) {
        viewModelScope.launch { downloads.pause(e.source, e.itemId) }
    }

    fun resume(e: DownloadEntry) {
        viewModelScope.launch { downloads.resume(e.source, e.itemId) }
    }

    fun cancel(e: DownloadEntry) {
        viewModelScope.launch { downloads.cancel(e.source, e.itemId) }
    }

    fun pin(e: DownloadEntry, pinned: Boolean) {
        viewModelScope.launch { downloads.setPinned(e.source, e.itemId, pinned) }
    }

    fun pauseAll(rows: List<DownloadEntry>) {
        viewModelScope.launch { downloads.pauseAll(rows) }
    }

    fun resumeAll(rows: List<DownloadEntry>) {
        viewModelScope.launch { downloads.resumeAll(rows) }
    }

    fun cancelAll(rows: List<DownloadEntry>) {
        viewModelScope.launch { downloads.cancelAll(rows) }
    }

    private val picking = MutableStateFlow<SubtitlePick?>(null)

    /** The dialog that fetches more subtitles for a download, while it is open. */
    val subtitlePick: StateFlow<SubtitlePick?> = picking.asStateFlow()

    private val saved = MutableStateFlow<Int?>(null)

    /** How many subtitles just arrived, until [subtitlesSavedShown]. */
    val subtitlesSaved: StateFlow<Int?> = saved.asStateFlow()

    private var subtitleJob: Job? = null

    /** Asks the source of [e] what subtitles it has. */
    fun askSubtitles(e: DownloadEntry, blurred: Boolean = false) {
        picking.value = SubtitlePick(e, blurred = blurred)
        subtitleJob?.cancel()
        subtitleJob = viewModelScope.launch {
            runCatchingContained { downloads.subtitles(e.source, e.itemId) }
                .onSuccess { found -> picking.value = SubtitlePick(e, found, blurred = blurred) }
                .onFailure { t -> picking.value = SubtitlePick(e, error = t.errorText(), blurred = blurred) }
        }
    }

    /** Picks or drops the offered subtitle at [index]. */
    fun pickSubtitle(index: Int) {
        picking.update { p -> p?.copy(picked = if (index in p.picked) p.picked - index else p.picked + index) }
    }

    fun fetchSubtitles() {
        val p = picking.value ?: return
        val found = p.found ?: return
        picking.value = p.copy(saving = true, error = null)
        subtitleJob = viewModelScope.launch {
            val picked = p.picked.sorted().map { found.offered[it] }
            runCatchingContained { downloads.addSubtitles(p.entry.source, p.entry.itemId, found, picked) }
                .onSuccess { n ->
                    // why: a subtitle that fails is left out, so none at all keeps the dialog open to try again
                    picking.value = if (n == 0) p.copy(saving = false, error = "") else null
                    if (n > 0) saved.value = n
                }
                .onFailure { t -> picking.value = p.copy(saving = false, error = t.errorText()) }
        }
    }

    fun dismissSubtitles() {
        subtitleJob?.cancel()
        picking.value = null
    }

    fun subtitlesSavedShown() {
        saved.value = null
    }

    /** Asks before deleting [e]. */
    fun askDelete(e: DownloadEntry) {
        deleting.value = downloadKey(e.source, e.itemId)
    }

    fun dismissDelete() {
        deleting.value = ""
    }

    fun delete(e: DownloadEntry) {
        viewModelScope.launch { downloads.delete(e.source, e.itemId) }
    }

    /** The done rows among [rows] that were read to their end, for the screen to say so when there are none. */
    suspend fun readRows(rows: List<DownloadEntry>): List<DownloadEntry> = downloads.readRows(rows)

    /** Asks before deleting the chapters [read]. */
    fun askRead(read: List<DownloadEntry>) {
        // why: an ArrayList, the list type a saved state takes on every platform
        reading.value = ArrayList(read.map { downloadKey(it.source, it.itemId) })
    }

    fun dismissRead() {
        reading.value = ArrayList()
    }

    fun deleteRead(rows: List<DownloadEntry>) {
        viewModelScope.launch { downloads.deleteAll(rows) }
    }

    /** Asks before deleting every chapter of the open series. */
    fun askAll() {
        deletingAll.value = true
    }

    fun dismissAll() {
        deletingAll.value = false
    }

    fun deleteAll(rows: List<DownloadEntry>) {
        viewModelScope.launch { downloads.deleteAll(rows) }
    }

    /** Stores the layout the View button picked. */
    fun setDensity(d: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.DOWNLOADS.pref, d) }
    }

    /** Turns SFW mode off, the way out of a list it emptied. */
    fun turnSfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    /** A [state] and the series that was [selected] when it was built. */
    private class Built(val state: DownloadsUiState, val selected: String)

    private class Loaded(val rows: List<DownloadEntry>, val series: List<SeriesDownloads>, val facets: FacetRows<DownloadEntry>)

    private class Chrome(val statuses: ItemStatuses, val density: FeedDensity, val hiddenBy: HiddenBy?, val sources: InstalledSources, val free: Long?)

    private class Dialogs(val deleting: String, val reading: Set<String>, val deletingAll: Boolean)

    private class View(val filter: FacetFilterState, val query: String, val sort: DownloadSort, val selected: String, val dialogs: Dialogs)

    private companion object {
        const val QUERY = "query"
        const val SORT = "sort"
        const val SELECTED = "selected"
        const val DELETING = "deleting"
        const val READING = "reading"
        const val DELETING_ALL = "deletingAll"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        /** How much the files grow before the free space is read again, in bytes. */
        const val FREE_STEP = 50_000_000L

        val StatusOrder = mapOf(FacetKind.STATUS to DownloadState.entries.map { it.name })

        // why: a saved name an update of the app has since dropped falls back to the default order, not a crash on restore
        fun sortOf(name: String): DownloadSort = DownloadSort.entries.firstOrNull { it.name == name } ?: DownloadSort.RECENT
    }
}
