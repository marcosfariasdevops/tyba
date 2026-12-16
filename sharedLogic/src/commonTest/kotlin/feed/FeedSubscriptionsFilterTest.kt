package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

private fun item(id: String, source: String, creator: String, type: ContentType = ContentType.VIDEO) = FeedItem(source, id, creator, creator, type, id, "https://x/$id", publishedAtMillis = 1)

/** FeedFilter.subscriptions (docs/library.md): the feed limited to the items of the named subscriptions, with the other picks still applying. */
class FeedSubscriptionsFilterTest {
    private val items = listOf(
        item("1", "a", "c1"),
        item("2", "a", "c2", ContentType.PODCAST),
        item("3", "b", "c3", ContentType.PODCAST),
        item("4", "b", "c1"),
    )

    private suspend fun seeded(): TestGraph = testGraph().also { l ->
        l.db.subscriptions().insertIgnore(items.map { Subscription(it.source, it.creatorId, it.creatorId) }.distinct())
        l.db.feed().upsertAll(items)
    }

    private suspend fun TestGraph.ids(f: FeedFilter): List<String> = feed.items(f).first().map { it.itemId }.sorted()

    @Test fun onlyTheNamedSubscriptionsItemsShow() = runBlocking<Unit> {
        val l = seeded()
        assertEquals(listOf("1", "3"), l.ids(FeedFilter(subscriptions = setOf(SubKey("a", "c1"), SubKey("b", "c3")))))
    }

    @Test fun aCreatorIdOfAnotherSourceIsNotTheSubscription() = runBlocking<Unit> {
        val l = seeded()
        assertEquals(listOf("1"), l.ids(FeedFilter(subscriptions = setOf(SubKey("a", "c1")))))
    }

    @Test fun noSubscriptionsMeansEveryItem() = runBlocking<Unit> {
        val l = seeded()
        assertEquals(listOf("1", "2", "3", "4"), l.ids(FeedFilter()))
    }

    @Test fun theOtherPicksStillApply() = runBlocking<Unit> {
        val l = seeded()
        assertEquals(listOf("2"), l.ids(FeedFilter(types = setOf(ContentType.PODCAST), subscriptions = setOf(SubKey("a", "c2"), SubKey("b", "c1")))))
        assertEquals(listOf("4"), l.ids(FeedFilter(sources = setOf("b"), subscriptions = setOf(SubKey("a", "c1"), SubKey("b", "c1")))))
    }

    @Test fun aGroupAndSubscriptionsKeepOnlyWhatBothAllow() = runBlocking<Unit> {
        val l = seeded()
        val id = l.groups.create("g", members = setOf(SubKey("a", "c1"), SubKey("a", "c2")))
        assertEquals(listOf("2"), l.ids(FeedFilter(groupId = id, subscriptions = setOf(SubKey("a", "c2"), SubKey("b", "c1")))))
    }
}
