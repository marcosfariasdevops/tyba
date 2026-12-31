package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.family
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.inOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.trackTags
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetCapabilities
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.familyFacet

/** One list of the collection (docs/library.md): the works of [family], of [status] or tagged [tag], or, with none of them, every saved work. [rules] is the id of a [WorkList] that rules fill, which finds its works itself. */
@Immutable
internal data class CollectionList(val status: TrackStatus? = null, val tag: String? = null, val family: FeedKind? = null, val rules: String? = null)

/** What the collection shows (docs/library.md): the works of [list], narrowed by the picks of [facets] and the words of [query]; [facts] is what the picks that ask more than the works say are matched with. */
@Immutable
internal data class CollectionFilter(val list: CollectionList = CollectionList(), val facets: FacetSelection = FacetSelection(), val query: String = "", val facts: CollectionFacts = CollectionFacts()) {
    /** What of this filter holds in [open]: all of it in its own list and nothing in another. */
    fun over(open: CollectionList): CollectionFilter = if (open == list) this else CollectionFilter(open)
}

/** What each facet of the collection supports: several values, included or excluded. */
internal val collectionFacets = FacetCapabilities(exclude = true)

/** What each saved work has of every facet of the collection, by [facts]; each is worked out once, for lists that ask the same works many things. One state's works alone go through it, since it knows a work by its source and id. */
internal class WorkFacets(private val facts: CollectionFacts) {
    private val known = HashMap<SubKey, Map<FacetKind, Set<FacetValue>>>()

    fun of(work: TrackedWork): Map<FacetKind, Set<FacetValue>> = known.getOrPut(SubKey(work.source, work.seriesId)) { facets(work.families, work.source, work.status, work.tagList) + facts.facetsOf(work) }
}

/** The works that fit every part of [by], in the order of [sort]; [facets] are theirs by the facts of [by]. */
internal fun List<TrackedWork>.collection(by: CollectionFilter, sort: TrackSort = TrackSort.UPDATED, facets: WorkFacets = WorkFacets(by.facts)): List<TrackedWork> {
    val search = TextSearch(by.query)
    val narrowed = by.facets != FacetSelection()
    return filter { w ->
        (by.list.status == null || w.status == by.list.status) &&
            (by.list.tag == null || by.list.tag in w.tagList) &&
            (by.list.family == null || w.family == by.list.family) &&
            (!narrowed || by.facets.matches(facets.of(w))) &&
            search.matches(w.tagList + w.title)
    }.inOrder(sort)
}

/**
 * What a list narrowed by [by] continues, given the [works] it shows: those works, and the items of no saved work, which count as in progress and have
 * no tag. A search offers nothing to continue.
 */
internal fun List<ContinueItem>.continuing(by: CollectionFilter, works: List<TrackedWork>): List<ContinueItem> {
    if (by.query.isNotBlank()) return emptyList()
    val here = works.mapTo(HashSet()) { it.source to it.seriesId }
    val takesItems = by.list.tag == null && by.list.rules == null && (by.list.status == null || by.list.status == TrackStatus.CURRENT)
    return filter { c ->
        val work = c.work
        if (work != null) return@filter (work.source to work.seriesId) in here
        val family = c.last.type.feedKind()
        takesItems && (by.list.family == null || by.list.family == family) && by.facets.matches(facets(setOf(family), c.last.source, TrackStatus.CURRENT, emptyList()))
    }
}

// why: a film was among the videos before it had a family, and a saved view or a list by rules may still ask for them
private val TrackedWork.families: Set<FeedKind> get() = if (family == FeedKind.FILMS) setOf(FeedKind.FILMS, FeedKind.VIDEOS) else setOf(family)

private fun facets(families: Set<FeedKind>, source: String, status: TrackStatus, tags: List<String>): Map<FacetKind, Set<FacetValue>> = mapOf(
    FacetKind.MEDIA to families.mapTo(HashSet(), ::familyFacet),
    FacetKind.SOURCE to setOf(FacetValue(FacetKind.SOURCE, source)),
    FacetKind.STATUS to setOf(statusFacet(status)),
    FacetKind.WORK_TAG to tags.mapTo(HashSet()) { FacetValue(FacetKind.WORK_TAG, it) },
)

/**
 * The values the filters of [list] offer by facet, in the order the editor shows them: what its [works] hold, and what one of [picks] holds already, so a
 * pick that finds nothing any more can still be lifted. A facet with nothing to choose between is left out, and so is the part the list itself sets. [facts] says what the works do not. A list by
 * rules is narrowed already, so it offers the statuses it holds alone.
 */
internal fun collectionOffers(list: CollectionList, works: List<TrackedWork>, picks: List<FacetSelection>, facts: CollectionFacts = CollectionFacts()): Map<FacetKind, List<FacetValue>> = buildMap {
    fun offer(kind: FacetKind, held: List<String>, order: Comparator<String>, atLeast: Int = 2) {
        val picked = picks.flatMap { it.included[kind].orEmpty() + it.excluded[kind].orEmpty() }.map { it.id }
        val ids = (held + picked).distinct()
        if (ids.size >= atLeast || picked.isNotEmpty()) put(kind, ids.sortedWith(order).map { FacetValue(kind, it) })
    }
    val families = FeedKind.entries.map { it.name }
    val statuses = TrackStatus.entries.map { it.name }
    if (list.rules != null) {
        offer(FacetKind.STATUS, works.map { it.status.name }, compareBy { statuses.indexOf(it) }, atLeast = 1)
        return@buildMap
    }
    if (list.family == null) offer(FacetKind.MEDIA, works.map { it.family.name }, compareBy { families.indexOf(it) })
    if (list.status == null) offer(FacetKind.STATUS, works.map { it.status.name }, compareBy { statuses.indexOf(it) })
    if (list.tag == null) offer(FacetKind.WORK_TAG, trackTags(works), compareBy { it.lowercase() }, atLeast = 1)
    putAll(ruleOffers(works, picks, facts))
    offer(FacetKind.SOURCE, works.map { it.source }, naturalOrder())
}

/** The one status these facets include, when that is all they say of the statuses: what the quick chips pick. */
internal val FacetSelection.singleStatus: TrackStatus?
    get() = included[FacetKind.STATUS]?.singleOrNull()?.takeIf { excluded[FacetKind.STATUS].isNullOrEmpty() }?.let { picked -> TrackStatus.entries.firstOrNull { it.name == picked.id } }

/** The facet value of a status. */
internal fun statusFacet(status: TrackStatus) = FacetValue(FacetKind.STATUS, status.name)

/** These picks with [value] called [id]. */
internal fun FacetSelection.renamed(value: FacetValue, id: String): FacetSelection {
    fun Map<FacetKind, Set<FacetValue>>.renamed() = mapValues { (_, values) -> values.mapTo(LinkedHashSet()) { if (it == value) it.copy(id = id) else it } }
    return FacetSelection(included.renamed(), excluded.renamed())
}

/** The picks of the facet [kind] alone. */
internal fun FacetSelection.only(kind: FacetKind): FacetSelection = FacetSelection(included.filterKeys { it == kind }, excluded.filterKeys { it == kind })
