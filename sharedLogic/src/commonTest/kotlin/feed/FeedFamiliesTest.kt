package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HeldType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxFilter
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.publish
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

private const val NOW: Long = 100 * DAY_MILLIS

/** Every media family in Recent, the Inbox and the families the Feed offers (docs/library.md): one rule for all of them, whatever the layout. */
class FeedFamiliesTest {
    private val families = FeedKind.entries.filter { it.isFamily && it != FeedKind.FILMS }

    private fun item(id: String, creator: String, type: ContentType, minutesAgo: Int = 1, entry: EntryRef? = null, kind: ItemKind = ItemKind.MEDIA) = FeedItem(
        "s", id, creator, creator, type, "Title $id", "https://x/$id",
        publishedAtMillis = NOW - minutesAgo * 60_000L, fetchedAtMillis = NOW - minutesAgo * 60_000L, entry = entry, kind = kind,
    )

    private fun episode(show: String, number: Int) = EntryRef(show, show, number = number.toDouble())

    /** The follows and items of the plan's mixed fixture: 80 newer videos over a few items of every other family. */
    private fun mixed(): List<FeedItem> = buildList {
        repeat(80) { add(item("video-$it", "channel", ContentType.VIDEO, minutesAgo = 1 + it)) }
        repeat(5) { add(item("chapter-$it", "comic", ContentType.COMIC, minutesAgo = 100 + it, entry = episode("comic", it + 1))) }
        repeat(3) { add(item("episode-$it", "show", ContentType.VIDEO, minutesAgo = 110 + it, entry = episode("show", it + 1))) }
        add(item("music", "artist", ContentType.MUSIC, minutesAgo = 120))
        add(item("podcast", "pod", ContentType.PODCAST, minutesAgo = 121))
        add(item("book", "author", ContentType.BOOK, minutesAgo = 122))
        add(item("audiobook", "narrator", ContentType.AUDIOBOOK, minutesAgo = 123))
    }

    private suspend fun seeded(items: List<FeedItem>): TestGraph {
        val lib = testGraph(now = NOW)
        val series = setOf("comic", "show")
        lib.db.subscriptions().insertIgnore(items.map { it.creatorId }.distinct().map { Subscription("s", it, it, kind = if (it in series) SubscriptionKind.SERIES else SubscriptionKind.CHANNEL) })
        lib.publish(items)
        return lib
    }

    private suspend fun TestGraph.recent(filter: FeedFilter = FeedFilter(), limit: Int = FEED_PAGE) = feed.items(filter.copy(recentSinceMillis = recentCutoff(NOW, RecentWindow.DAYS_14), recentNowMillis = NOW), limit).first()

    private suspend fun TestGraph.pending(filter: FeedFilter) = inbox.pendingGroups(
        InboxFilter(types = filter.types, excludedTypes = filter.excludedTypes, series = filter.series, excludedSeries = filter.excludedSeries),
    ).first().sumOf { it.pendingCount }

    @Test fun everyFamilyIsWholeInRecentAndInTheInboxWhateverThePageHolds() = runTest {
        val items = mixed()
        val lib = seeded(items)
        val expected = mapOf(
            FeedKind.VIDEOS to 80,
            FeedKind.SERIES to 3,
            FeedKind.COMICS to 5,
            FeedKind.MUSIC to 1,
            FeedKind.PODCASTS to 1,
            FeedKind.BOOKS to 1,
            FeedKind.AUDIOBOOKS to 1,
        )

        assertEquals(families.toSet(), lib.feed.followedFamilies().first())
        // why: a page of ten holds only the newest videos, so a family filtered after the page would come back empty
        assertEquals(setOf(FeedKind.VIDEOS), lib.recent(limit = 10).map { it.type.feedKind(it.isSeriesMedia(null)) }.toSet())
        for ((family, count) in expected) {
            val filter = FeedFilter().withMedia(family)
            assertEquals(count, lib.recent(filter, limit = 100).size, "$family in Recent")
            assertEquals(minOf(count, 10), lib.recent(filter, limit = 10).size, "$family in a page of Recent")
            assertEquals(count, lib.pending(filter), "$family in the Inbox")
        }
        assertEquals(items.size, expected.values.sum())
    }

    @Test fun theKotlinOrderOfRecentIsTheQuerysOrder() = runTest {
        val odd = listOf(
            item("ahead", "channel", ContentType.VIDEO).copy(publishedAtMillis = NOW + 5 * DAY_MILLIS, firstSeenAtMillis = NOW - 300 * 60_000L),
            item("same-b", "pod", ContentType.PODCAST, minutesAgo = 100),
            item("same-a", "author", ContentType.BOOK, minutesAgo = 100),
        )
        val lib = seeded(mixed() + odd)
        val page = lib.recent(limit = 200)
        assertEquals(page.map { it.itemId }, page.shuffled().sortedWith(recentFirst(NOW)).map { it.itemId })
    }

