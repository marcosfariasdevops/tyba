package io.gitlab.marcosfariasdev.tyba.sharedui.history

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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.isSeriesMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.DeviceChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.DeviceFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.WatchStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MatchIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArtUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetRows
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.familyFacet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Whether history recording is paused (Settings › Feed & library › History), which History says above its list. */
// why: this one flow is all of the settings History reads, so the ViewModel takes it and not the whole PrefStore, and a test fakes it with a lambda
internal fun interface HistoryPaused {
    fun observe(): Flow<Boolean>
}

/**
 * What History draws (docs/ui.md). [entries] is null until the first query answers, so the first frame is a skeleton and not "nothing watched";
 * [device] is the chip picked, back to All once its device has gone; [stats] is null while Stats is closed or loading; [expanded] holds the keys of the open chapter runs.
 * [items] is each entry's item state by "source/itemId", [sources] the installed extensions and their icons, [matches] every matched copy for the "also on" badges,
 * [density] the layout of the list and [hiddenBy] the setting that hides every entry, when one does. [filter] is what narrows the entries by media and source, and
 * [held] whether there are any before it does.
 */
@Immutable
internal data class HistoryUiState(
    val entries: List<HistoryEntry>? = null,
    val devices: List<DeviceChoice> = emptyList(),
    val device: DeviceFilter = DeviceFilter.All,
    val paused: Boolean = false,
    val showStats: Boolean = false,
    val period: StatsPeriod = StatsPeriod.WEEK,
    val stats: WatchStats? = null,
    val expanded: Set<String> = emptySet(),
    val items: Map<String, MediaItemUi> = emptyMap(),
    val sources: InstalledSources = InstalledSources(),
    val matches: MatchIndex = MatchIndex.EMPTY,
    val density: FeedDensity = LayoutScreen.HISTORY.default,
    val hiddenBy: HiddenBy? = null,
    val art: WorkArt = WorkArt.EMPTY,
    val filter: FacetFilterState = FacetFilterState(),
    val held: Boolean = false,
)

/** The values the filters of History know this entry by. */
private fun HistoryEntry.facets(): List<FacetValue> = listOf(familyFacet(type.feedKind(isSeriesMedia(follow = null))), FacetValue(FacetKind.SOURCE, source))

