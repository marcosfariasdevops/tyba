package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

private val NOW: Long = 100 * DAY_MILLIS

private fun recentFilter(now: Long = NOW, window: RecentWindow = RecentWindow.DAYS_14, filter: FeedFilter = FeedFilter()) = filter.copy(
    recentSinceMillis = recentCutoff(now, window),
    recentNowMillis = now,
)

private fun recentItem(
    id: String,
    source: String = "a",
    creator: String = "c1",
    at: Long? = NOW - DAY_MILLIS,
    firstSeen: Long = NOW,
    type: ContentType = ContentType.VIDEO,
    entry: EntryRef? = null,
) = FeedItem(
    source, id, creator, creator, type, id, "https://x/$id",
    publishedAtMillis = at, fetchedAtMillis = firstSeen, firstSeenAtMillis = firstSeen, entry = entry,
)

class RecentFeedTest {
    @Test fun recentWindowPrefIsSyncedAndDefaultsToFourteenDays() = runBlocking<Unit> {
        assertEquals("feed.recentWindow", RecentWindowPref.key)
        assertEquals(PrefScope.SYNCED, RecentWindowPref.scope)
        assertEquals(RecentWindow.DAYS_14, RecentWindowPref.default)
        val l = testGraph()
        assertEquals(RecentWindow.DAYS_14, l.prefs.prefValue(RecentWindowPref))
        l.prefs.set(RecentWindowPref, RecentWindow.DAYS_30)
        assertEquals(RecentWindow.DAYS_30, l.prefs.prefValue(RecentWindowPref))
    }

    @Test fun recentWindowCutoffsAreWholeDaysBeforeNow() {
        assertEquals(listOf(7, 14, 30), RecentWindow.entries.map { it.days })
        assertEquals(NOW - 7 * DAY_MILLIS, recentCutoff(NOW, RecentWindow.DAYS_7))
        assertEquals(NOW - 14 * DAY_MILLIS, recentCutoff(NOW, RecentWindow.DAYS_14))
        assertEquals(NOW - 30 * DAY_MILLIS, recentCutoff(NOW, RecentWindow.DAYS_30))
    }

    @Test fun theFirstPageListsEveryTypeNewestFirstAndDropsNothing() = runBlocking<Unit> {
        val l = testGraph(now = NOW)
        l.db.subscriptions().insertIgnore(
            listOf(
                Subscription("videos", "channel", "Channel"),
                Subscription("comics", "comic", "Comic", kind = SubscriptionKind.SERIES),
                Subscription("series", "show", "Show", kind = SubscriptionKind.SERIES),
                Subscription("music", "artist", "Artist"),
                Subscription("podcasts", "pod", "Pod"),
                Subscription("books", "author", "Author"),
                Subscription("audiobooks", "narrator", "Narrator"),
            ),
        )
        data class Spec(val source: String, val creator: String, val type: ContentType, val id: String, val entry: EntryRef? = null)
        val specs = buildList {
            repeat(80) { add(Spec("videos", "channel", ContentType.VIDEO, "video-$it")) }
            repeat(5) { add(Spec("comics", "comic", ContentType.COMIC, "comic-$it", EntryRef("comic", "Comic", number = it + 1.0))) }
            repeat(3) { add(Spec("series", "show", ContentType.VIDEO, "episode-$it", EntryRef("show", "Show", number = it + 1.0))) }
            add(Spec("music", "artist", ContentType.MUSIC, "music"))
            add(Spec("podcasts", "pod", ContentType.PODCAST, "podcast"))
            add(Spec("books", "author", ContentType.BOOK, "book"))
            add(Spec("audiobooks", "narrator", ContentType.AUDIOBOOK, "audiobook"))
        }
        val items = specs.mapIndexed { index, spec ->
            val at = NOW - (specs.size - index) * 60_000L
            recentItem(spec.id, spec.source, spec.creator, at = at, firstSeen = at, type = spec.type, entry = spec.entry)
        }
        l.db.feed().upsertAll(items)

        val page = l.feed.items(recentFilter()).first()
        assertEquals(92, page.size)
        assertEquals(specs.asReversed().map { it.id }, page.map { it.itemId })
        assertEquals(setOf(ContentType.VIDEO, ContentType.COMIC, ContentType.MUSIC, ContentType.PODCAST, ContentType.BOOK, ContentType.AUDIOBOOK), page.map { it.type }.toSet())
    }