    @Test fun aSeriesIsPickedByItsEntryItsKindOrItsFollowAndNeverByATitle() = runTest {
        val lib = seeded(
            listOf(
                item("entry", "channel", ContentType.VIDEO, entry = episode("other", 1)),
                item("whole", "channel", ContentType.VIDEO, kind = ItemKind.SERIES),
                item("followed", "show", ContentType.VIDEO),
                item("followed-live", "show", ContentType.LIVE),
                item("titled", "channel", ContentType.VIDEO).copy(title = "Great Series S01E02"),
                item("film", "channel", ContentType.VIDEO, kind = ItemKind.WORK),
                item("live", "channel", ContentType.LIVE),
                item("chapter", "comic", ContentType.COMIC, entry = episode("comic", 1)),
            ),
        )
        val series = setOf("entry", "whole", "followed", "followed-live")
        suspend fun ids(filter: FeedFilter) = lib.recent(filter).map { it.itemId }.toSet()

        assertEquals(series, ids(FeedFilter(series = true)))
        assertEquals(setOf("titled", "film", "live"), ids(FeedFilter().withMedia(FeedKind.VIDEOS)))
        assertEquals(setOf("titled", "film"), ids(FeedFilter(types = setOf(ContentType.VIDEO))))
        assertEquals(series + "chapter", ids(FeedFilter(types = setOf(ContentType.COMIC), series = true)))
        assertEquals(setOf("titled", "film", "live", "chapter"), ids(FeedFilter(excludedSeries = true)))
        assertEquals(emptySet(), ids(FeedFilter(series = true, excludedSeries = true)))
        assertEquals(series + "live" + "chapter", ids(FeedFilter(excludedTypes = setOf(ContentType.VIDEO))))
        for (filter in listOf(FeedFilter(series = true), FeedFilter(excludedSeries = true), FeedFilter(excludedTypes = setOf(ContentType.VIDEO)))) {
            assertEquals(lib.recent(filter).size, lib.pending(filter), "the Inbox agrees under $filter")
        }
    }

    @Test fun aGroupNamesTheFamiliesOfItsEntries() = runTest {
        val lib = seeded(listOf(item("plain", "channel", ContentType.VIDEO), item("chapter", "comic", ContentType.COMIC, entry = episode("comic", 1)), item("e1", "show", ContentType.VIDEO, entry = episode("show", 1))))
        val byFollow = lib.inbox.pendingGroups().first().associate { it.follows.single().creatorId to it.families }
        assertEquals(mapOf("channel" to setOf(FeedKind.VIDEOS), "comic" to setOf(FeedKind.COMICS), "show" to setOf(FeedKind.SERIES)), byFollow)
    }

    @Test fun aFamilyOnlyTheInboxStillHoldsIsPendingUntilItsLastEntryGoes() = runTest {
        val lib = seeded(listOf(item("plain", "channel", ContentType.VIDEO), item("podcast", "pod", ContentType.PODCAST)))
        lib.db.feed().deleteFetchedBefore(NOW + DAY_MILLIS)
        assertEquals(emptySet(), lib.feed.followedFamilies().first())
        assertEquals(setOf(FeedKind.VIDEOS, FeedKind.PODCASTS), lib.inbox.pendingFamilies().first())

        // why: an entry of an older follow generation shows nowhere, so it offers no family
        lib.db.followStates().upsert(FollowState("s", "pod", generation = 1, baselineComplete = true, baselineAtMillis = NOW))
        assertEquals(setOf(FeedKind.VIDEOS), lib.inbox.pendingFamilies().first())
        lib.inbox.acknowledge(setOf("s:plain"), InboxAckOrigin.OPEN)
        assertEquals(emptySet(), lib.inbox.pendingFamilies().first())
    }

    @Test fun aFamilyTheInboxDoesNotListIsNotPending() = runTest {
        val lib = seeded(
            listOf(
                item("plain", "channel", ContentType.VIDEO),
                item("live", "channel", ContentType.LIVE),
                item("podcast", "pod", ContentType.PODCAST),
                item("spoiler", "author", ContentType.BOOK),
                item("adult", "artist", ContentType.MUSIC).copy(contentRating = ContentRating.EROTICA),
                item("e1", "show", ContentType.VIDEO, entry = episode("show", 1)),
            ),
        )
        lib.subscriptions.setShowInInbox(assertNotNull(lib.db.subscriptions().get("s", "pod")), false)
        lib.prefs.set(HiddenWordsPref, listOf(HiddenWord("spoiler")))

        val listed = lib.inbox.pendingGroups().first().flatMap { it.families }.toSet()

        assertEquals(setOf(FeedKind.VIDEOS, FeedKind.SERIES), listed)
        assertEquals(listed, lib.inbox.pendingFamilies().first())
        assertEquals(setOf(FeedKind.VIDEOS, FeedKind.SERIES, FeedKind.PODCASTS, FeedKind.BOOKS, FeedKind.MUSIC), lib.feed.followedFamilies().first())
    }

    @Test fun theFamiliesOfAFollowAreTheOnesOfItsItems() = runTest {
        val lib = seeded(
            listOf(
                item("e1", "show", ContentType.VIDEO),
                item("plain", "channel", ContentType.VIDEO),
                item("entry", "channel", ContentType.VIDEO, entry = episode("other", 1)),
                item("whole", "episodes", ContentType.VIDEO, kind = ItemKind.SERIES),
                item("chapter", "comic", ContentType.COMIC, entry = episode("comic", 1)),
            ),
        )
        assertEquals(
            mapOf(
                "show" to setOf(FeedKind.SERIES),
                "channel" to setOf(FeedKind.VIDEOS, FeedKind.SERIES),
                "episodes" to setOf(FeedKind.SERIES),
                "comic" to setOf(FeedKind.COMICS),
            ),
            lib.feed.familiesByFollow().first().mapKeys { it.key.creatorId },
        )
        val types = lib.feed.subscriptionItemTypes().first()
        assertEquals(setOf(HeldType(ContentType.VIDEO, series = true), HeldType(ContentType.VIDEO, series = false)), types[SubKey("s", "channel")])
        assertEquals(setOf(HeldType(ContentType.VIDEO, series = true)), types[SubKey("s", "show")])
        assertEquals(setOf(HeldType(ContentType.COMIC, series = false)), types[SubKey("s", "comic")])
    }
}
