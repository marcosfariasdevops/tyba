package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DatabaseTest {
    @Test fun cascadeAndOrder() = runTest {
        val lib = testLibrary()
        val db = lib.db
        db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, "https://a/feed", "A")))
        val g = db.groups().insert(Group(name = "Pods", position = 0, types = setOf(ContentType.PODCAST), sources = setOf("rss"), allChannels = true))
        db.groups().addMembers(listOf(GroupMember(g, RSS_SOURCE, "https://a/feed")))
        db.feed().upsertAll(listOf(
            FeedItem(RSS_SOURCE, "1", "https://a/feed", "A", ContentType.PODCAST, "old", "u", publishedAtMillis = 1),
            FeedItem(RSS_SOURCE, "2", "https://a/feed", "A", ContentType.PODCAST, "none", "u"),
            FeedItem(RSS_SOURCE, "3", "https://a/feed", "A", ContentType.PODCAST, "new", "u", publishedAtMillis = 5),
        ))
        assertEquals(listOf("new", "old", "none"), db.feed().observe().first().map { it.title })
        assertEquals(setOf(ContentType.PODCAST), db.groups().get(g)!!.types)
        assertEquals(true, db.groups().get(g)!!.allChannels)
        db.subscriptions().delete(RSS_SOURCE, "https://a/feed")
        assertEquals(0, db.groups().listMembers().size)
        assertEquals(0, db.feed().observe().first().size)
        db.close()
    }
}
