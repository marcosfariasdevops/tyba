package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedFacetAdapterTest {
    private val group7 = FacetValue(FacetKind.GROUP, "7")
    private val group3 = FacetValue(FacetKind.GROUP, "3")
    private val video = FacetValue(FacetKind.MEDIA, ContentType.VIDEO.name)
    private val podcast = FacetValue(FacetKind.MEDIA, ContentType.PODCAST.name)
    private val music = FacetValue(FacetKind.MEDIA, ContentType.MUSIC.name)
    private val daily = FacetValue(FacetKind.FREQUENCY, UploadFrequency.DAILY.name)
    private val weekly = FacetValue(FacetKind.FREQUENCY, UploadFrequency.WEEKLY.name)
    private val gaming = FacetValue(FacetKind.SOURCE_CATEGORY, "Gaming")
    private val news = FacetValue(FacetKind.SOURCE_CATEGORY, "News")
    private val sports = FacetValue(FacetKind.SOURCE_CATEGORY, "Sports")

    @Test fun groupIncludeRoundTripsThroughTheGroupFacet() {
        val filter = FeedFilter(groupId = 7L)
        val selection = filter.toFacetSelection()
        assertEquals(setOf(group7), selection.included[FacetKind.GROUP])
        assertEquals(emptySet(), selection.excluded[FacetKind.GROUP].orEmpty())
        assertEquals(filter, FeedFilter().withFacets(selection))
    }

    @Test fun groupExclusionsRoundTripThroughTheGroupFacet() {
        val filter = FeedFilter(excludedGroups = setOf(3L, 7L))
        val selection = filter.toFacetSelection()
        assertEquals(setOf(group3, group7), selection.excluded[FacetKind.GROUP])
        assertEquals(emptySet(), selection.included[FacetKind.GROUP].orEmpty())
        assertEquals(filter, FeedFilter().withFacets(selection))
    }

    @Test fun mediaTypeIncludesAndExclusionsRoundTripThroughTheMediaFacet() {
        val filter = FeedFilter(
            types = setOf(ContentType.VIDEO, ContentType.PODCAST),
            excludedTypes = setOf(ContentType.MUSIC),
        )
        val selection = filter.toFacetSelection()
        assertEquals(setOf(video, podcast), selection.included[FacetKind.MEDIA])
        assertEquals(setOf(music), selection.excluded[FacetKind.MEDIA])
        assertEquals(filter, FeedFilter().withFacets(selection))
    }

    @Test fun theSeriesPickRoundTripsThroughTheMediaFacetBesideTheTypes() {
        val series = FacetValue(FacetKind.MEDIA, "SERIES")
        val included = FeedFilter(types = setOf(ContentType.VIDEO), series = true)
        assertEquals(setOf(video, series), included.toFacetSelection().included[FacetKind.MEDIA])
        assertEquals(included, FeedFilter().withFacets(included.toFacetSelection()))
        val excluded = FeedFilter(excludedTypes = setOf(ContentType.MUSIC), excludedSeries = true)
        assertEquals(setOf(music, series), excluded.toFacetSelection().excluded[FacetKind.MEDIA])
        assertEquals(excluded, FeedFilter().withFacets(excluded.toFacetSelection()))
    }

    @Test fun frequencyIncludesAndExclusionsRoundTripThroughTheFrequencyFacet() {
        val filter = FeedFilter(
            frequencies = setOf(UploadFrequency.DAILY, UploadFrequency.WEEKLY),
            excludedFrequencies = setOf(UploadFrequency.RARELY),
        )
        val selection = filter.toFacetSelection()
        assertEquals(setOf(daily, weekly), selection.included[FacetKind.FREQUENCY])
        assertEquals(setOf(FacetValue(FacetKind.FREQUENCY, UploadFrequency.RARELY.name)), selection.excluded[FacetKind.FREQUENCY])
        assertEquals(filter, FeedFilter().withFacets(selection))
    }

    @Test fun categoryIncludesAndExclusionsRoundTripThroughTheSourceCategoryFacet() {
        val filter = FeedFilter(
            categories = setOf("Gaming", "News"),
            excludedCategories = setOf("Sports"),
        )
        val selection = filter.toFacetSelection()
        assertEquals(setOf(gaming, news), selection.included[FacetKind.SOURCE_CATEGORY])
        assertEquals(setOf(sports), selection.excluded[FacetKind.SOURCE_CATEGORY])
        assertEquals(filter, FeedFilter().withFacets(selection))
    }

    @Test fun sourceIncludesAndExclusionsRoundTripThroughTheSourceFacet() {
        val filter = FeedFilter(sources = setOf("yt"), excludedSources = setOf("rss"))
        val selection = filter.toFacetSelection()
        assertEquals(setOf(FacetValue(FacetKind.SOURCE, "yt")), selection.included[FacetKind.SOURCE])
        assertEquals(setOf(FacetValue(FacetKind.SOURCE, "rss")), selection.excluded[FacetKind.SOURCE])
        assertEquals(filter, FeedFilter().withFacets(selection))
    }

    @Test fun aSourceOnBothSidesIsOnlyHidden() {
        val both = setOf(FacetValue(FacetKind.SOURCE, "rss"))
        val facets = FacetSelection(mapOf(FacetKind.SOURCE to both + FacetValue(FacetKind.SOURCE, "yt")), mapOf(FacetKind.SOURCE to both))
        assertEquals(FeedFilter(sources = setOf("yt"), excludedSources = setOf("rss")), FeedFilter().withFacets(facets))
    }

    @Test fun everySupportedFieldRoundTripsTogether() {
        val filter = FeedFilter(
            groupId = 7L,
            types = setOf(ContentType.VIDEO, ContentType.PODCAST),
            sources = setOf("yt"),
            categories = setOf("Gaming", "News"),
            frequencies = setOf(UploadFrequency.WEEKLY),
            excludedSources = setOf("rss"),
            excludedGroups = setOf(3L),
            excludedTypes = setOf(ContentType.MUSIC),
            excludedCategories = setOf("Sports"),
            excludedFrequencies = setOf(UploadFrequency.DAILY),
        )
        assertEquals(filter, FeedFilter().withFacets(filter.toFacetSelection()))
    }
}
