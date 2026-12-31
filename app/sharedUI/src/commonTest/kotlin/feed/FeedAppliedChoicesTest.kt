package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedAppliedChoicesTest {
    private fun applied(
        selection: FeedFilter = FeedFilter(),
        effective: FeedKind = FeedKind.DYNAMIC,
        offeredSources: List<String> = emptyList(),
        hideWatched: Boolean = false,
    ): List<AppliedChoice> = appliedChoices(selection, effective, offeredSources, hideWatched)

    @Test fun sourcesAreListedInOfferedOrder() {
        val selection = FeedFilter(sources = setOf("gamma", "alpha"))
        assertEquals(
            listOf(AppliedChoice.Source("alpha", excluded = false), AppliedChoice.Source("gamma", excluded = false)),
            applied(selection, offeredSources = listOf("alpha", "beta", "gamma")),
        )
    }

    @Test fun theOneOfferedSourceIsListedWhilePicked() {
        val selection = FeedFilter(sources = setOf("only"))
        assertEquals(listOf<AppliedChoice>(AppliedChoice.Source("only", excluded = false)), applied(selection, offeredSources = listOf("only")))
    }

    @Test fun aSourceNoLongerOfferedIsListedAfterTheOfferedOnes() {
        val selection = FeedFilter(sources = setOf("alpha", "beta"))
        assertEquals(
            listOf(AppliedChoice.Source("beta", excluded = false), AppliedChoice.Source("alpha", excluded = false)),
            applied(selection, offeredSources = listOf("beta", "gamma")),
        )
    }

    @Test fun aHiddenSourceIsListedInItsPlaceAndAGoneOneLast() {
        val selection = FeedFilter(sources = setOf("gamma"), excludedSources = setOf("old", "alpha"))
        assertEquals(
            listOf(AppliedChoice.Source("alpha", excluded = true), AppliedChoice.Source("gamma", excluded = false), AppliedChoice.Source("old", excluded = true)),
            applied(selection, offeredSources = listOf("alpha", "beta", "gamma")),
        )
    }

    @Test fun dynamicListsIncludedAndExcludedTypesInEnumOrder() {
        val selection = FeedFilter(
            types = setOf(ContentType.PODCAST, ContentType.VIDEO),
            excludedTypes = setOf(ContentType.MUSIC),
        )
        assertEquals(
            listOf(
                AppliedChoice.Type(ContentType.VIDEO, excluded = false),
                AppliedChoice.Type(ContentType.PODCAST, excluded = false),
                AppliedChoice.Type(ContentType.MUSIC, excluded = true),
            ),
            applied(selection, effective = FeedKind.DYNAMIC),
        )
    }

    @Test fun aSeriesPickIsListedBesideTheTypesAndGoneInATypeFeed() {
        val selection = FeedFilter(types = setOf(ContentType.COMIC), series = true)
        assertEquals(
            setOf(AppliedChoice.Type(ContentType.COMIC, excluded = false), AppliedChoice.Series(excluded = false)),
            applied(selection, effective = FeedKind.DYNAMIC).toSet(),
        )
        assertEquals(listOf<AppliedChoice>(AppliedChoice.Series(excluded = true)), applied(FeedFilter(series = true, excludedSeries = true)))
        assertEquals(emptyList<AppliedChoice>(), applied(selection, effective = FeedKind.SERIES))
    }

    @Test fun aTypeInBothSetsIsOneExcludedEntry() {
        val selection = FeedFilter(
            types = setOf(ContentType.VIDEO),
            excludedTypes = setOf(ContentType.VIDEO),
        )
        assertEquals(
            listOf(AppliedChoice.Type(ContentType.VIDEO, excluded = true)),
            applied(selection, effective = FeedKind.DYNAMIC),
        )
    }

    @Test fun aTypeFeedListsNoTypeEntries() {
        val selection = FeedFilter(
            types = setOf(ContentType.PODCAST),
            excludedTypes = setOf(ContentType.MUSIC),
        )
        assertEquals(emptyList<AppliedChoice>(), applied(selection, effective = FeedKind.VIDEOS))
    }

    @Test fun frequenciesListIncludedAndExcludedBucketsInEnumOrder() {
        val selection = FeedFilter(
            frequencies = setOf(UploadFrequency.WEEKLY, UploadFrequency.DAILY),
            excludedFrequencies = setOf(UploadFrequency.MONTHLY, UploadFrequency.BIWEEKLY),
        )
        assertEquals(
            listOf(
                AppliedChoice.Frequency(UploadFrequency.DAILY, excluded = false),
                AppliedChoice.Frequency(UploadFrequency.WEEKLY, excluded = false),
                AppliedChoice.Frequency(UploadFrequency.BIWEEKLY, excluded = true),
                AppliedChoice.Frequency(UploadFrequency.MONTHLY, excluded = true),
            ),
            applied(selection),
        )
    }

    @Test fun aFrequencyInBothSetsIsOneExcludedEntry() {
        val selection = FeedFilter(
            frequencies = setOf(UploadFrequency.DAILY),
            excludedFrequencies = setOf(UploadFrequency.DAILY),
        )
        assertEquals(
            listOf(AppliedChoice.Frequency(UploadFrequency.DAILY, excluded = true)),
            applied(selection),
        )
    }

    @Test fun hideWatchedOnIsOneEntry() {
        assertEquals(listOf(AppliedChoice.HideWatched), applied(hideWatched = true))
    }

    @Test fun hideWatchedOffIsNoEntry() {
        assertEquals(emptyList<AppliedChoice>(), applied(hideWatched = false))
    }

    @Test fun appliedChoicesFollowTheGroupOrder() {
        val selection = FeedFilter(
            sources = setOf("b", "a"),
            types = setOf(ContentType.MUSIC, ContentType.VIDEO),
            excludedTypes = setOf(ContentType.PODCAST),
            frequencies = setOf(UploadFrequency.WEEKLY),
            excludedFrequencies = setOf(UploadFrequency.DAILY),
        )
        assertEquals(
            listOf(
                AppliedChoice.Source("a", excluded = false),
                AppliedChoice.Source("b", excluded = false),
                AppliedChoice.Type(ContentType.VIDEO, excluded = false),
                AppliedChoice.Type(ContentType.PODCAST, excluded = true),
                AppliedChoice.Type(ContentType.MUSIC, excluded = false),
                AppliedChoice.Frequency(UploadFrequency.DAILY, excluded = true),
                AppliedChoice.Frequency(UploadFrequency.WEEKLY, excluded = false),
                AppliedChoice.HideWatched,
            ),
            applied(
                selection,
                effective = FeedKind.DYNAMIC,
                offeredSources = listOf("a", "b"),
                hideWatched = true,
            ),
        )
    }

    @Test fun groupsAndCategoriesAreAppliedChoices() {
        val selection = FeedFilter(
            groupId = 7L,
            excludedGroups = setOf(3L),
            categories = setOf("News"),
            excludedCategories = setOf("Sports"),
        )
        assertEquals(
            listOf(
                AppliedChoice.Group(7L, excluded = false),
                AppliedChoice.Group(3L, excluded = true),
                AppliedChoice.Category("News", excluded = false),
                AppliedChoice.Category("Sports", excluded = true),
            ),
            applied(selection),
        )
    }
}
