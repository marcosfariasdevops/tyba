package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DatabaseTest {
    @Test fun cascadeAndOrder() = runTest {
        val lib = testGraph()
        val db = lib.db
        db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, "https://a/feed", "A")))
        val g = db.groups().insert(Group(name = "Pods", position = 0, types = setOf(ContentType.PODCAST), sources = setOf("rss"), allChannels = true))
        db.groups().addMembers(listOf(GroupMember(g, RSS_SOURCE, "https://a/feed")))
        db.feed().upsertAll(
            listOf(
                FeedItem(RSS_SOURCE, "1", "https://a/feed", "A", ContentType.PODCAST, "old", "u", publishedAtMillis = 1),
                FeedItem(RSS_SOURCE, "2", "https://a/feed", "A", ContentType.PODCAST, "none", "u"),
                FeedItem(RSS_SOURCE, "3", "https://a/feed", "A", ContentType.PODCAST, "new", "u", publishedAtMillis = 5),
            ),
        )
        assertEquals(listOf("new", "old", "none"), db.feed().observe().first().map { it.title })
        assertEquals(setOf(ContentType.PODCAST), db.groups().get(g)!!.types)
        assertEquals(true, db.groups().get(g)!!.allChannels)
        db.subscriptions().delete(RSS_SOURCE, "https://a/feed")
        assertEquals(0, db.groups().listMembers().size)
        assertEquals(0, db.feed().observe().first().size)
        db.close()
    }

    @Test fun membersOnlyAndChannelCache() = runTest {
        val db = testGraph().db
        db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, "https://a/feed", "A")))
        db.feed().upsertAll(listOf(FeedItem(RSS_SOURCE, "1", "https://a/feed", "A", ContentType.PODCAST, "t", "u", membersOnly = true)))
        assertEquals(true, db.feed().observe().first().single().toPlayItem().membersOnly)
        for ((c, k) in listOf("a" to "creator", "a" to "tab:videos", "b" to "creator")) db.channelCache().put(ChannelCacheEntry(RSS_SOURCE, c, k, "{}", 1))
        db.channelCache().deleteChannel(RSS_SOURCE, "a")
        assertEquals(null, db.channelCache().get(RSS_SOURCE, "a", "creator"))
        assertEquals(null, db.channelCache().get(RSS_SOURCE, "a", "tab:videos"))
        assertEquals("{}", db.channelCache().get(RSS_SOURCE, "b", "creator")?.json)
        db.close()
    }
}
