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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.densityState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.FilmFacts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ListMark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.SavedWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScaleTypes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.isFilm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.seriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.workInfo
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
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.without
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What the collection and Library's list of its parts draw (docs/ui.md). [rows] is null until the first query answers, so the first frame is empty and not "nothing saved";
 * [continuing] is what the Continue row offers, [reading] the entry opened last of each work started and not completed, [sources] the number of sources of each work that has several, and [ratings] the age ratings known of the works, which the content gate reads; [covers] holds the custom covers by source and work id; [scales] is the score scale of each type that has one.
 * [picks] is the filters and the search of the list they were made in, and [draft] what the open filter editor holds. [installed] names the sources, and [facts] is what the works do not say of themselves.
 * [marks] is what is kept of the user's lists besides their works, and [listing] the work whose lists are being picked. [views] are the saved views of All works,
 * which are the lists by rules, and [pinnedRules] the ids of the pinned ones. [films] is what the content gate goes by for each film, [editing] the film whose editor is open, and [density] the layout of every list of works.
 */
@Immutable
internal data class TrackingUiState(
    val rows: List<TrackedWork>? = null,
    val continuing: List<ContinueItem> = emptyList(),
    val reading: Map<SubKey, HistoryEntry> = emptyMap(),
    val ratings: Map<SubKey, ContentRating> = emptyMap(),
    val covers: Map<Pair<String, String>, KeptImage> = emptyMap(),
    val picks: CollectionFilter = CollectionFilter(),
    val draft: CollectionFilter? = null,
    val installed: List<InstalledExtension> = emptyList(),
    val sort: TrackSort = TrackSort.UPDATED,
    val stats: Boolean = false,
    val renaming: Boolean = false,
    val deleting: Boolean = false,
    val scales: Map<ContentType, ScoreScale> = ScoreScaleTypes.associateWith { scoreScalePref(it).default },
    val marks: Map<String, ListMark> = emptyMap(),
    val listing: SubKey? = null,
    val facts: CollectionFacts = CollectionFacts(),
    val views: List<SavedView> = emptyList(),
    val pinnedRules: Set<String> = emptySet(),
    val films: Map<SubKey, FilmFacts> = emptyMap(),
    val editing: FilmEdit? = null,
    val sources: Map<SubKey, Int> = emptyMap(),
    val density: FeedDensity = LayoutScreen.LIBRARY.default,
) {
    /** Everything that narrows [list], which is what was picked in it, with [facts] when a pick needs them. */
    fun filter(list: CollectionList): CollectionFilter = picks.over(list).let { if (it.facets.asksFacts) it.copy(facts = facts) else it }

    /** What the filter editor of [list] holds; null while it is closed, also when it was open over another list. */
    fun draft(list: CollectionList): FacetSelection? = draft?.takeIf { it.list == list }?.facets

    /** What [gate] does with [work], by the rating known of it, else by its source's. */
    fun visibility(gate: ContentGate, work: TrackedWork): ContentVisibility = gate.visibility(work.source, ratingOf(gate, work), creatorOf(work), stored = true)

    /** What the history of translations keeps of [work], with the rating that [gate] goes by, so its row there is covered as its card is. */
    fun workInfo(gate: ContentGate, work: TrackedWork): WorkInfo {
        val film = films[SubKey(work.source, work.seriesId)].takeIf { work.isFilm }
        return WorkInfo(work.type, work.poster, work.url.ifEmpty { null }, ratingOf(gate, work), creatorId = film?.creatorId, creatorName = film?.creatorName)
    }

    // why: a saved work that was never opened has no rating, and is what its channel is, not what the most adult one beside it is
    private fun ratingOf(gate: ContentGate, work: TrackedWork): ContentRating? {
        val key = SubKey(work.source, work.seriesId)
        if (!work.isFilm) return ratings[key] ?: gate.creatorRating(work.source, work.seriesId)
        // why: a peer's row can come before what is kept of its film, which may be an adult one, so it stays out until that is known
        val film = films[key] ?: return ContentRating.PORNOGRAPHIC
        return film.rating ?: film.creatorId?.let { gate.creatorRating(work.source, it) }
    }

    /** Whom [work] counts at least as adult as: a series stands for itself, a film for who made it. */
    private fun creatorOf(work: TrackedWork): String? = if (work.isFilm) films[SubKey(work.source, work.seriesId)]?.creatorId else work.seriesId

    /** What [gate] does with [item]: the stricter of its entry's and its work's. */
    fun visibility(gate: ContentGate, item: ContinueItem): ContentVisibility = maxOf(gate.visibility(item.last), item.work?.let { visibility(gate, it) } ?: ContentVisibility.SHOW)

    /** What the history of translations keeps of the work of [item], with the stricter of the ratings that [visibility] goes by; of [item]'s own entry when it has no work. */
    fun workInfo(gate: ContentGate, item: ContinueItem): WorkInfo {
        val last = item.last
        val work = item.work ?: return last.workInfo()
        val ratings = listOf(last.contentRating, ratingOf(gate, work)) + listOfNotNull(creatorOf(work)?.let { gate.creatorRating(work.source, it) })
        val info = if (work.isFilm) last.workInfo() else last.seriesInfo(work.poster)
        return info.copy(rating = ratings.maxBy { gate.effective(work.source, it, stored = true) })
    }

    /** This state without what [gate] hides; blurred works stay, for their cards to blur. */
    fun shown(gate: ContentGate): TrackingUiState = copy(
        rows = rows?.filter { visibility(gate, it) != ContentVisibility.HIDE },
        continuing = continuing.filter { visibility(gate, it) != ContentVisibility.HIDE },
    )

    /** Why [gate] hides every work of [list]; null when it holds none or one shows. */
    fun hiddenBy(gate: ContentGate, list: CollectionList): HiddenBy? = gate.emptiedBy(rows.orEmpty().collection(CollectionFilter(list)), { it.source }, { ratingOf(gate, it) }, ::creatorOf, { true })

    /** The scale that scores of [type] show in; lives share the videos' and audiobooks the books', as their settings do. */
    fun scaleOf(type: ContentType): ScoreScale = scales.getValue(
        when (type) {
            ContentType.LIVE -> ContentType.VIDEO
            ContentType.AUDIOBOOK -> ContentType.BOOK
            else -> type
        },
    )
}

