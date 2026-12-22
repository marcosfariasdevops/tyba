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
        frequencies: List<UploadFrequency> = emptyList(),
        hideWatched: Boolean = false,
    ): List<AppliedChoice> = appliedChoices(selection, effective, offeredSources, frequencies, hideWatched)

    @Test fun sourcesAreListedInOfferedOrder() {
        val selection = FeedFilter(sources = setOf("gamma", "alpha"))
        assertEquals(
            listOf(AppliedChoice.Source("alpha"), AppliedChoice.Source("gamma")),
            applied(selection, offeredSources = listOf("alpha", "beta", "gamma")),
        )
    }

    @Test fun oneOfferedSourceIsNoChoice() {
        val selection = FeedFilter(sources = setOf("only"))
        assertEquals(emptyList<AppliedChoice>(), applied(selection, offeredSources = listOf("only")))
    }

    @Test fun aDormantSourceIsNotApplied() {
        val selection = FeedFilter(sources = setOf("alpha", "gone"))
        assertEquals(
            listOf(AppliedChoice.Source("alpha")),
            applied(selection, offeredSources = listOf("alpha", "beta")),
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

    @Test fun frequenciesIncludeIncludedAndExcludedOfferedBucketsInEnumOrder() {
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
            applied(
                selection,
                frequencies = listOf(
                    UploadFrequency.DAILY,
                    UploadFrequency.FEW_PER_WEEK,
                    UploadFrequency.WEEKLY,
                    UploadFrequency.BIWEEKLY,
                    UploadFrequency.MONTHLY,
                    UploadFrequency.RARELY,
                ),
            ),
        )
    }

    @Test fun aFrequencyInBothSetsIsOneExcludedEntry() {
        val selection = FeedFilter(
            frequencies = setOf(UploadFrequency.DAILY),
            excludedFrequencies = setOf(UploadFrequency.DAILY),
        )
        assertEquals(
            listOf(AppliedChoice.Frequency(UploadFrequency.DAILY, excluded = true)),
            applied(selection, frequencies = listOf(UploadFrequency.DAILY)),
        )
    }

    @Test fun aDormantFrequencyIsNotApplied() {
        val selection = FeedFilter(
            frequencies = setOf(UploadFrequency.WEEKLY, UploadFrequency.RARELY),
            excludedFrequencies = setOf(UploadFrequency.MONTHLY),
        )
        assertEquals(
            listOf(AppliedChoice.Frequency(UploadFrequency.WEEKLY, excluded = false)),
            applied(selection, frequencies = listOf(UploadFrequency.DAILY, UploadFrequency.WEEKLY)),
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
                AppliedChoice.Source("a"),
                AppliedChoice.Source("b"),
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
                frequencies = listOf(UploadFrequency.DAILY, UploadFrequency.WEEKLY),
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
