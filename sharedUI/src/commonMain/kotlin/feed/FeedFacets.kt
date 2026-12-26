package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue

/** Hide finished as the editor's draft holds it: excluding the finished status. A screen keeps it apart from its picks, as its own choice over the preference. */
internal val watchedFacet: FacetValue = FacetValue(FacetKind.STATUS, "watched")

/** Whether this draft hides finished items. */
internal val FacetSelection.hidesWatched: Boolean get() = watchedFacet in excluded[FacetKind.STATUS].orEmpty()

/** This draft with Hide finished set to [hide]. */
internal fun FacetSelection.withHideWatched(hide: Boolean): FacetSelection {
    val rest = excluded - FacetKind.STATUS
    return FacetSelection(included, if (hide) rest + (FacetKind.STATUS to setOf(watchedFacet)) else rest)
}

/** This draft with its [FeedFilter] facets replaced by [filter]'s, keeping Hide finished. */
internal fun FacetSelection.withFilter(filter: FeedFilter): FacetSelection = filter.toFacetSelection().withHideWatched(hidesWatched)

/**
 * The Feed filter's facet picks: the single included group and its exclusions, media types and series, sources, source categories, and upload
 * frequencies, included and excluded. Subscriptions stay out of the selection.
 */
public fun FeedFilter.toFacetSelection(): FacetSelection {
    val included = buildMap<FacetKind, Set<FacetValue>> {
        groupId?.let { put(FacetKind.GROUP, setOf(FacetValue(FacetKind.GROUP, it.toString()))) }
        if (types.isNotEmpty() || series) put(FacetKind.MEDIA, mediaFacets(types, series))
        if (sources.isNotEmpty()) put(FacetKind.SOURCE, sources.map { FacetValue(FacetKind.SOURCE, it) }.toSet())
        if (categories.isNotEmpty()) put(FacetKind.SOURCE_CATEGORY, categories.map { FacetValue(FacetKind.SOURCE_CATEGORY, it) }.toSet())
        if (frequencies.isNotEmpty()) put(FacetKind.FREQUENCY, frequencies.map { FacetValue(FacetKind.FREQUENCY, it.name) }.toSet())
    }
    val excluded = buildMap<FacetKind, Set<FacetValue>> {
        if (excludedGroups.isNotEmpty()) put(FacetKind.GROUP, excludedGroups.map { FacetValue(FacetKind.GROUP, it.toString()) }.toSet())
        if (excludedTypes.isNotEmpty() || excludedSeries) put(FacetKind.MEDIA, mediaFacets(excludedTypes, excludedSeries))
        if (excludedSources.isNotEmpty()) put(FacetKind.SOURCE, excludedSources.map { FacetValue(FacetKind.SOURCE, it) }.toSet())
        if (excludedCategories.isNotEmpty()) put(FacetKind.SOURCE_CATEGORY, excludedCategories.map { FacetValue(FacetKind.SOURCE_CATEGORY, it) }.toSet())
        if (excludedFrequencies.isNotEmpty()) put(FacetKind.FREQUENCY, excludedFrequencies.map { FacetValue(FacetKind.FREQUENCY, it.name) }.toSet())
    }
    return FacetSelection(included = included, excluded = excluded)
}

/**
 * This Feed filter with its facet-backed picks replaced by [facets] (the single included group and its exclusions, media types, sources,
 * source categories and upload frequencies, included and excluded). A source on both sides is only left out. Subscriptions stay as they are.
 */
public fun FeedFilter.withFacets(facets: FacetSelection): FeedFilter = copy(
    groupId = facets.included[FacetKind.GROUP].orEmpty().mapNotNull { it.id.toLongOrNull() }.firstOrNull(),
    types = facets.included[FacetKind.MEDIA].toContentTypes(),
    sources = facets.included[FacetKind.SOURCE].ids() - facets.excluded[FacetKind.SOURCE].ids(),
    categories = facets.included[FacetKind.SOURCE_CATEGORY].ids(),
    frequencies = facets.included[FacetKind.FREQUENCY].toFrequencies(),
    excludedGroups = facets.excluded[FacetKind.GROUP].orEmpty().mapNotNull { it.id.toLongOrNull() }.toSet(),
    excludedTypes = facets.excluded[FacetKind.MEDIA].toContentTypes(),
    excludedSources = facets.excluded[FacetKind.SOURCE].ids(),
    excludedCategories = facets.excluded[FacetKind.SOURCE_CATEGORY].ids(),
    excludedFrequencies = facets.excluded[FacetKind.FREQUENCY].toFrequencies(),
    series = seriesFacet in facets.included[FacetKind.MEDIA].orEmpty(),
    excludedSeries = seriesFacet in facets.excluded[FacetKind.MEDIA].orEmpty(),
)

/** The videos and lives of a series, the media value beside the content types' names. */
private val seriesFacet: FacetValue = FacetValue(FacetKind.MEDIA, "SERIES")

private fun mediaFacets(types: Set<ContentType>, series: Boolean): Set<FacetValue> = types.mapTo(LinkedHashSet()) { FacetValue(FacetKind.MEDIA, it.name) }.apply { if (series) add(seriesFacet) }

private fun Set<FacetValue>?.ids(): Set<String> = orEmpty().mapTo(LinkedHashSet()) { it.id }

private fun Set<FacetValue>?.toContentTypes(): Set<ContentType> = orEmpty().mapNotNull { value -> ContentType.entries.firstOrNull { it.name == value.id } }.toSet()

private fun Set<FacetValue>?.toFrequencies(): Set<UploadFrequency> = orEmpty().mapNotNull { value -> UploadFrequency.entries.firstOrNull { it.name == value.id } }.toSet()
