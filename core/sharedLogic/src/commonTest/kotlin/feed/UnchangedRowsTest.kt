package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.Change
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncStore
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR
private const val START = 1_700_000_000_000L

/** A channel refreshed again with device sync on (#1997, docs/library.md): only the rows that changed are written and reach the other device. */
class UnchangedRowsTest {
    private var now = START
    private val lib = testGraph(clock = { now })
    private val peer = testGraph(clock = { now })
    private val log = SyncStore(lib.db)
    private val peerLog = SyncStore(peer.db)
    private val sub = Subscription("yt", "c", "Channel")
    private var cursor = 0L

    private fun item(id: String, published: Long? = START - DAY) = FeedItem("yt", id, "c", "Channel", ContentType.VIDEO, "Title $id", "https://v/$id", publishedAtMillis = published)

    private suspend fun start() {
        lib.db.subscriptions().upsert(sub)
        log.start("a")
        peerLog.start("b")
    }

    /** Stores what a refresh [later] than the one before found, and gives the peer what it logged; returns the feed rows among that. */
    private suspend fun refresh(vararg items: FeedItem, later: Long = HOUR): List<String> {
        now += later
        lib.feedWrites.store(items.map { it.copy(fetchedAtMillis = now) }, checked = mapOf(SubKey("yt", "c") to null))
        return send()
    }

    private suspend fun send(): List<String> {
        val changes: List<Change> = log.after(cursor, "b", 5000)
        if (changes.isEmpty()) return emptyList()
        cursor = changes.last().seq
        peerLog.apply(changes)
        return changes.filter { it.table == "feed_items" }.map { it.pk.substringAfter(",\"").removeSuffix("\"]") }.sorted()
    }

    private suspend fun rows() = lib.db.feed().list().associateBy { it.itemId }

    /** The ids as the Feed lists them, which must be the same on both devices. */
    private suspend fun listed(): List<String> {
        val here = lib.db.feed().observe().first().map { it.itemId }
        assertEquals(here, peer.db.feed().observe().first().map { it.itemId })
        return here
    }

    @Test fun aRefreshThatFindsNothingNewSendsNoRow() = runBlocking<Unit> {
        start()
        assertEquals(listOf("a", "b"), refresh(item("a"), item("b")))
        val before = rows()
        repeat(3) { assertEquals(emptyList(), refresh(item("a"), item("b"))) }
        assertEquals(before, rows())
    }

    @Test fun aNewItemIsTheOnlyRowSent() = runBlocking<Unit> {
        start()
        refresh(item("a"), item("b"))
        assertEquals(listOf("n"), refresh(item("n", START + HOUR), item("a"), item("b")))
        assertEquals(listOf("n", "a", "b"), listed())
        assertEquals(now, rows().getValue("n").firstSeenAtMillis)
        assertEquals(START + HOUR, rows().getValue("a").firstSeenAtMillis)
    }

    @Test fun anEditedTitleLinkDurationOrCoverIsWrittenAndSent() = runBlocking<Unit> {
        start()
        refresh(item("a"), item("b"))
        val edits = listOf<(FeedItem) -> FeedItem>(
            { it.copy(title = "Edited") },
            { it.copy(url = "https://v/other") },
            { it.copy(durationSeconds = 61) },
            { it.copy(thumbnail = "https://v/cover.jpg") },
            { it.copy(publishedAtMillis = START - 2 * DAY) },
        )
        var edited = item("a")
        for (edit in edits) {
            edited = edit(edited)
            assertEquals(listOf("a"), refresh(edited, item("b")))
            for (db in listOf(lib.db, peer.db)) {
                val stored = db.feed().list().single { it.itemId == "a" }
                assertEquals(edited, stored.copy(fetchedAtMillis = 0, firstSeenAtMillis = 0))
            }
        }
    }

    @Test fun anEditedOrNewItemDoesNotPassAnotherOfTheSamePublishTime() = runBlocking<Unit> {
        start()
        refresh(item("a"), item("b"), item("d"))
        assertEquals(listOf("a", "b", "d"), listed())
        refresh(item("a"), item("b"), item("d").copy(title = "Edited"))
        assertEquals(listOf("a", "b", "d"), listed())
        refresh(item("a"), item("b"), item("c"), item("d"))
        assertEquals(listOf("a", "b", "c", "d"), listed())
        refresh(item("a"), item("b"), item("c"), item("d"), later = 8 * DAY)
        assertEquals(listOf("a", "b", "c", "d"), listed())
    }

    @Test fun itemsWithoutAPublishTimeAreStillFetchedNow() = runBlocking<Unit> {
        start()
        refresh(item("old", null), item("a", null), item("b"))
        repeat(2) {
            assertEquals(listOf("a", "b"), refresh(item("a", null), item("b")))
            assertTrue(listOf("a", "b").all { rows().getValue(it).fetchedAtMillis == now })
            assertEquals(listOf("b", "a", "old"), listed())
        }
    }

    // why: a peer from before this change prunes every row stamped more than 90 days ago, whichever device stamped it
    @Test fun anItemStillListedIsNeverPrunedHereOrOnAnOlderPeer() = runBlocking<Unit> {
        start()
        refresh(item("a"), item("gone"))
        var sent = 0
        repeat(200) {
            sent += refresh(item("a"), later = 23 * HOUR).size
            assertTrue(now - peer.db.feed().list().single { it.itemId == "a" }.fetchedAtMillis < 8 * DAY)
            peer.db.feed().deleteFetchedBefore(now - 90 * DAY)
        }
        assertEquals(listOf("a"), peer.db.feed().list().map { it.itemId })
        assertTrue(sent in 20..29, "sent $sent times in 200 refreshes")
    }

    @Test fun rowsAPeerStampedAreNotSentBack() = runBlocking<Unit> {
        start()
        refresh(item("a"), item("b"))
        now += HOUR
        peer.db.feed().upsertAll(peer.db.feed().list().map { it.copy(fetchedAtMillis = now) })
        log.apply(peerLog.after(0, "a", 5000))
        assertTrue(rows().values.all { it.fetchedAtMillis == now })
        assertEquals(emptyList(), refresh(item("a"), item("b")))
    }

    @Test fun aRowStampedAheadOfTheClockIsStampedAgain() = runBlocking<Unit> {
        start()
        refresh(item("a"))
        now -= DAY
        refresh(item("a"))
        assertEquals(now, rows().getValue("a").fetchedAtMillis)
    }

    @Test fun anItemListedTwiceIsStoredAsItsLastCopy() = runBlocking<Unit> {
        start()
        refresh(item("a"))
        assertEquals(emptyList(), refresh(item("a").copy(title = "Other"), item("a")))
        assertEquals("Title a", rows().getValue("a").title)
    }
}
