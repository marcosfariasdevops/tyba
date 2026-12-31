package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.SavepointCounter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.SmartRules
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

class FeedWritesTest {
    private val sub = Subscription(RSS_SOURCE, "https://h/feed", "Show")

    private fun item(n: Int, fetchedAt: Long, creatorId: String = sub.creatorId) = FeedItem(RSS_SOURCE, "e$n", creatorId, sub.name, ContentType.VIDEO, "Episode $n", "https://h/$n", publishedAtMillis = n.toLong(), fetchedAtMillis = fetchedAt)

    // why: SQLite's cost per row grows with the rows written in one savepoint (SAVEPOINT_ROWS)
    @Test fun aLargeStoreUpdatesItsRowsInSmallSavepoints() = runTest {
        val counter = SavepointCounter("UPDATE `feed_items`")
        var now = 1L
        val lib = testGraph(db = counter.database(), clock = { now })
        lib.db.subscriptions().upsert(sub)
        lib.feedWrites.store((0 until 1000).map { item(it, fetchedAt = 1) }, at = 1)

        // why: a month later every row counts as fetched again, so all of them are written
        now += 30 * DAY_MILLIS
        val updated = counter.count { lib.feedWrites.store((0 until 1000).map { item(it, fetchedAt = now) }, at = now) }

        assertEquals(1000, updated.sum())
        assertTrue(updated.max() <= 200, "rows updated per savepoint: $updated")
        val stored = lib.db.feed().list()
        assertEquals(1000, stored.size)
        assertTrue(stored.all { it.fetchedAtMillis == now && it.firstSeenAtMillis == 1L })
    }

    @Test fun aSmartPlaylistOverALargeFeedFillsInSmallSavepoints() = runTest {
        val counter = SavepointCounter("INSERT OR IGNORE INTO `playlist_items`")
        val lib = testGraph(db = counter.database())
        lib.db.subscriptions().upsert(sub)
        lib.feedWrites.store((0 until 1000).map { item(it, fetchedAt = 1) }, at = 1)
        var id = 0L

        val inserted = counter.count { id = lib.playlistRepository.createSmartPlaylist("All", SmartRules(types = setOf(ContentType.VIDEO))) }

        assertEquals(1000, inserted.sum())
        assertTrue(inserted.max() <= 200, "entries inserted per savepoint: $inserted")
        assertEquals((0 until 1000).map { "e$it" to it }, lib.db.playlists().entries(id).map { it.itemId to it.position })
    }

    @Test fun aStoreThatFailsOnItsLastRowKeepsNone() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().upsert(sub)
        lib.feedWrites.store((0 until 500).map { item(it, fetchedAt = 1) }, at = 1)
        val before = lib.db.feed().list().toSet()

        // why: the last row belongs to a channel that is not followed, so its foreign key fails after every other row is written
        assertFails { lib.feedWrites.store((0 until 1000).map { item(it, fetchedAt = 2) } + item(1000, fetchedAt = 2, creatorId = "https://h/gone"), at = 2) }

        assertEquals(before, lib.db.feed().list().toSet())
    }
}