/** The film whose library editor is open, by source and work id, with the question before it is taken out over it when [removing]. */
internal data class FilmEdit(val film: SubKey, val removing: Boolean = false)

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

        override fun lift(gone: FacetSelection) = change(CollectionList()) { it.without(gone) }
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

    // why: empty is no work, since one always has a source and an id
    private val listing = handle.getMutableStateFlow(LISTING, ArrayList<String>())

    // why: as in listing, empty is no film
    private val editing = handle.getMutableStateFlow(EDITING, ArrayList<String>())

    private val works = combine(tracking.savedWorks(), artwork.customCovers(), tracking.listMarks(), viewEvents.stored, tracking.pinnedRules(), ::Works)

    private val density = prefs.densityState(LayoutScreen.LIBRARY)

    private val look = combine(picked, draftLines, sort, density) { p, d, order, layout -> Look(filterOf(p), draftOf(d), sortOf(order), layout) }

    private val dialogs = combine(stats, renaming, deleting, listing, editing) { s, r, d, l, e -> Dialogs(s, r, d, workOf(l), filmOf(e)) }

    // why: prefState holds the stored scales from the first frame, so a score is drawn on its own scale at once and not on the default first
    private val scaleStates = ScoreScaleTypes.map { prefs.prefState(scoreScalePref(it)) }

    private val scales = combine(scaleStates) { ScoreScaleTypes.zip(it.toList()).toMap() }

    val uiState: StateFlow<TrackingUiState> = combine(works, look, dialogs, scales, extensions.installed()) { w, n, d, s, installed ->
        TrackingUiState(w.saved.works, w.saved.continuing, w.saved.reading, w.saved.ratings, w.covers, n.picks, n.draft, installed, n.sort, d.stats, d.renaming, d.deleting, s, w.marks, d.listing, CollectionFacts(w.saved.genres, w.saved.today), w.views, w.pinnedRules, w.saved.films, d.editing, w.saved.sources, n.density)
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
            listing = workOf(listing.value),
            editing = filmOf(editing.value),
            density = density.value,
        ),
    )

    private val place = uiState.map { Triple(it.rows, it.installed, it.marks.keys) }.distinctUntilChanged().map { (rows, installed, lists) -> CollectionPlace(rows, installed, lists) }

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

    /** Has All works show the view of [list], one by rules that this device cannot show. */
    fun openBlocked(list: WorkList) {
        showStats(false)
        openView(list.key)
    }

    /** Makes the list [name] of the works that fit [picks] and returns its [WorkList.id], once the state holds it, as [createList] does. */
    suspend fun createRules(name: String, picks: FacetSelection): String {
        val id = views.create(ViewSurface.COLLECTION, name, ViewQuery(picks.toViewFacets(), sort = TrackSort.UPDATED.name))
        uiState.first { state -> state.views.any { it.id == id } }
        return workListId(WorkListKind.RULES, id)
    }

    /** Keeps the ready-made [list] as one by rules. */
    fun saveRules(list: WorkList) {
        viewModelScope.launch { views.create(ViewSurface.COLLECTION, list.name, list.query) }
    }

    /** Pins the list by rules [viewId] over the others, or lets it go. */
    fun pinRules(viewId: String, pinned: Boolean) {
        viewModelScope.launch { tracking.pinRules(viewId, pinned) }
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

    /** What to open to carry on with [work]: a film itself, else the entry left open, or the one after the entry finished last, however far it is; null when its source names none or fails. */
    suspend fun next(work: TrackedWork): PlayItem? = runCatchingExceptions { if (work.isFilm) tracking.filmItem(work) else series.entryToContinue(work.source, work.seriesId) }
        .onFailure { println("(tyba.tracking) continue on ${work.source} failed: ${it.errorText()}") }
        .getOrNull()

    fun sortBy(order: TrackSort) {
        sort.value = order.name
    }

    /** Lays out every list of works as [layout] says. */
    fun setDensity(layout: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.LIBRARY.pref, layout) }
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

    /** Opens the dialog that picks the lists of [work], or closes it for null. */
    fun pickLists(work: TrackedWork?) {
        listing.value = if (work == null) ArrayList() else arrayListOf(work.source, work.seriesId)
    }

    /** Opens the library editor of the film [work], or closes it for null. */
    fun editFilm(work: TrackedWork?) {
        editing.value = if (work == null) ArrayList() else arrayListOf(work.source, work.seriesId, false.toString())
    }

    /** Asks over the editor whether to take its film out of the library, or takes the question back. */
    fun askToRemoveFilm(ask: Boolean) {
        filmOf(editing.value)?.let { (film) -> editing.value = arrayListOf(film.source, film.creatorId, ask.toString()) }
    }

    /** Stores the edited [film]. */
    fun saveFilm(film: TrackedWork) {
        viewModelScope.launch { tracking.save(film) }
    }

    /** Takes [film] out of the library and closes its editor. */
    fun removeFilm(film: TrackedWork) {
        editFilm(null)
        viewModelScope.launch { tracking.untrack(film.source, film.seriesId) }
    }

    /** Puts [work] in the user's list [list] or takes it out. */
    fun setInList(work: TrackedWork, list: String, inList: Boolean) {
        viewModelScope.launch { tracking.setInList(work, list, inList) }
    }

    /** Makes the list [name], unless it is there, and puts [work] in it. */
    fun addToNewList(work: TrackedWork, name: String) {
        viewModelScope.launch { tracking.setInList(work, tracking.createList(name), true) }
    }

    /** Makes the list [name] and returns the name it has, once the state holds it: a list that is not in the state yet reads as deleted to its page. */
    suspend fun createList(name: String): String = tracking.createList(name).also { made -> uiState.first { it.hasList(made) } }

    /** Pins the list [name] over the others, or lets it go. */
    fun pinList(name: String, pinned: Boolean) {
        viewModelScope.launch { tracking.pinList(name, pinned) }
    }

    /** Renames tag [from] to [to] on every work and in the saved views that pick it; the caller moves its selection once this returns. */
    suspend fun renameTag(from: String, to: String) {
        tracking.renameTag(from, to)
        views.renameFacet(ViewSurface.COLLECTION, FacetKind.WORK_TAG.name, from, to)
        // why: a pick of the old name would match no work, and read as a change to the view that picks the new one
        change(typed.list) { it.renamed(FacetValue(FacetKind.WORK_TAG, from), to) }
        // why: as in createList, the page follows to a list the state has to hold
        uiState.first { it.hasList(to) }
    }

    /** Takes tag [name] off every work; the caller moves its selection once this returns. */
    suspend fun deleteTag(name: String) = tracking.deleteTag(name)

    private data class Works(val saved: SavedWorks, val covers: Map<Pair<String, String>, KeptImage>, val marks: Map<String, ListMark>, val views: List<SavedView>, val pinnedRules: Set<String>)

    private data class Look(val picks: CollectionFilter, val draft: CollectionFilter?, val sort: TrackSort, val density: FeedDensity)

    private data class Dialogs(val stats: Boolean, val renaming: Boolean, val deleting: Boolean, val listing: SubKey?, val editing: FilmEdit?)

    private companion object {
        const val VIEW = "view"
        const val PICKS = "filter"
        const val DRAFT = "draft"
        const val SORT = "sort"
        const val STATS = "stats"
        const val RENAMING = "renaming"
        const val DELETING = "deleting"
        const val LISTING = "listing"
        const val EDITING = "editing"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        fun workOf(saved: List<String>): SubKey? = if (saved.size == 2) SubKey(saved[0], saved[1]) else null

        fun filmOf(saved: List<String>): FilmEdit? = if (saved.size == 3) FilmEdit(SubKey(saved[0], saved[1]), saved[2].toBoolean()) else null

        // why: a saved state may name a value a later version dropped, which reads as nothing picked
        fun sortOf(name: String): TrackSort = TrackSort.entries.firstOrNull { it.name == name } ?: TrackSort.UPDATED

        // why: a list has a status, a family or rules and never two of them, and no name is one of each, so they share a line
        fun saved(filter: CollectionFilter): ArrayList<String> = ArrayList(listOf(filter.list.status?.name ?: filter.list.family?.name ?: filter.list.rules.orEmpty(), filter.list.tag.orEmpty(), filter.query) + filter.facets.toLines())

        fun filterOf(saved: List<String>): CollectionFilter {
            val status = TrackStatus.entries.firstOrNull { it.name == saved.getOrNull(0) }
            val family = FeedKind.entries.firstOrNull { it.name == saved.getOrNull(0) }
            // why: only the id of a list by rules has its kind and a colon before its key
            val rules = saved.getOrNull(0)?.takeIf { ':' in it }
            return CollectionFilter(CollectionList(status, saved.getOrNull(1)?.ifEmpty { null }, family, rules), facetSelectionOf(saved.drop(3)), saved.getOrNull(2).orEmpty())
        }

        fun draftOf(saved: List<String>): CollectionFilter? = if (saved.isEmpty()) null else filterOf(saved)
    }
}
