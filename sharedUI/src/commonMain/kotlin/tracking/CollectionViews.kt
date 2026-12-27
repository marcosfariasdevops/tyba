package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.trackTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.fit
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.toFacetSelection

private val collectionViewFacets = (setOf(FacetKind.MEDIA, FacetKind.STATUS, FacetKind.WORK_TAG, FacetKind.SOURCE) + ruleFacets).mapTo(HashSet()) { it.name }

/** What this device has for a view of the collection to pick: the tags and sources of the saved [works], null while they are not known, the [installed] sources and the user's [lists] kept with no work in them. */
internal class CollectionPlace(works: List<TrackedWork>? = null, installed: List<InstalledExtension> = emptyList(), lists: Set<String> = emptySet()) {
    private val tags = works?.let { trackTags(it).toSet() + lists }
    private val sources = works?.mapTo(HashSet()) { it.source }?.plus(installed.map { it.id })

    /** [view] on this device; unreadable when it asks for a family, a status or a rule this version does not have. */
    fun fit(view: SavedView): ViewFit = view.fit(collectionViewFacets) { facet ->
        val here = when (facet.kind) {
            FacetKind.WORK_TAG.name -> tags == null || facet.id in tags
            FacetKind.SOURCE.name -> sources == null || facet.id in sources
            else -> true
        }
        facet.takeIf { here }
    }.let { if (view.query.facets.all(::known)) it else it.copy(unreadable = true) }

    private fun known(facet: ViewFacet): Boolean = when (facet.kind) {
        FacetKind.MEDIA.name -> FeedKind.entries.any { it.isFamily && it.name == facet.id }
        FacetKind.STATUS.name -> TrackStatus.entries.any { it.name == facet.id }
        else -> ruleFacets.none { it.name == facet.kind && !it.isRule(facet.id) }
    }
}

/** The filters and the search this query asks of all the saved works, over [facts]. A pick that is gone stays one, since it matches no work and its chip lifts it. */
internal fun ViewQuery.collectionFilter(facts: CollectionFacts = CollectionFacts()): CollectionFilter = CollectionFilter(facets = facets.toFacetSelection(), query = text.orEmpty(), facts = facts)

/** The order this query asks for; the default one for a view that names none this version knows. */
internal fun ViewQuery.collectionSort(): TrackSort = TrackSort.entries.firstOrNull { it.name == sort } ?: TrackSort.UPDATED

/** Whether all the saved works under [filter] in the order of [order] are what this query asks for; one with no search leaves the search alone. */
internal fun ViewQuery.shows(filter: CollectionFilter, order: TrackSort): Boolean = facets.toFacetSelection() == filter.facets && collectionSort() == order && (text == null || text == filter.query.trim())
