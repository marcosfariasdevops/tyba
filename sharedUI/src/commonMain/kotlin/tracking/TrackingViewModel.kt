package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.SavedWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScaleTypes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewSurface
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsUi
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.StoredViews
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.facetSelectionOf
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.savedViewsUi
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.toLines
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.toViewFacets
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The custom covers by source and work id. A ByteArray compares by reference, so a plain map would make every re-query look like a change in the state;
 * this compares the bytes.
 */
internal class Covers(private val bytes: Map<Pair<String, String>, ByteArray>) {
    operator fun get(key: Pair<String, String>): ByteArray? = bytes[key]

    override fun equals(other: Any?): Boolean = other is Covers && bytes.keys == other.bytes.keys && bytes.all { (k, v) -> v.contentEquals(other.bytes.getValue(k)) }

    override fun hashCode(): Int = bytes.entries.fold(0) { h, (k, v) -> h + 31 * k.hashCode() + v.contentHashCode() }
}

/**
 * What the collection and Library's list of its parts draw (docs/ui.md). [rows] is null until the first query answers, so the first frame is empty and not "nothing saved";
 * [continuing] is what the Continue row offers, [reading] the entry opened last of each work started and not completed, and [ratings] the age ratings known of the works, which the content gate reads; [covers] holds the custom covers by source and work id; [scales] is the score scale of each type that has one.
 * [picks] is the filters and the search of the list they were made in, and [draft] what the open filter editor holds. [installed] names the sources.
 */
@Immutable
internal data class TrackingUiState(
    val rows: List<TrackedWork>? = null,
    val continuing: List<ContinueItem> = emptyList(),
    val reading: Map<SubKey, HistoryEntry> = emptyMap(),
    val ratings: Map<SubKey, ContentRating> = emptyMap(),
    val covers: Covers = Covers(emptyMap()),
    val picks: CollectionFilter = CollectionFilter(),
    val draft: CollectionFilter? = null,
    val installed: List<InstalledExtension> = emptyList(),
    val sort: TrackSort = TrackSort.UPDATED,
    val stats: Boolean = false,
    val renaming: Boolean = false,
    val deleting: Boolean = false,
    val scales: Map<ContentType, ScoreScale> = ScoreScaleTypes.associateWith { scoreScalePref(it).default },
) {
    /** Everything that narrows [list], which is what was picked in it. */
    fun filter(list: CollectionList): CollectionFilter = picks.over(list)

    /** What the filter editor of [list] holds; null while it is closed, also when it was open over another list. */
    fun draft(list: CollectionList): FacetSelection? = draft?.takeIf { it.list == list }?.facets

    /** What [gate] does with [work], by the rating known of it, else by its source's. */
    fun visibility(gate: ContentGate, work: TrackedWork): ContentVisibility = gate.visibility(work.source, ratingOf(gate, work), work.seriesId, stored = true)

    // why: a saved work that was never opened has no rating, and is what its channel is, not what the most adult one beside it is
    private fun ratingOf(gate: ContentGate, work: TrackedWork): ContentRating? = ratings[SubKey(work.source, work.seriesId)] ?: gate.creatorRating(work.source, work.seriesId)

    /** What [gate] does with [item]: the stricter of its entry's and its work's. */
    fun visibility(gate: ContentGate, item: ContinueItem): ContentVisibility = maxOf(gate.visibility(item.last), item.work?.let { visibility(gate, it) } ?: ContentVisibility.SHOW)

    /** This state without what [gate] hides; blurred works stay, for their cards to blur. */
    fun shown(gate: ContentGate): TrackingUiState = copy(
        rows = rows?.filter { visibility(gate, it) != ContentVisibility.HIDE },
        continuing = continuing.filter { visibility(gate, it) != ContentVisibility.HIDE },
    )

    /** Why [gate] hides every work of [list]; null when it holds none or one shows. */
    fun hiddenBy(gate: ContentGate, list: CollectionList): HiddenBy? = gate.emptiedBy(rows.orEmpty().collection(CollectionFilter(list)), { it.source }, { ratingOf(gate, it) }, { it.seriesId }, { true })

    /** The scale that scores of [type] show in; lives share the videos' and audiobooks the books', as their settings do. */
    fun scaleOf(type: ContentType): ScoreScale = scales.getValue(
        when (type) {
            ContentType.LIVE -> ContentType.VIDEO
            ContentType.AUDIOBOOK -> ContentType.BOOK
            else -> type
        },
    )
}