/**
 * The History section's state over [history] (docs/ui.md): the list narrowed by the search query, the device chip and the filters, the Stats page and its period,
 * and the open chapter runs. The query, device, filters, page, period and open runs live in [handle], so they survive process death.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class HistoryViewModel(
    private val history: HistoryRepository,
    paused: HistoryPaused,
    private val handle: SavedStateHandle,
    private val prefs: PrefStore,
    items: ItemStatusUseCase,
    installed: InstalledSourcesUseCase,
    mediaLinks: MediaLinkRepository,
    layout: LayoutDensityUseCase,
    gate: ContentGateUseCase,
    actions: ItemActions,
    private val art: WorkArtUseCase,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher], for narrowing the rows in memory. */
    defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    /** What an item's menu does on the entries. */
    val menu: ItemMenuEvents = actions.menuEvents()

    private val density = layout.density(LayoutScreen.HISTORY)

    private val queryFlow = handle.getMutableStateFlow(QUERY, "")

    /** The search query. */
    // why: a text field must read its text synchronously, so the field reads Compose state; a StateFlow collected in the UI would lag a keystroke and move the cursor
    var query: String by mutableStateOf(queryFlow.value)
        private set

    /** What narrows the entries by media and source. */
    val filters = FacetFilters(handle)

    private val picked = handle.getMutableStateFlow(DEVICE, ALL)
    private val showStats = handle.getMutableStateFlow(STATS, false)
    private val period = handle.getMutableStateFlow(PERIOD, StatsPeriod.WEEK.name)
    private val expanded = handle.getMutableStateFlow(EXPANDED, emptyList<String>())
    private val zone = systemTimeZone()

    private val devices = history.deviceChoices()

    // why: a chip that went away (a removed device with no entries left) falls back to All. The saved key itself stays in the handle, and deviceChoices()
    // emits the stored devices first (Room's first answer), so a chip restored after process death holds rather than flashing All
    private val filter: Flow<DeviceFilter> = combine(picked, devices) { key, list -> decode(key).takeIf { d -> d == DeviceFilter.All || list.any { it.filter == d } } ?: DeviceFilter.All }
        .distinctUntilChanged()

    // why: no value until the first query answers, so uiState keeps its initial null entries until then
    private val entries: Flow<FacetRows<HistoryEntry>> = combine(queryFlow, filter) { q, f -> q to f }.flatMapLatest { (q, f) -> history.entries(q, f) }
        .map { rows -> FacetRows(rows, HistoryEntry::facets) }

    private val stats: Flow<WatchStats?> = combine(showStats, period, filter) { open, p, f -> Triple(open, p, f) }.flatMapLatest { (open, p, f) ->
        // why: null until the first query answers, so the page is blank and not "nothing watched"
        if (open) history.watchStats(periodOf(p), zone, f).onStart<WatchStats?> { emit(null) } else flowOf(null)
    }

    private val page = combine(showStats, period, stats, expanded.map { it.toSet() }) { open, p, s, e -> Page(open, periodOf(p), s, e) }

    private val narrowed = combine(entries, filters.state) { all, f -> Narrowed(all.narrowed(f.picks), all.offered(f), all.rows.isNotEmpty()) }

    private val list = combine(narrowed, devices, filter, paused.observe(), page) { n, choices, f, isPaused, p ->
        HistoryUiState(n.entries, choices, f, isPaused, p.showStats, p.period, p.stats, p.expanded, filter = n.filter, held = n.held)
    }

    private val chrome = combine(items.statuses(), installed.sources(), mediaLinks.matchIndex(), density, gate.hiddenBy(StoredList.History), ::Chrome)

    val uiState: StateFlow<HistoryUiState> = combine(list, chrome, art.observe()) { s, c, a ->
        s.copy(
            items = s.entries.orEmpty().associate { "${it.source}/${it.itemId}" to c.statuses.of(it.toPlayItem()) },
            sources = c.sources,
            matches = c.matches,
            density = c.density,
            hiddenBy = c.hiddenBy,
            art = a,
        )
    }.flowOn(defaultDispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), HistoryUiState(density = density.value, filter = filters.now))

    fun search(text: String) {
        query = text
        queryFlow.value = text
    }

    fun selectDevice(device: DeviceFilter) {
        picked.value = encode(device)
    }

    fun showStats(show: Boolean) {
        showStats.value = show
    }

    fun selectPeriod(p: StatsPeriod) {
        period.value = p.name
    }

    /** Opens or closes the chapter run under [key]. */
    fun toggleRun(key: String) {
        val open = expanded.value
        // why: an ArrayList, the list type a saved state takes on every platform
        expanded.value = ArrayList(if (key in open) open - key else open + key)
    }

    /** Takes [rows] out of history: one item, or every chapter of a run. */
    fun remove(rows: List<HistoryEntry>) {
        viewModelScope.launch { rows.forEach { history.remove(it.source, it.itemId) } }
    }

    fun clear() {
        viewModelScope.launch { history.clear() }
    }

    /** Stores the layout the View button picked. */
    fun setDensity(d: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.HISTORY.pref, d) }
    }

    /** Turns SFW mode off, the way out of a list it emptied. */
    fun turnSfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    private class Chrome(val statuses: ItemStatuses, val sources: InstalledSources, val matches: MatchIndex, val density: FeedDensity, val hiddenBy: HiddenBy?)

    private class Narrowed(val entries: List<HistoryEntry>, val filter: FacetFilterState, val held: Boolean)

    private data class Page(val showStats: Boolean, val period: StatsPeriod, val stats: WatchStats?, val expanded: Set<String>)

    private companion object {
        const val QUERY = "query"
        const val DEVICE = "device"
        const val STATS = "stats"
        const val PERIOD = "period"
        const val EXPANDED = "expanded"
        const val ALL = "all"

        // why: a saved name an update of the app has since dropped falls back to the default period, not a crash on restore
        fun periodOf(name: String): StatsPeriod = StatsPeriod.entries.firstOrNull { it.name == name } ?: StatsPeriod.WEEK

        const val UNKNOWN = "unknown"
        const val ON = "on:"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a saved state holds strings, not the sealed DeviceFilter
        fun encode(d: DeviceFilter): String = when (d) {
            DeviceFilter.All -> ALL
            DeviceFilter.Unknown -> UNKNOWN
            is DeviceFilter.On -> ON + d.deviceId
        }

        fun decode(key: String): DeviceFilter = when {
            key == UNKNOWN -> DeviceFilter.Unknown
            key.startsWith(ON) -> DeviceFilter.On(key.removePrefix(ON))
            else -> DeviceFilter.All
        }
    }
}