    @Test fun oldUnreadChaptersOfATrackedComicAreNotRecent() = runBlocking<Unit> {
        val l = testGraph(now = NOW)
        l.db.subscriptions().insertIgnore(listOf(Subscription("comic", "series", "Series", kind = SubscriptionKind.SERIES)))
        fun chapter(id: String, daysAgo: Long, number: Double) = recentItem(
            id,
            source = "comic",
            creator = "series",
            at = NOW - daysAgo * DAY_MILLIS,
            firstSeen = NOW - daysAgo * DAY_MILLIS,
            type = ContentType.COMIC,
            entry = EntryRef("series", "Series", number = number),
        )
        l.db.feed().upsertAll(listOf(chapter("old-1", 20, 1.0), chapter("old-2", 30, 2.0), chapter("new", 2, 3.0)))
        l.db.history().upsert(HistoryEntry("comic", "old-1", ContentType.COMIC, "Chapter 1", "https://x/old-1", lastWatchedAtMillis = NOW - DAY_MILLIS, finished = false))

        assertEquals(listOf("new"), l.feed.items(recentFilter()).first().map { it.itemId })
    }

    @Test fun aRecentFinishedItemStaysUnlessHideWatchedHidesIt() = runBlocking<Unit> {
        val l = testGraph(now = NOW)
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c1", "C1")))
        l.db.feed().upsertAll(listOf(recentItem("done", at = NOW - 2 * DAY_MILLIS), recentItem("open", at = NOW - 3 * DAY_MILLIS)))
        l.db.history().upsert(HistoryEntry("a", "done", ContentType.VIDEO, "done", "https://x/done", lastWatchedAtMillis = NOW - DAY_MILLIS, finished = true))

        assertEquals(listOf("done", "open"), l.feed.items(recentFilter()).first().map { it.itemId })
        l.prefs.set(HideWatchedPref, true)
        assertEquals(listOf("open"), l.feed.items(recentFilter()).first().map { it.itemId })
    }

    @Test fun aTwentyDayOldItemNeedsTheThirtyDayWindow() = runBlocking<Unit> {
        val l = testGraph(now = NOW)
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c1", "C1")))
        l.db.feed().upsertAll(listOf(recentItem("item", at = NOW - 20 * DAY_MILLIS, firstSeen = NOW - 20 * DAY_MILLIS)))

        assertEquals(emptyList(), l.feed.items(recentFilter(window = RecentWindow.DAYS_14)).first().map { it.itemId })
        assertEquals(listOf("item"), l.feed.items(recentFilter(window = RecentWindow.DAYS_30)).first().map { it.itemId })
    }

    @Test fun aPublicationTooFarInTheFutureUsesItsFirstSeenTimeForCutoffAndOrder() = runBlocking<Unit> {
        val l = testGraph(now = NOW)
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c1", "C1")))
        val baseline = NOW - 10 * DAY_MILLIS
        l.db.followStates().upsert(FollowState("a", "c1", baselineComplete = true, baselineAtMillis = baseline))
        val future = recentItem("future", at = NOW + 5 * DAY_MILLIS, firstSeen = NOW - 5 * DAY_MILLIS)
        val regular = recentItem("regular", at = NOW - 2 * DAY_MILLIS, firstSeen = NOW - 2 * DAY_MILLIS)
        l.db.feed().upsertAll(listOf(future, regular))

        assertEquals(listOf("regular", "future"), l.feed.items(recentFilter()).first().map { it.itemId })
    }

