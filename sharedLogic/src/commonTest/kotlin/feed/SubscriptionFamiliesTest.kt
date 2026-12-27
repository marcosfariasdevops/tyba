package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val WAIT_MILLIS = 5_000L

private fun item(creator: String, id: String, type: ContentType, at: Long) = FeedItem("s", id, creator, creator, type, id, "https://x/$id", publishedAtMillis = at, fetchedAtMillis = at)

/** What the feed's subscriptions are made of, per media family (docs/library.md): one count per subscription, by the type of most of its items. */
class SubscriptionFamiliesTest {
    @Test fun aFeedWithNoItemsHasNoFamilies() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("s", "a", "a")))
        assertTrue(l.feed.subscriptionFamilies().first().isEmpty())
    }

    @Test fun eachSubscriptionCountsOnceByItsMostCommonType() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf("a", "b", "c", "d").map { Subscription("s", it, it) })
        l.db.feed().upsertAll(
            listOf(
                item("a", "a1", ContentType.VIDEO, 1),
                item("a", "a2", ContentType.VIDEO, 2),
                item("a", "a3", ContentType.COMIC, 3),
                item("b", "b1", ContentType.COMIC, 1),
                item("c", "c1", ContentType.PODCAST, 1),
                item("d", "d1", ContentType.MUSIC, 1),
                item("d", "d2", ContentType.MUSIC, 2),
            ),
        )
        assertEquals(mapOf(FeedKind.VIDEOS to 1, FeedKind.COMICS to 1, FeedKind.PODCASTS to 1, FeedKind.MUSIC to 1), l.feed.subscriptionFamilies().first())
    }

    @Test fun aFollowedSeriesOfVideosIsSeriesAndNotVideos() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("s", "show", "Show", kind = SubscriptionKind.SERIES), Subscription("s", "comic", "Comic", kind = SubscriptionKind.SERIES), Subscription("s", "a", "a")))
        l.db.feed().upsertAll(listOf(item("show", "e1", ContentType.VIDEO, 1), item("comic", "c1", ContentType.COMIC, 1), item("a", "a1", ContentType.VIDEO, 1)))
        assertEquals(mapOf(FeedKind.SERIES to 1, FeedKind.COMICS to 1, FeedKind.VIDEOS to 1), l.feed.subscriptionFamilies().first())
    }

    @Test fun consumedEpisodesCountAsSeries() = runBlocking<Unit> {
        val now = 400 * DAY_MILLIS
        val l = testGraph(now = now)
        l.db.subscriptions().insertIgnore(listOf(Subscription("s", "show", "Show", kind = SubscriptionKind.SERIES)))
        fun opened(id: String, creator: String, entry: EntryRef? = null) = HistoryEntry("s", id, ContentType.VIDEO, id, "https://x/$id", creatorId = creator, lastWatchedAtMillis = now - DAY_MILLIS, entry = entry)
        for (row in listOf(opened("e1", "show"), opened("e2", "channel", EntryRef("other", "Other", number = 2.0)), opened("v1", "channel"))) l.db.history().upsert(row)
        assertEquals(mapOf(FeedKind.SERIES to 2, FeedKind.VIDEOS to 1), l.feed.consumedFamilies().first())
    }

    @Test fun aTieGoesToTheNewestItemsType() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("s", "a", "a")))
        l.db.feed().upsertAll(listOf(item("a", "a1", ContentType.VIDEO, 1), item("a", "a2", ContentType.COMIC, 2)))
        assertEquals(mapOf(FeedKind.COMICS to 1), l.feed.subscriptionFamilies().first())
    }

    @Test fun theFlowFollowsTheSubscriptions() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf("a", "b").map { Subscription("s", it, it) })
        l.db.feed().upsertAll(listOf(item("a", "a1", ContentType.VIDEO, 1)))
        assertEquals(mapOf(FeedKind.VIDEOS to 1), l.feed.subscriptionFamilies().first())

        l.db.feed().upsertAll(listOf(item("b", "b1", ContentType.COMIC, 2)))
        assertEquals(mapOf(FeedKind.VIDEOS to 1, FeedKind.COMICS to 1), withTimeout(WAIT_MILLIS) { l.feed.subscriptionFamilies().first { FeedKind.COMICS in it } })

        l.db.subscriptions().delete("s", "a")
        assertEquals(mapOf(FeedKind.COMICS to 1), withTimeout(WAIT_MILLIS) { l.feed.subscriptionFamilies().first { FeedKind.VIDEOS !in it } })
    }

    @Test fun consumedFamiliesCountTheLastThirtyDaysAndFollowHistoryAndTheClock() = runBlocking<Unit> {
        var now = 400 * DAY_MILLIS
        val l = testGraph(clock = { now })
        suspend fun watched(id: String, type: ContentType, at: Long) = l.db.history().upsert(HistoryEntry("s", id, type, id, "https://x/$id", lastWatchedAtMillis = at))

        watched("comic-window", ContentType.COMIC, now - AUTOMATIC_WINDOW_MILLIS)
        watched("comic-old", ContentType.COMIC, now - AUTOMATIC_WINDOW_MILLIS - 1)
        watched("live", ContentType.LIVE, now - DAY_MILLIS)
        watched("pod", ContentType.PODCAST, now - DAY_MILLIS)
        assertEquals(mapOf(FeedKind.COMICS to 1, FeedKind.VIDEOS to 1, FeedKind.PODCASTS to 1), l.feed.consumedFamilies().first())

        watched("music", ContentType.MUSIC, now - DAY_MILLIS)
        assertEquals(
            mapOf(FeedKind.COMICS to 1, FeedKind.VIDEOS to 1, FeedKind.PODCASTS to 1, FeedKind.MUSIC to 1),
            withTimeout(WAIT_MILLIS) { l.feed.consumedFamilies().first { FeedKind.MUSIC in it } },
        )

        now += AUTOMATIC_WINDOW_MILLIS
        watched("comic-new", ContentType.COMIC, now - 1)
        assertEquals(mapOf(FeedKind.COMICS to 1), withTimeout(WAIT_MILLIS) { l.feed.consumedFamilies().first { it.keys == setOf(FeedKind.COMICS) } })
    }
}
