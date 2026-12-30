package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryTypeCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionTypeCount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeedKindTest {
    // why: the Feed keeps a film among the videos, so it never holds this family
    private val allFamilies = FeedKind.entries.filter { it.isFamily && it != FeedKind.FILMS }.toSet()

    @Test fun lastUsedHasNoKindAndEveryOtherStartIsItsKind() {
        assertEquals(null, FeedStart.LAST_USED.kind)
        assertEquals(FeedKind.entries - FeedKind.FILMS, FeedStart.entries.mapNotNull { it.kind })
        assertEquals(FeedStart.LAST_USED, FeedStartPref.default)
    }

    @Test fun anEmptyFeedOffersNoKinds() {
        assertTrue(offeredKinds(emptySet()).isEmpty())
    }

    @Test fun aFeedOfOneFamilyOffersNoKinds() {
        for (family in allFamilies) assertTrue(offeredKinds(setOf(family)).isEmpty(), family.name)
    }

    @Test fun onlyTheFamiliesHeldAreOfferedAfterTheTwoGeneralKinds() {
        assertEquals(listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS, FeedKind.PODCASTS), offeredKinds(setOf(FeedKind.PODCASTS, FeedKind.VIDEOS)))
        assertEquals(listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS, FeedKind.SERIES), offeredKinds(setOf(FeedKind.SERIES, FeedKind.VIDEOS)))
        assertEquals(listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.BOOKS, FeedKind.AUDIOBOOKS), offeredKinds(setOf(FeedKind.AUDIOBOOKS, FeedKind.BOOKS)))
    }

    @Test fun everyFamilyIsOfferedInAFixedOrder() {
        assertEquals(
            listOf(
                FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS, FeedKind.SERIES, FeedKind.COMICS, FeedKind.MUSIC, FeedKind.PODCASTS, FeedKind.BOOKS, FeedKind.AUDIOBOOKS,
            ),
            offeredKinds(allFamilies),
        )
    }

    @Test fun eachContentTypeMapsToItsFamilyAndOnlyVideosAndLivesMoveWithASeries() {
        val standalone = mapOf(
            ContentType.VIDEO to FeedKind.VIDEOS,
            ContentType.LIVE to FeedKind.VIDEOS,
            ContentType.COMIC to FeedKind.COMICS,
            ContentType.MUSIC to FeedKind.MUSIC,
            ContentType.PODCAST to FeedKind.PODCASTS,
            ContentType.BOOK to FeedKind.BOOKS,
            ContentType.AUDIOBOOK to FeedKind.AUDIOBOOKS,
        )
        assertEquals(standalone, ContentType.entries.associateWith { it.feedKind() })
        assertEquals(standalone + mapOf(ContentType.VIDEO to FeedKind.SERIES, ContentType.LIVE to FeedKind.SERIES), ContentType.entries.associateWith { it.feedKind(series = true) })
    }

    @Test fun everyTypeIsKeptByTheKindItMapsTo() {
        for (type in ContentType.entries) assertTrue(type in type.feedKind().types, type.name)
        assertEquals(emptySet(), FeedKind.SERIES.types)
        assertEquals(listOf(FeedKind.SERIES), FeedKind.entries.filter { it.series })
    }

    @Test fun theNamesSavedBeforeTheNewFamiliesStillRead() {
        // why: the kind and the start are stored by name, so these are the values an older version left on the device
        assertEquals(listOf("AUTOMATIC", "DYNAMIC", "VIDEOS", "COMICS", "MUSIC"), listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS, FeedKind.COMICS, FeedKind.MUSIC).map { it.name })
        for (name in listOf("LAST_USED", "AUTOMATIC", "DYNAMIC", "VIDEOS", "COMICS", "MUSIC")) assertTrue(FeedStart.entries.any { it.name == name }, name)
    }

    private fun media(type: ContentType, title: String = "t", entry: EntryRef? = null, kind: ItemKind = ItemKind.MEDIA) = FeedItem("s", "i", "c", "C", type, title, "u", entry = entry, kind = kind)

    @Test fun aSeriesIsToldByWhatTheSourceSaidAndNeverByATitle() {
        val entry = EntryRef("show", "Show", number = 1.0)
        for (type in listOf(ContentType.VIDEO, ContentType.LIVE)) {
            assertTrue(media(type, entry = entry).isSeriesMedia(SubscriptionKind.CHANNEL), "$type with an entry")
            assertTrue(media(type, kind = ItemKind.SERIES).isSeriesMedia(null), "$type that is a series")
            assertTrue(media(type).isSeriesMedia(SubscriptionKind.SERIES), "$type of a followed series")
            assertFalse(media(type, kind = ItemKind.WORK).isSeriesMedia(null), "$type that is a whole work")
            assertFalse(media(type, title = "The Series S01E02 Episode 2").isSeriesMedia(SubscriptionKind.CHANNEL), "$type with an episode's title")
        }
        for (type in ContentType.entries - ContentType.VIDEO - ContentType.LIVE) assertFalse(media(type, entry = entry).isSeriesMedia(SubscriptionKind.SERIES), type.name)
    }

    @Test fun aMarkedFilmHasAFamilyOfItsOwnInAListAndIsAVideoInTheFeed() {
        val film = media(ContentType.VIDEO, kind = ItemKind.WORK)
        assertEquals(FeedKind.FILMS, film.listFamily())
        assertEquals(FeedKind.VIDEOS, film.type.feedKind(film.isSeriesMedia(null)))
        assertEquals(FeedKind.VIDEOS, media(ContentType.VIDEO).listFamily(), "a video nothing marks")
        assertEquals(FeedKind.SERIES, film.listFamily(SubscriptionKind.SERIES), "what comes from a series stays in it")
        assertEquals(FeedKind.SERIES, media(ContentType.VIDEO, entry = EntryRef("show", "Show"), kind = ItemKind.WORK).listFamily())
        for (type in ContentType.entries - ContentType.VIDEO) assertEquals(type.feedKind(), media(type, kind = ItemKind.WORK).listFamily(), type.name)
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
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(mapOf(FeedKind.COMICS to 6, FeedKind.VIDEOS to 4, FeedKind.PODCASTS to 1), emptyMap(), allFamilies))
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

    @Test fun everyFamilyCanWinAndCountsTowardTheTotal() {
        for (family in allFamilies) {
            val other = if (family == FeedKind.VIDEOS) FeedKind.COMICS else FeedKind.VIDEOS
            assertEquals(family, resolveAutomatic(mapOf(family to 6, other to 4), emptyMap(), allFamilies), family.name)
            assertEquals(family, resolveAutomatic(emptyMap(), mapOf(family to 8, other to 2), allFamilies), family.name)
        }
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(emptyMap(), mapOf(FeedKind.MUSIC to 7, FeedKind.PODCASTS to 3), allFamilies))
        assertEquals(FeedKind.DYNAMIC, resolveAutomatic(emptyMap(), mapOf(FeedKind.VIDEOS to 5, FeedKind.SERIES to 5), allFamilies))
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
        assertEquals(mapOf(FeedKind.VIDEOS to 1, FeedKind.COMICS to 1, FeedKind.PODCASTS to 1), familyCounts(rows))
    }

    @Test fun aTieGoesToTheTypeOfTheNewestItem() {
        val rows = listOf(row("a", ContentType.VIDEO, 2, newest = 10), row("a", ContentType.MUSIC, 2, newest = 20))
        assertEquals(mapOf(FeedKind.MUSIC to 1), familyCounts(rows))
    }

    @Test fun theSameCreatorIdOnTwoSourcesCountsTwice() {
        val rows = listOf(row("a", ContentType.VIDEO, 1, source = "x"), row("a", ContentType.COMIC, 1, source = "y"))
        assertEquals(mapOf(FeedKind.VIDEOS to 1, FeedKind.COMICS to 1), familyCounts(rows))
    }

    @Test fun aFollowedSeriesOfVideosCountsAsSeries() {
        val rows = listOf(row("show", ContentType.VIDEO, 3).copy(series = 3), row("comic", ContentType.COMIC, 3), row("channel", ContentType.VIDEO, 3))
        assertEquals(mapOf(FeedKind.SERIES to 1, FeedKind.COMICS to 1, FeedKind.VIDEOS to 1), familyCounts(rows))
    }

    @Test fun aChannelCountsAsSeriesWhenHalfOfItsVideosAreEpisodes() {
        fun counted(episodes: Int) = familyCounts(listOf(row("channel", ContentType.VIDEO, 4).copy(series = episodes))).keys.single()
        assertEquals(listOf(FeedKind.VIDEOS, FeedKind.VIDEOS, FeedKind.SERIES, FeedKind.SERIES, FeedKind.SERIES), (0..4).map(::counted))
    }

    @Test fun aSubscriptionIsOfferedUnderTheFamiliesOfItsMostCommonItems() {
        val rows = listOf(
            row("channel", ContentType.VIDEO, 3),
            row("episodes", ContentType.VIDEO, 3).copy(series = 3),
            row("both", ContentType.VIDEO, 3).copy(series = 1),
            row("both", ContentType.COMIC, 2),
            row("lives", ContentType.VIDEO, 2).copy(series = 2),
            row("lives", ContentType.LIVE, 1),
            row("reader", ContentType.COMIC, 3),
            row("reader", ContentType.VIDEO, 2).copy(series = 1),
        )
        assertEquals(
            mapOf(
                "channel" to setOf(FeedKind.VIDEOS),
                "episodes" to setOf(FeedKind.SERIES),
                "both" to setOf(FeedKind.VIDEOS, FeedKind.SERIES),
                "lives" to setOf(FeedKind.VIDEOS, FeedKind.SERIES),
                "reader" to setOf(FeedKind.COMICS),
            ),
            familiesBySubscription(rows).mapKeys { it.key.creatorId },
        )
    }

    @Test fun historyCountsPerFamilyWithTheSeriesApart() {
        val rows = listOf(
            HistoryTypeCount(ContentType.VIDEO, series = false, items = 2),
            HistoryTypeCount(ContentType.LIVE, series = false, items = 1),
            HistoryTypeCount(ContentType.VIDEO, series = true, items = 4),
            HistoryTypeCount(ContentType.BOOK, series = false, items = 0),
        )
        assertEquals(mapOf(FeedKind.VIDEOS to 3, FeedKind.SERIES to 4), historyFamilyCounts(rows))
    }

    @Test fun noRowsCountNothing() {
        assertTrue(familyCounts(emptyList()).isEmpty())
    }
}