    @Test fun futureDatedRowsOfAnInitialCatalogueStayOutOfRecent() = runBlocking<Unit> {
        val l = testGraph(now = NOW)
        val baseline = NOW - 10 * DAY_MILLIS
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "before", "Before"), Subscription("a", "equal", "Equal"), Subscription("a", "incomplete", "Incomplete")))
        l.db.followStates().upsertAll(
            listOf(
                FollowState("a", "before", baselineComplete = true, baselineAtMillis = baseline),
                FollowState("a", "equal", baselineComplete = true, baselineAtMillis = baseline),
                FollowState("a", "incomplete", baselineComplete = false, baselineAtMillis = baseline),
            ),
        )
        l.db.feed().upsertAll(
            listOf(
                recentItem("before", creator = "before", at = NOW + 5 * DAY_MILLIS, firstSeen = baseline - DAY_MILLIS),
                recentItem("equal", creator = "equal", at = NOW + 5 * DAY_MILLIS, firstSeen = baseline),
                recentItem("incomplete", creator = "incomplete", at = NOW + 5 * DAY_MILLIS, firstSeen = NOW - DAY_MILLIS),
            ),
        )

        assertEquals(emptyList(), l.feed.items(recentFilter()).first().map { it.itemId })
    }

    @Test fun undatedItemsCountOnlyWhenDiscoveredAfterACompleteBaseline() = runBlocking<Unit> {
        val l = testGraph(now = NOW)
        val baseline = NOW - 5 * DAY_MILLIS
        val creators = listOf("after", "before", "equal", "incomplete", "missing", "too-old")
        l.db.subscriptions().insertIgnore(creators.map { Subscription("a", it, it) })
        l.db.followStates().upsertAll(
            listOf(
                FollowState("a", "after", baselineComplete = true, baselineAtMillis = baseline),
                FollowState("a", "before", baselineComplete = true, baselineAtMillis = baseline),
                FollowState("a", "equal", baselineComplete = true, baselineAtMillis = baseline),
                FollowState("a", "incomplete", baselineComplete = false, baselineAtMillis = baseline),
                FollowState("a", "too-old", baselineComplete = true, baselineAtMillis = NOW - 30 * DAY_MILLIS),
            ),
        )
        l.db.feed().upsertAll(
            listOf(
                recentItem("after", creator = "after", at = null, firstSeen = baseline + DAY_MILLIS),
                recentItem("before", creator = "before", at = null, firstSeen = baseline - DAY_MILLIS),
                recentItem("equal", creator = "equal", at = null, firstSeen = baseline),
                recentItem("incomplete", creator = "incomplete", at = null, firstSeen = NOW - DAY_MILLIS),
                recentItem("missing", creator = "missing", at = null, firstSeen = NOW - DAY_MILLIS),
                recentItem("too-old", creator = "too-old", at = null, firstSeen = NOW - 20 * DAY_MILLIS),
            ),
        )

        assertEquals(listOf("after"), l.feed.items(recentFilter()).first().map { it.itemId })
    }

    @Test fun equalRecencyTimesAreOrderedBySourceThenItemId() = runBlocking<Unit> {
        val l = testGraph(now = NOW)
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c1", "A"), Subscription("b", "c1", "B")))
        l.db.feed().upsertAll(
            listOf(
                recentItem("z", source = "b", at = NOW - 2 * DAY_MILLIS),
                recentItem("z", source = "a", at = NOW - 2 * DAY_MILLIS),
                recentItem("a", source = "b", at = NOW - 2 * DAY_MILLIS),
                recentItem("a", source = "a", at = NOW - 2 * DAY_MILLIS),
            ),
        )

        val page = l.feed.items(recentFilter()).first()
        assertEquals(listOf("a" to "a", "a" to "z", "b" to "a", "b" to "z"), page.map { it.source to it.itemId })
    }

    @Test fun theOtherFeedFiltersStillApplyBeforeTheRecentPage() = runBlocking<Unit> {
        val l = testGraph(now = NOW)
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c1", "A"), Subscription("b", "c2", "B")))
        l.db.feed().upsertAll(
            listOf(
                recentItem("pod-a", source = "a", creator = "c1", type = ContentType.PODCAST, at = NOW - 2 * DAY_MILLIS),
                recentItem("video-a", source = "a", creator = "c1", type = ContentType.VIDEO, at = NOW - DAY_MILLIS),
                recentItem("pod-b", source = "b", creator = "c2", type = ContentType.PODCAST, at = NOW - 3 * DAY_MILLIS),
            ),
        )

        val page = l.feed.items(recentFilter(filter = FeedFilter(types = setOf(ContentType.PODCAST), sources = setOf("a")))).first()
        assertEquals(listOf("pod-a"), page.map { it.itemId })
    }
}
