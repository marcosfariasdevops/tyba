package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DEFAULT_ARCHIVE_CAP_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadsRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SeriesDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.downloadKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.seriesDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The archive cap (Settings › Downloads & storage), which the Archive section shows beside the bytes used. */
// why: this one flow is all of the settings Downloads reads, so the ViewModel takes it and not the whole PrefStore, and a test fakes it with a lambda
internal fun interface ArchiveCap {
    fun observe(): Flow<Long>
}

/** The key of a series on the shelf and in [DownloadsUiState.selectedKey]. */
internal val SeriesDownloads.key: String get() = "$source/$seriesId"

/**
 * What Downloads draws (docs/ui.md). [rows] is null until the first query answers, so the first frame is a skeleton and not "nothing downloaded";
 * [selectedKey] is the series whose chapters are open, null once it has none left. The dialogs that are open hold what they would delete: one row
 * ([confirmDelete]), the read chapters of the open series ([confirmRead]) or all of its chapters ([confirmAll]). [items] is each row's item state by its
 * download key, [density] the layout of the list and [hiddenBy] the setting that hides every stored row, when one does.
 */
@Immutable
internal data class DownloadsUiState(
    val rows: List<DownloadEntry>? = null,
    val series: List<SeriesDownloads> = emptyList(),
    val filter: DownloadFilter = DownloadFilter.ALL,
    val selectedKey: String? = null,
    val cap: Long = DEFAULT_ARCHIVE_CAP_BYTES,
    val confirmDelete: DownloadEntry? = null,
    val confirmRead: List<DownloadEntry> = emptyList(),
    val confirmAll: Boolean = false,
    val items: Map<String, MediaItemUi> = emptyMap(),
    val density: FeedDensity = LayoutScreen.DOWNLOADS.default,
    val hiddenBy: HiddenBy? = null,
) {
    val selected: SeriesDownloads? get() = series.firstOrNull { it.key == selectedKey }
}

/**
 * The Downloads section's state over [downloads] (docs/ui.md): the rows and the series made of them, the filter chip, the series that is open and the
 * confirm dialogs. The filter, the open series and the dialogs live in [handle], so they survive process death.
 */
internal class DownloadsViewModel(
    private val downloads: DownloadsRepository,
    archiveCap: ArchiveCap,
    private val handle: SavedStateHandle,
    private val prefs: PrefStore,
    items: ItemStatusUseCase,
    layout: LayoutDensityUseCase,
    gate: ContentGateUseCase,
    actions: ItemActions,
) : ViewModel() {
    /** What an item's menu does on the video rows. */
    val menu: ItemMenuEvents = actions.menuEvents()

    private val density = layout.density(LayoutScreen.DOWNLOADS)

    private val filter = handle.getMutableStateFlow(FILTER, DownloadFilter.ALL.name)
    private val selected = handle.getMutableStateFlow(SELECTED, "")
    private val deleting = handle.getMutableStateFlow(DELETING, "")
    private val reading = handle.getMutableStateFlow(READING, emptyList<String>())
    private val deletingAll = handle.getMutableStateFlow(DELETING_ALL, false)

    private val dialogs = combine(deleting, reading, deletingAll) { one, read, all -> Dialogs(one, read.toSet(), all) }
    private val view = combine(filter, selected, dialogs) { f, key, d -> View(DownloadFilter.valueOf(f), key, d) }
    private val chrome = combine(items.statuses(), density, gate.hiddenBy(StoredList.Downloads), ::Chrome)

    // why: no value until the rows and the cap have both answered, so uiState keeps its initial null rows until then and the cap never flashes its default
    val uiState: StateFlow<DownloadsUiState> = combine(downloads.downloads(), archiveCap.observe(), view, chrome) { rows, cap, v, c ->
        val series = seriesDownloads(rows)
        val open = series.firstOrNull { it.key == v.selected }
        DownloadsUiState(
            rows,
            series,
            v.filter,
            open?.key,
            cap,
            rows.firstOrNull { downloadKey(it.source, it.itemId) == v.dialogs.deleting },
            if (open == null) emptyList() else rows.filter { downloadKey(it.source, it.itemId) in v.dialogs.reading },
            v.dialogs.deletingAll && open != null,
            rows.associate { downloadKey(it.source, it.itemId) to c.statuses.of(it.toPlayItem()) },
            c.density,
            c.hiddenBy,
        )
    }.onEach { s ->
        // why: deleting a series' last chapter leaves nothing to show, so its detail closes, and with it the dialogs that were about it
        if (s.rows != null && selected.value.isNotEmpty() && s.selectedKey == null) select(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), DownloadsUiState(density = density.value))

    fun setFilter(f: DownloadFilter) {
        filter.value = f.name
    }

    /** Opens the chapters of the series under [key], or closes them for null. */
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

    private class Chrome(val statuses: ItemStatuses, val density: FeedDensity, val hiddenBy: HiddenBy?)

    private class Dialogs(val deleting: String, val reading: Set<String>, val deletingAll: Boolean)

    private class View(val filter: DownloadFilter, val selected: String, val dialogs: Dialogs)

    private companion object {
        const val FILTER = "filter"
        const val SELECTED = "selected"
        const val DELETING = "deleting"
        const val READING = "reading"
        const val DELETING_ALL = "deletingAll"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
