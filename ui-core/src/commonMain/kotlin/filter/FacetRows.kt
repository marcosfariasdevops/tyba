package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind

/** The facet value of a media family. */
fun familyFacet(family: FeedKind): FacetValue = FacetValue(FacetKind.MEDIA, family.name)

/** The media family this value of [FacetKind.MEDIA] names. */
val FacetValue.family: FeedKind? get() = if (kind == FacetKind.MEDIA) FeedKind.entries.firstOrNull { it.name == id } else null

/** The one media family these picks include, when that is all they say of the media: the quick chip that is on. */
val FacetSelection.quickFamily: FeedKind?
    get() = included[FacetKind.MEDIA]?.singleOrNull()?.takeIf { excluded[FacetKind.MEDIA].isNullOrEmpty() }?.family

/** How many media values these picks show, or 0 when they hide some: what the quick row calls a mix that is no single family. */
val FacetSelection.shownMedia: Int get() = if (excluded[FacetKind.MEDIA].isNullOrEmpty()) included[FacetKind.MEDIA].orEmpty().size else 0

/**
 * The [rows] of one local list with the facet values of each ([facetsOf]), read once for both what the filters offer and what they leave. Every row the list
 * holds is here, so an offer never comes from a source or claims more than is loaded.
 */
class FacetRows<T>(val rows: List<T>, facetsOf: (T) -> List<FacetValue>) {
    private val facets = rows.map { row -> facetsOf(row).groupBy { it.kind }.mapValues { (_, values) -> values.toSet() } }

    /** The rows [picks] leave, in their order. */
    fun narrowed(picks: FacetSelection): List<T> = if (picks.activeCount == 0) rows else rows.filterIndexed { i, _ -> picks.matches(facets[i]) }

    /**
     * [state] with what its filters offer by facet: the values the rows hold, and what is picked already, so that a pick that finds nothing any more can still be
     * lifted. A facet that would keep every row is left out, as it has nothing to choose between. [order] ranks the ids of a facet; the others go by id after
     * them, and media by family.
     */
    fun offered(state: FacetFilterState, order: Map<FacetKind, List<String>> = emptyMap()): FacetFilterState {
        val picks = listOfNotNull(state.picks, state.draft)
        return state.copy(offers = FacetKind.entries.mapNotNull { kind -> offer(kind, picks, order[kind].orEmpty())?.let { kind to it } }.toMap())
    }

    private fun offer(kind: FacetKind, picks: List<FacetSelection>, order: List<String>): List<FacetValue>? {
        val picked = picks.flatMapTo(LinkedHashSet()) { it.included[kind].orEmpty() + it.excluded[kind].orEmpty() }
        val held = facets.flatMapTo(LinkedHashSet()) { it[kind].orEmpty() }
        val chooses = held.size > 1 || (held.isNotEmpty() && facets.any { it[kind].isNullOrEmpty() })
        if (!chooses && picked.isEmpty()) return null
        val ranks = if (kind == FacetKind.MEDIA) FeedKind.entries.map { it.name } else order
        return (held + picked).sortedWith(compareBy({ v -> ranks.indexOf(v.id).let { if (it < 0) ranks.size else it } }, { it.id }))
    }
}
