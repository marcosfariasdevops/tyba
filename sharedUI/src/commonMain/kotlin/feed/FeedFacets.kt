package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue

/**
 * The Feed filter's facet picks: the single included group and its exclusions, media types, source categories, and upload frequencies,
 * included and excluded. Sources and subscriptions are not facets and stay out of the selection.
 */
public fun FeedFilter.toFacetSelection(): FacetSelection {
    val included = buildMap<FacetKind, Set<FacetValue>> {
        groupId?.let { put(FacetKind.GROUP, setOf(FacetValue(FacetKind.GROUP, it.toString()))) }
        if (types.isNotEmpty()) put(FacetKind.MEDIA, types.map { FacetValue(FacetKind.MEDIA, it.name) }.toSet())
        if (categories.isNotEmpty()) put(FacetKind.SOURCE_CATEGORY, categories.map { FacetValue(FacetKind.SOURCE_CATEGORY, it) }.toSet())
        if (frequencies.isNotEmpty()) put(FacetKind.FREQUENCY, frequencies.map { FacetValue(FacetKind.FREQUENCY, it.name) }.toSet())
    }
    val excluded = buildMap<FacetKind, Set<FacetValue>> {
        if (excludedGroups.isNotEmpty()) put(FacetKind.GROUP, excludedGroups.map { FacetValue(FacetKind.GROUP, it.toString()) }.toSet())
        if (excludedTypes.isNotEmpty()) put(FacetKind.MEDIA, excludedTypes.map { FacetValue(FacetKind.MEDIA, it.name) }.toSet())
        if (excludedCategories.isNotEmpty()) put(FacetKind.SOURCE_CATEGORY, excludedCategories.map { FacetValue(FacetKind.SOURCE_CATEGORY, it) }.toSet())
        if (excludedFrequencies.isNotEmpty()) put(FacetKind.FREQUENCY, excludedFrequencies.map { FacetValue(FacetKind.FREQUENCY, it.name) }.toSet())
    }
    return FacetSelection(included = included, excluded = excluded)
}

/**
 * This Feed filter with its facet-backed picks replaced by [facets] (the single included group and its exclusions, media types, source
 * categories and upload frequencies, included and excluded). Sources and subscriptions stay as they are.
 */
public fun FeedFilter.withFacets(facets: FacetSelection): FeedFilter = copy(
    groupId = facets.included[FacetKind.GROUP].orEmpty().mapNotNull { it.id.toLongOrNull() }.firstOrNull(),
    types = facets.included[FacetKind.MEDIA].toContentTypes(),
    categories = facets.included[FacetKind.SOURCE_CATEGORY].orEmpty().map { it.id }.toSet(),
    frequencies = facets.included[FacetKind.FREQUENCY].toFrequencies(),
    excludedGroups = facets.excluded[FacetKind.GROUP].orEmpty().mapNotNull { it.id.toLongOrNull() }.toSet(),
    excludedTypes = facets.excluded[FacetKind.MEDIA].toContentTypes(),
    excludedCategories = facets.excluded[FacetKind.SOURCE_CATEGORY].orEmpty().map { it.id }.toSet(),
    excludedFrequencies = facets.excluded[FacetKind.FREQUENCY].toFrequencies(),
)

private fun Set<FacetValue>?.toContentTypes(): Set<ContentType> = orEmpty().mapNotNull { value -> ContentType.entries.firstOrNull { it.name == value.id } }.toSet()

private fun Set<FacetValue>?.toFrequencies(): Set<UploadFrequency> = orEmpty().mapNotNull { value -> UploadFrequency.entries.firstOrNull { it.name == value.id } }.toSet()
