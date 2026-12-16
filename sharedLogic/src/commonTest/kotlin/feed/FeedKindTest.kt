package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionTypeCount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FeedKindTest {
    private val allFamilies = setOf(FeedKind.VIDEOS, FeedKind.COMICS, FeedKind.MUSIC)

    @Test fun lastUsedHasNoKindAndEveryOtherStartIsItsKind() {
        assertEquals(null, FeedStart.LAST_USED.kind)
        assertEquals(FeedKind.entries, FeedStart.entries.mapNotNull { it.kind })
        assertEquals(FeedStart.LAST_USED, FeedStartPref.default)
    }

    @Test fun anEmptyFeedOffersNoKinds() {
        assertTrue(offeredKinds(emptySet()).isEmpty())
    }

    @Test fun videosAndLivesAreOneFamily() {
        assertTrue(offeredKinds(setOf(ContentType.VIDEO, ContentType.LIVE)).isEmpty())
    }

    @Test fun videosAndPodcastsOfferTheTwoGeneralKindsAndVideos() {
        assertEquals(listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS), offeredKinds(setOf(ContentType.VIDEO, ContentType.PODCAST)))
    }

    @Test fun videosComicsAndMusicOfferAllKindsInOrder() {
        assertEquals(FeedKind.entries, offeredKinds(setOf(ContentType.MUSIC, ContentType.COMIC, ContentType.VIDEO)))
    }

    @Test fun podcastsAndBooksAreOneOtherFamily() {
        assertTrue(offeredKinds(setOf(ContentType.PODCAST, ContentType.BOOK)).isEmpty())
    }

    @Test fun eachContentTypeMapsToItsFamily() {
        assertEquals(
            mapOf(
                ContentType.VIDEO to FeedKind.VIDEOS,
                ContentType.LIVE to FeedKind.VIDEOS,
                ContentType.COMIC to FeedKind.COMICS,
                ContentType.MUSIC to FeedKind.MUSIC,
                ContentType.PODCAST to null,
                ContentType.BOOK to null,
                ContentType.AUDIOBOOK to null,
            ),
            ContentType.entries.associateWith { it.feedKind() },
        )
    }

    @Test fun noSubscriptionsResolveToDynamic() {
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(emptyMap(), emptyMap(), allFamilies))
    }

    @Test fun theSharesAndWindowAreNamed() {
        assertEquals(0.6, AUTOMATIC_CONSUMED_SHARE)
        assertEquals(0.8, AUTOMATIC_SHARE)
        assertEquals(30 * DAY_MILLIS, AUTOMATIC_WINDOW_MILLIS)
    }

    @Test fun recentConsumptionWinsOverSubscriptions() {
        assertEquals(FeedKind.MUSIC, resolveAutomatic(mapOf(FeedKind.MUSIC to 6, FeedKind.VIDEOS to 4), mapOf(FeedKind.VIDEOS to 10), allFamilies))
        assertEquals(FeedKind.COMICS, resolveAutomatic(mapOf(FeedKind.COMICS to 3), mapOf(FeedKind.VIDEOS to 9), allFamilies))
    }

    @Test fun consumptionOfAFamilyNotOfferedCountsNothingAndFallsBackToSubscriptions() {
        val offered = setOf(FeedKind.VIDEOS, FeedKind.COMICS)
        assertEquals(FeedKind.COMICS, resolveAutomatic(mapOf(FeedKind.MUSIC to 10), mapOf(FeedKind.COMICS to 9, FeedKind.VIDEOS to 1), offered))
        assertEquals(FeedKind.VIDEOS, resolveAutomatic(mapOf(FeedKind.MUSIC to 10), mapOf(FeedKind.VIDEOS to 9, FeedKind.COMICS to 1), offered))
        assertEquals(FeedKind.COMICS, resolveAutomatic(mapOf(FeedKind.MUSIC to 10, FeedKind.COMICS to 2), emptyMap(), offered))
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(emptyMap(), mapOf(FeedKind.MUSIC to 10), offered))
    }

    @Test fun exactlySixtyPercentOfConsumptionResolvesToTheFamily() {
        assertEquals(FeedKind.COMICS, resolveAutomatic(mapOf(FeedKind.COMICS to 6, FeedKind.VIDEOS to 4), emptyMap(), allFamilies))
        assertEquals(FeedKind.VIDEOS, resolveAutomatic(mapOf(FeedKind.VIDEOS to 3, FeedKind.MUSIC to 2), emptyMap(), allFamilies))
    }

    @Test fun justUnderSixtyPercentOfConsumptionResolvesToDynamic() {
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(mapOf(FeedKind.COMICS to 599, FeedKind.VIDEOS to 401), emptyMap(), allFamilies))
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(mapOf(FeedKind.COMICS to 6, FeedKind.VIDEOS to 4, null to 1), emptyMap(), allFamilies))
    }

    @Test fun withNoConsumptionSubscriptionsResolve() {
        assertEquals(FeedKind.COMICS, resolveAutomatic(emptyMap(), mapOf(FeedKind.COMICS to 8, FeedKind.VIDEOS to 2), allFamilies))
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(emptyMap(), mapOf(FeedKind.COMICS to 7, FeedKind.VIDEOS to 3), allFamilies))
    }

    @Test fun exactlyEightyPercentResolvesToTheFamily() {
        assertEquals(FeedKind.COMICS, resolveAutomatic(emptyMap(), mapOf(FeedKind.COMICS to 8, FeedKind.VIDEOS to 2), allFamilies))
        assertEquals(FeedKind.VIDEOS, resolveAutomatic(emptyMap(), mapOf(FeedKind.VIDEOS to 12, FeedKind.MUSIC to 3), allFamilies))
    }

    @Test fun justUnderEightyPercentResolvesToDynamic() {
        // 79.9 percent
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(emptyMap(), mapOf(FeedKind.VIDEOS to 799, FeedKind.COMICS to 201), allFamilies))
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(emptyMap(), mapOf(FeedKind.COMICS to 7, FeedKind.VIDEOS to 3), allFamilies))
    }

    @Test fun aSingleFamilyResolvesToItsOwnKind() {
        assertEquals(FeedKind.VIDEOS, resolveAutomatic(emptyMap(), mapOf(FeedKind.VIDEOS to 1), allFamilies))
        assertEquals(FeedKind.COMICS, resolveAutomatic(emptyMap(), mapOf(FeedKind.COMICS to 4), allFamilies))
        assertEquals(FeedKind.MUSIC, resolveAutomatic(emptyMap(), mapOf(FeedKind.MUSIC to 9), allFamilies))
    }

    @Test fun theOtherFamilyCountsTowardTheTotalButNeverResolves() {
        assertEquals(FeedKind.COMICS, resolveAutomatic(emptyMap(), mapOf(FeedKind.COMICS to 8, null to 2), allFamilies))
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(emptyMap(), mapOf(FeedKind.MUSIC to 1, null to 9), allFamilies))
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(emptyMap(), mapOf(null to 10), allFamilies))
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(mapOf(FeedKind.MUSIC to 1, null to 9), mapOf(FeedKind.VIDEOS to 10), allFamilies))
    }

    @Test fun consumptionOfOnlyTheOtherFamilyFallsBackToSubscriptions() {
        assertEquals(FeedKind.COMICS, resolveAutomatic(mapOf(null to 10), mapOf(FeedKind.COMICS to 9, FeedKind.VIDEOS to 1), allFamilies))
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(mapOf(null to 10), mapOf(FeedKind.COMICS to 5, FeedKind.VIDEOS to 5), allFamilies))
    }

    @Test fun anEmptyFamilyDoesNotCount() {
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(emptyMap(), mapOf(FeedKind.VIDEOS to 0), allFamilies))
        assertEquals(FeedKind.COMICS, resolveAutomatic(emptyMap(), mapOf(FeedKind.COMICS to 2, FeedKind.MUSIC to 0), allFamilies))
        assertEquals(FeedKind.COMICS, resolveAutomatic(mapOf(FeedKind.VIDEOS to 0), mapOf(FeedKind.COMICS to 2, FeedKind.MUSIC to 0), allFamilies))
    }

    private fun row(creator: String, type: ContentType, items: Int, newest: Long = 0, source: String = "s") = SubscriptionTypeCount(source, creator, type, items, newest)

    @Test fun eachSubscriptionCountsOnceByItsMostCommonType() {
        val rows = listOf(
            row("a", ContentType.VIDEO, 3),
            row("a", ContentType.COMIC, 2),
            row("b", ContentType.COMIC, 5),
            row("c", ContentType.PODCAST, 1),
        )
        assertEquals(mapOf(FeedKind.VIDEOS to 1, FeedKind.COMICS to 1, null to 1), familyCounts(rows))
    }

    @Test fun aTieGoesToTheTypeOfTheNewestItem() {
        val rows = listOf(row("a", ContentType.VIDEO, 2, newest = 10), row("a", ContentType.MUSIC, 2, newest = 20))
        assertEquals(mapOf<FeedKind?, Int>(FeedKind.MUSIC to 1), familyCounts(rows))
    }

    @Test fun theSameCreatorIdOnTwoSourcesCountsTwice() {
        val rows = listOf(row("a", ContentType.VIDEO, 1, source = "x"), row("a", ContentType.COMIC, 1, source = "y"))
        assertEquals(mapOf<FeedKind?, Int>(FeedKind.VIDEOS to 1, FeedKind.COMICS to 1), familyCounts(rows))
    }

    @Test fun noRowsCountNothing() {
        assertTrue(familyCounts(emptyList()).isEmpty())
    }
}
