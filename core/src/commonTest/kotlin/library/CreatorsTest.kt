package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CreatorsTest {
    private val yt = Subscription(YOUTUBE_SOURCE, "UCa", "Alice", avatar = "yt-av")
    private val pt = Subscription("peertube", "alice@pt", "alice (PeerTube)", avatar = "pt-av")
    private val rss = Subscription(RSS_SOURCE, "http://alice", "Alice's blog")
    private val yt2 = Subscription(YOUTUBE_SOURCE, "UCb", "Bob")

    private suspend fun seeded(): Library = testLibrary().also { it.db.subscriptions().insertIgnore(listOf(yt, pt, rss, yt2)) }
    private suspend fun Library.links() = creatorLinks().first()

    @Test fun linkMakesCreatorNamedAfterTheFirst() = runTest {
        val lib = seeded()
        val id = lib.linkCreators(yt.key, pt.key)
        val c = lib.links().byId(id)!!
        assertEquals("Alice", c.name)
        assertEquals(listOf(yt.key, pt.key), c.keys)
        assertEquals("yt-av", c.avatar)
        assertEquals(c, lib.links().of(pt.key))
    }

    @Test fun linkAddsToAnExistingCreatorFromEitherSide() = runTest {
        val lib = seeded()
        val id = lib.linkCreators(yt.key, pt.key)
        assertEquals(id, lib.linkCreators(rss.key, pt.key))
        assertEquals(listOf(yt.key, pt.key, rss.key), lib.links().byId(id)!!.keys)
        assertEquals(id, lib.linkCreators(yt.key, pt.key))
        assertEquals(1, lib.db.creators().list().size)
    }

    @Test fun linkMergesTwoCreatorsIntoTheFirst() = runTest {
        val lib = seeded()
        val od = Subscription("odysee", "@alice", "Alice OD")
        lib.db.subscriptions().insertIgnore(listOf(od))
        val a = lib.linkCreators(yt.key, pt.key)
        val b = lib.linkCreators(rss.key, od.key)
        assertEquals(a, lib.linkCreators(yt.key, rss.key))
        assertEquals(listOf(yt.key, pt.key, rss.key, od.key), lib.links().byId(a)!!.keys)
        assertNull(lib.db.creators().get(b))
    }

    @Test fun oneSubscriptionPerSourceAndOtherRules() = runTest {
        val lib = seeded()
        assertFailsWith<IllegalArgumentException> { lib.linkCreators(yt.key, yt2.key) }
        assertFailsWith<IllegalArgumentException> { lib.linkCreators(yt.key, yt.key) }
        assertFailsWith<IllegalArgumentException> { lib.linkCreators(yt.key, SubKey("x", "nope")) }
        lib.linkCreators(yt.key, pt.key)
        assertFailsWith<IllegalArgumentException> { lib.linkCreators(yt2.key, pt.key) }
        assertTrue(lib.db.creators().listMembers().none { it.creatorId == yt2.creatorId })
    }

    @Test fun candidatesLeaveOutSameSourceAndOwnMembers() = runTest {
        val lib = seeded()
        val subs = lib.db.subscriptions().list()
        assertEquals(listOf(pt, rss), linkCandidates(yt.key, subs, CreatorLinks.EMPTY))
        lib.linkCreators(yt.key, pt.key)
        val links = lib.links()
        assertEquals(listOf(rss), linkCandidates(yt.key, subs, links))
        assertEquals(listOf(rss), linkCandidates(pt.key, subs, links))
        assertEquals(listOf(rss), linkCandidates(yt2.key, subs, links))
        assertEquals(listOf(yt, pt, yt2), linkCandidates(rss.key, subs, links))
    }

    @Test fun unlinkAndUnsubscribeDropACreatorOfOne() = runTest {
        val lib = seeded()
        val id = lib.linkCreators(yt.key, pt.key)
        lib.linkCreators(yt.key, rss.key)
        lib.unlinkCreator(rss.key)
        assertEquals(listOf(yt.key, pt.key), lib.links().byId(id)!!.keys)
        lib.subscriptions.remove(pt.source, pt.creatorId)
        assertTrue(lib.links().isEmpty())
        assertTrue(lib.db.creators().list().isEmpty())
    }

    @Test fun renameAndAvatar() = runTest {
        val lib = seeded()
        val id = lib.linkCreators(rss.key, pt.key)
        assertEquals("pt-av", lib.links().byId(id)!!.avatar)
        lib.setCreatorAvatar(id, pt.key)
        lib.renameCreator(id, "  Alice ")
        val c = lib.links().byId(id)!!
        assertEquals("Alice", c.name)
        assertEquals(pt.key, c.avatarMember)
        assertFailsWith<IllegalArgumentException> { lib.renameCreator(id, " ") }
    }

    @Test fun subscriptionRowsShowACreatorOnce() = runTest {
        val lib = seeded()
        val id = lib.linkCreators(yt.key, pt.key)
        val rows = subscriptionRows(lib.db.subscriptions().list(), lib.links())
        assertEquals(listOf("Alice", "Alice's blog", "Bob"), rows.map { it.name })
        assertEquals(id, (rows[0] as SubscriptionRow.Linked).creator.id)
        assertEquals(1, subscriptionRows(listOf(pt), lib.links()).count { it is SubscriptionRow.Linked })
    }

    @Test fun subscriptionsOnScreenFlattensRows() = runTest {
        val lib = seeded()
        lib.linkCreators(pt.key, rss.key)
        val rows = subscriptionRows(listOf(yt, pt, rss, yt2), lib.links())
        val creator = rows.filterIsInstance<SubscriptionRow.Linked>().single()
        val single = rows.filterIsInstance<SubscriptionRow.Single>()
        val keys = setOf<Any?>(single.first().key, creator.key, "suggested")
        assertEquals(rows.filter { it.key in keys }.flatMap { if (it is SubscriptionRow.Linked) it.creator.members else listOf((it as SubscriptionRow.Single).subscription) }, subscriptionsOnScreen(rows, keys))
        assertEquals(creator.creator.members, subscriptionsOnScreen(listOf(creator), keys))
        assertEquals(emptyList(), subscriptionsOnScreen(rows, emptySet()))
    }

    @Test fun groupHoldsTheWholeCreator() = runTest {
        val lib = seeded()
        val g = lib.createGroup("G", members = listOf(yt.key))
        lib.db.feed().upsertAll(listOf(
            FeedItem(yt.source, "v1", yt.creatorId, "Alice", ContentType.VIDEO, "v1", "u", publishedAtMillis = 3),
            FeedItem(pt.source, "v2", pt.creatorId, "alice", ContentType.VIDEO, "v2", "u", publishedAtMillis = 2),
            FeedItem(yt2.source, "v3", yt2.creatorId, "Bob", ContentType.VIDEO, "v3", "u", publishedAtMillis = 1),
        ))
        suspend fun ids() = lib.feed(FeedFilter(groupId = g)).first().map { it.itemId }
        assertEquals(listOf("v1"), ids())
        lib.linkCreators(yt.key, pt.key)
        assertEquals(listOf("v1", "v2"), ids())
        assertEquals(setOf(yt.key, pt.key), lib.groupedSubscriptions().first().membersOf(g).map { it.key }.toSet())
        lib.setGroupsOfAll(listOf(yt.key, pt.key), emptySet())
        assertEquals(emptyList(), ids())
    }

    @Test fun uploadsMergeNewestFirst() = runTest {
        val lib = seeded()
        val id = lib.linkCreators(yt.key, pt.key)
        lib.db.feed().upsertAll(listOf(
            FeedItem(yt.source, "old", yt.creatorId, "Alice", ContentType.VIDEO, "old", "u", publishedAtMillis = 1),
            FeedItem(pt.source, "new", pt.creatorId, "alice", ContentType.VIDEO, "new", "u", publishedAtMillis = 5),
            FeedItem(yt.source, "mid", yt.creatorId, "Alice", ContentType.VIDEO, "mid", "u", publishedAtMillis = 3),
            FeedItem(yt2.source, "bob", yt2.creatorId, "Bob", ContentType.VIDEO, "bob", "u", publishedAtMillis = 9),
        ))
        assertEquals(listOf("new", "mid", "old"), lib.creatorUploads(id).first().map { it.itemId })
    }

    @Test fun statsGroupLinkedChannels() = runTest {
        val lib = seeded()
        val id = lib.linkCreators(yt.key, pt.key)
        fun s(source: String, item: String, creator: String?, start: Long, watched: Long) =
            WatchSession(source, item, ContentType.VIDEO, item, creator, creator, start, start + watched, watched)
        val stats = watchStats(
            listOf(
                s(yt.source, "a", yt.creatorId, 0, 60_000),
                s(pt.source, "a", pt.creatorId, 10, 50_000),
                s(yt2.source, "b", yt2.creatorId, 20, 100_000),
                s(RSS_SOURCE, "c", null, 30, 10_000),
            ),
            ZoneOffset.UTC, lib.links(),
        )
        assertEquals(listOf("Alice", yt2.creatorId, null), stats.channels.map { it.name })
        val alice = stats.channels[0]
        assertEquals(110_000, alice.watchedMillis)
        assertEquals(2, alice.items)
        assertEquals(id, alice.linkedCreatorId)
        assertEquals(pt.creatorId, alice.creatorId)
        assertEquals("creator/$id", alice.key)
        assertNull(stats.channels[1].linkedCreatorId)
        assertEquals(4, stats.channels.sumOf { it.items })
    }
}