/**
 * The collection's state over [tracking] and [artwork] (docs/ui.md): every saved work, what to continue ([series] names the entry), the custom covers, the
 * filters with their editor's draft, the search, the sort, the Statistics page and the rename and delete dialogs of a tag. All of it but the rows lives in
 * [handle], so it survives process death, and no filter writes a preference. Which list is open stays with Library's selection.
 */
internal class TrackingViewModel(
    private val tracking: TrackingRepository,
    private val series: SeriesRepository,
    artwork: ArtworkRepository,
    extensions: ExtensionRepository,
    handle: SavedStateHandle,
    private val prefs: PrefStore,
    private val views: SavedViewRepository,
) : ViewModel() {
    /** What the picker of All works' saved views does (docs/ui.md). */
    val viewEvents: SavedViewsEvents = object : SavedViewsEvents(views, ViewSurface.COLLECTION, viewModelScope) {
        override fun open(id: String?) = openView(id)

        override fun now(search: Boolean, changing: SavedView?): ViewQuery = viewNow(search)

        override fun shown(id: String) {
            activeView.value = id
        }
    }

    private val startView = views.startView(ViewSurface.COLLECTION)

    // why: each state below takes the view the collection opens with only while the handle holds none, so a restored collection stays as the user left it
    private val start = viewEvents.stored.value.firstOrNull { it.id == startView.value }
    private val activeView = handle.getMutableStateFlow(VIEW, start?.id.orEmpty())

    // why: one value holds the list a pick belongs to and the picks, so a pick and the list it was made in never part
    private val picked = handle.getMutableStateFlow(PICKS, saved(start?.query?.collectionFilter() ?: CollectionFilter()))

    // why: empty is a closed editor, since an open one names its list even with no pick
    private val draftLines = handle.getMutableStateFlow(DRAFT, ArrayList<String>())
    private val sort = handle.getMutableStateFlow(SORT, (start?.query?.collectionSort() ?: TrackSort.UPDATED).name)
    private val stats = handle.getMutableStateFlow(STATS, false)
    private val renaming = handle.getMutableStateFlow(RENAMING, false)
    private val deleting = handle.getMutableStateFlow(DELETING, false)

    // why: the search field reads its text in the frame it is typed; the filtered list follows through the state
    private var typed: CollectionFilter by mutableStateOf(filterOf(picked.value))

    private val works = combine(tracking.savedWorks(), artwork.customCovers()) { saved, covers -> Works(saved, Covers(covers)) }

    private val narrowing = combine(picked, draftLines, sort) { p, d, order -> Narrowing(filterOf(p), draftOf(d), sortOf(order)) }

    private val dialogs = combine(stats, renaming, deleting) { s, r, d -> Dialogs(s, r, d) }

    // why: prefState holds the stored scales from the first frame, so a score is drawn on its own scale at once and not on the default first
    private val scaleStates = ScoreScaleTypes.map { prefs.prefState(scoreScalePref(it)) }

    private val scales = combine(scaleStates) { ScoreScaleTypes.zip(it.toList()).toMap() }

    val uiState: StateFlow<TrackingUiState> = combine(works, narrowing, dialogs, scales, extensions.installed()) { w, n, d, s, installed ->
        TrackingUiState(w.saved.works, w.saved.continuing, w.saved.reading, w.saved.ratings, w.covers, n.picks, n.draft, installed, n.sort, d.stats, d.renaming, d.deleting, s)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        // why: the first frame already shows what the handle restored, before the rows answer
        TrackingUiState(
            picks = filterOf(picked.value),
            draft = draftOf(draftLines.value),
            sort = sortOf(sort.value),
            stats = stats.value,
            renaming = renaming.value,
            deleting = deleting.value,
            scales = ScoreScaleTypes.zip(scaleStates.map { it.value }).toMap(),
        ),
    )

    private val place = uiState.map { it.rows to it.installed }.distinctUntilChanged().map { (rows, installed) -> CollectionPlace(rows, installed) }

    /** The saved views of All works and the one it shows (docs/ui.md). */
    val savedViews: StateFlow<SavedViewsUi> = combine(combine(viewEvents.stored, startView, activeView, ::StoredViews), place, picked, sort) { stored, place, lines, order ->
        val now = filterOf(lines).over(CollectionList())
        savedViewsUi(
            stored,
            place::fit,
            shows = { view -> (view?.query ?: ViewQuery()).shows(now, sortOf(order)) },
            picks = now.facets.toViewFacets(),
            canSave = true,
            search = now.query,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), SavedViewsUi())

    /** The text in [list]'s search field. */
    fun query(list: CollectionList): String = typed.over(list).query

    /** Picks [status] on the quick chips of [list], in place of every other status pick, or All (null). */
    fun pickStatus(list: CollectionList, status: TrackStatus?) {
        change(list) { facets -> facets.clear(FacetKind.STATUS).let { if (status == null) it else it.include(statusFacet(status), collectionFacets) } }
    }

    // why: the chips stay in reach beside the editor's pane, and Apply would put back what one of them changed since the editor opened
    private fun change(list: CollectionList, by: (FacetSelection) -> FacetSelection) {
        draftOf(draftLines.value)?.takeIf { it.list == list }?.let { stage(it.copy(facets = by(it.facets))) }
        narrow(list, by(typed.over(list).facets))
    }

    /** Finds [text] in [list]. */
    fun search(list: CollectionList, text: String) = keep(typed.over(list).copy(query = text))

    /** Takes the pick [value] off [list]. */
    fun removeFilter(list: CollectionList, value: FacetValue) = change(list) { it.clear(value) }

    /** Takes every pick that has a chip of its own off [list], with the saved view they came from: not the search, nor a single status, which the quick chips show. */
    fun clearApplied(list: CollectionList) {
        leaveView(list)
        val now = typed.over(list).facets
        val kept = if (now.singleStatus == null) null else FacetKind.STATUS
        val lifted = (now.included.values + now.excluded.values).flatten().filter { it.kind != kept }
        change(list) { facets -> lifted.fold(facets) { rest, value -> rest.clear(value) } }
    }

    /** Takes every filter, the saved view and the search off [list]. */
    fun clearFilters(list: CollectionList) {
        leaveView(list)
        change(list) { FacetSelection() }
        keep(CollectionFilter(list))
    }

    private fun leaveView(list: CollectionList) {
        if (list == CollectionList()) activeView.value = ""
    }

    private fun openView(id: String?) {
        val query = if (id == null) ViewQuery() else viewEvents.stored.value.firstOrNull { it.id == id }?.query ?: return
        closeEditor()
        activeView.value = id.orEmpty()
        keep(query.collectionFilter())
        sortBy(query.collectionSort())
    }

    private fun viewNow(search: Boolean): ViewQuery {
        val now = typed.over(CollectionList())
        val sources = uiState.value.installed.associate { it.id to it.name }
        val facets = now.facets.toViewFacets { value -> sources[value.id].takeIf { value.kind == FacetKind.SOURCE } }
        return ViewQuery(facets, sort = sort.value, text = now.query.trim().takeIf { search && it.isNotEmpty() })
    }

    /** Opens the filter editor of [list] on what narrows it now. */
    fun openEditor(list: CollectionList) = stage(typed.over(list).copy(query = ""))

    /** Includes ([Polarity.INCLUDE]), excludes or lifts (null) [value] in the open editor, without touching the list. */
    fun edit(value: FacetValue, to: Polarity?) {
        val draft = draftOf(draftLines.value) ?: return
        val facets = when (to) {
            Polarity.INCLUDE -> draft.facets.include(value, collectionFacets)
            Polarity.EXCLUDE -> draft.facets.exclude(value, collectionFacets)
            null -> draft.facets.clear(value)
        }
        stage(draft.copy(facets = facets))
    }

    /** Clears the editor's draft and keeps it open. */
    fun resetEditor() {
        draftOf(draftLines.value)?.let { stage(CollectionFilter(it.list)) }
    }

    /** Commits the editor's draft to the list it was opened over, and closes it. */
    fun applyEditor() {
        draftOf(draftLines.value)?.let { narrow(it.list, it.facets) }
        closeEditor()
    }

    /** Closes the editor without its edits. */
    fun closeEditor() {
        draftLines.value = ArrayList()
    }

    private fun narrow(list: CollectionList, facets: FacetSelection) = keep(typed.over(list).copy(facets = facets))

    private fun keep(picks: CollectionFilter) {
        typed = picks
        picked.value = saved(picks)
    }

    private fun stage(draft: CollectionFilter) {
        draftLines.value = saved(draft)
    }

    /** What to open to carry on with [work]: the entry left open, or the one after the entry finished last, however far it is; null when its source names none or fails. */
    suspend fun next(work: TrackedWork): PlayItem? = runCatchingExceptions { series.entryToContinue(work.source, work.seriesId) }
        .onFailure { println("(tyba.tracking) continue on ${work.source} failed: ${it.errorText()}") }
        .getOrNull()

    fun sortBy(order: TrackSort) {
        sort.value = order.name
    }

    fun showStats(show: Boolean) {
        stats.value = show
    }

    fun renaming(open: Boolean) {
        renaming.value = open
    }

    fun deleting(open: Boolean) {
        deleting.value = open
    }

    /** Turns SFW mode off, the way out of a list it emptied. */
    fun turnSfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    /** Moves [work] to [status] from its menu. */
    fun setStatus(work: TrackedWork, status: TrackStatus) {
        viewModelScope.launch { tracking.setStatus(work.source, work.seriesId, status) }
    }

    /** Renames tag [from] to [to] on every work and in the saved views that pick it; the caller moves its selection once this returns. */
    suspend fun renameTag(from: String, to: String) {
        tracking.renameTag(from, to)
        views.renameFacet(ViewSurface.COLLECTION, FacetKind.WORK_TAG.name, from, to)
        // why: a pick of the old name would match no work, and read as a change to the view that picks the new one
        change(typed.list) { it.renamed(FacetValue(FacetKind.WORK_TAG, from), to) }
    }

    /** Takes tag [name] off every work; the caller moves its selection once this returns. */
    suspend fun deleteTag(name: String) = tracking.deleteTag(name)

    private data class Works(val saved: SavedWorks, val covers: Covers)

    private data class Narrowing(val picks: CollectionFilter, val draft: CollectionFilter?, val sort: TrackSort)

    private data class Dialogs(val stats: Boolean, val renaming: Boolean, val deleting: Boolean)

    private companion object {
        const val VIEW = "view"
        const val PICKS = "filter"
        const val DRAFT = "draft"
        const val SORT = "sort"
        const val STATS = "stats"
        const val RENAMING = "renaming"
        const val DELETING = "deleting"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a saved state may name a value a later version dropped, which reads as nothing picked
        fun sortOf(name: String): TrackSort = TrackSort.entries.firstOrNull { it.name == name } ?: TrackSort.UPDATED

        // why: a list has a status or a family and never both, and no name is one of each, so they share a line
        fun saved(filter: CollectionFilter): ArrayList<String> = ArrayList(listOf(filter.list.status?.name ?: filter.list.family?.name.orEmpty(), filter.list.tag.orEmpty(), filter.query) + filter.facets.toLines())

        fun filterOf(saved: List<String>): CollectionFilter {
            val status = TrackStatus.entries.firstOrNull { it.name == saved.getOrNull(0) }
            val family = FeedKind.entries.firstOrNull { it.name == saved.getOrNull(0) }
            return CollectionFilter(CollectionList(status, saved.getOrNull(1)?.ifEmpty { null }, family), facetSelectionOf(saved.drop(3)), saved.getOrNull(2).orEmpty())
        }

        fun draftOf(saved: List<String>): CollectionFilter? = if (saved.isEmpty()) null else filterOf(saved)
    }
}
