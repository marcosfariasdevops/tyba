package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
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

/** One list of the collection (docs/library.md): the works of [status], the works tagged [tag], or, with neither, every saved work. */
@Immutable
internal data class CollectionList(val status: TrackStatus? = null, val tag: String? = null)

/** What the collection shows (docs/library.md): the works of [list], narrowed by the picks of [facets] and the words of [query]. */
@Immutable
internal data class CollectionFilter(val list: CollectionList = CollectionList(), val facets: FacetSelection = FacetSelection(), val query: String = "") {
    /** What of this filter holds in [open]: all of it in its own list, and in another the media alone, which every list keeps. */
    fun over(open: CollectionList): CollectionFilter = if (open == list) this else CollectionFilter(open, facets.only(FacetKind.MEDIA))
}

/** What each facet of the collection supports: several values, included or excluded. */
internal val collectionFacets = FacetCapabilities(exclude = true)

/** The facet value of a media family, one of [FeedKind]'s. */
internal fun mediaFacet(family: FeedKind) = FacetValue(FacetKind.MEDIA, family.name)

/** The works that fit every part of [by], in the order of [sort]. */
internal fun List<TrackedWork>.collection(by: CollectionFilter, sort: TrackSort = TrackSort.UPDATED): List<TrackedWork> {
    val search = TextSearch(by.query)
    val narrowed = by.facets != FacetSelection()
    return filter { w ->
        (by.list.status == null || w.status == by.list.status) &&
            (by.list.tag == null || by.list.tag in w.tagList) &&
            (!narrowed || by.facets.matches(facets(w.family, w.source, w.status, w.tagList))) &&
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
    val takesItems = by.list.tag == null && (by.list.status == null || by.list.status == TrackStatus.CURRENT)
    return filter { c ->
        val work = c.work
        if (work == null) takesItems && by.facets.matches(facets(c.last.type.feedKind(), c.last.source, TrackStatus.CURRENT, emptyList())) else (work.source to work.seriesId) in here
    }
}

private fun facets(family: FeedKind, source: String, status: TrackStatus, tags: List<String>): Map<FacetKind, Set<FacetValue>> = mapOf(
    FacetKind.MEDIA to setOf(mediaFacet(family)),
    FacetKind.SOURCE to setOf(FacetValue(FacetKind.SOURCE, source)),
    FacetKind.STATUS to setOf(FacetValue(FacetKind.STATUS, status.name)),
    FacetKind.WORK_TAG to tags.mapTo(HashSet()) { FacetValue(FacetKind.WORK_TAG, it) },
)

/**
 * The values the filters of [list] offer by facet, in the order the editor shows them: what its [works] hold, and what one of [picks] holds already, so a
 * pick that finds nothing any more can still be lifted. A facet with nothing to choose between is left out, and so is the part the list itself sets.
 */
internal fun collectionOffers(list: CollectionList, works: List<TrackedWork>, picks: List<FacetSelection>): Map<FacetKind, List<FacetValue>> = buildMap {
    fun offer(kind: FacetKind, held: List<String>, order: Comparator<String>, atLeast: Int = 2) {
        val picked = picks.flatMap { it.included[kind].orEmpty() + it.excluded[kind].orEmpty() }.map { it.id }
        val ids = (held + picked).distinct()
        if (ids.size >= atLeast || picked.isNotEmpty()) put(kind, ids.sortedWith(order).map { FacetValue(kind, it) })
    }
    val families = FeedKind.entries.map { it.name }
    val statuses = TrackStatus.entries.map { it.name }
    offer(FacetKind.MEDIA, works.map { it.family.name }, compareBy { families.indexOf(it) })
    if (list.status == null) offer(FacetKind.STATUS, works.map { it.status.name }, compareBy { statuses.indexOf(it) })
    if (list.tag == null) offer(FacetKind.WORK_TAG, trackTags(works), compareBy { it.lowercase() }, atLeast = 1)
    offer(FacetKind.SOURCE, works.map { it.source }, naturalOrder())
}

/** The one media family these facets include, when that is all they say of the media. */
internal val FacetSelection.singleFamily: FeedKind?
    get() = included[FacetKind.MEDIA]?.singleOrNull()?.takeIf { excluded[FacetKind.MEDIA].isNullOrEmpty() }?.let { picked -> FeedKind.entries.firstOrNull { it.name == picked.id } }

/** These picks with [value] called [id]. */
internal fun FacetSelection.renamed(value: FacetValue, id: String): FacetSelection {
    fun Map<FacetKind, Set<FacetValue>>.renamed() = mapValues { (_, values) -> values.mapTo(LinkedHashSet()) { if (it == value) it.copy(id = id) else it } }
    return FacetSelection(included.renamed(), excluded.renamed())
}

/** The picks of the facet [kind] alone. */
internal fun FacetSelection.only(kind: FacetKind): FacetSelection = FacetSelection(included.filterKeys { it == kind }, excluded.filterKeys { it == kind })
