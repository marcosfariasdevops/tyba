package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.UpdateEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncStore
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class InboxRetentionTest {
    @Test fun pendingEventsNeverExpireAndAcknowledgedOnesOlderThan365DaysArePrunedWithUpdates() = runTest {
        val now = INBOX_START + 500 * INBOX_DAY
        val lib = testGraph(now = now)
        lib.follow("rss", "c1")
        val cutoff = now - 365 * INBOX_DAY
        val old = now - 400 * INBOX_DAY
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("pending-old", firstSeenAtMillis = old, publishedAtMillis = old),
                inboxEvent(
                    "acked-old",
                    firstSeenAtMillis = old,
                    publishedAtMillis = old,
                    ackAtMillis = cutoff - 1,
                    ackOrigin = InboxAckOrigin.OPEN,
                ),
                inboxEvent(
                    "acked-at-cutoff",
                    firstSeenAtMillis = old,
                    publishedAtMillis = old,
                    ackAtMillis = cutoff,
                    ackOrigin = InboxAckOrigin.OPEN,
                ),
                inboxEvent(
                    "acked-recent",
                    firstSeenAtMillis = old,
                    publishedAtMillis = old,
                    ackAtMillis = cutoff + INBOX_DAY,
                    ackOrigin = InboxAckOrigin.OPEN,
                ),
            ),
        )
        fun update(id: String, at: Long) = UpdateEntry("rss", id, "c1", "C1", ContentType.VIDEO, id, "https://x/$id", roundAtMillis = at)
        lib.db.updates().upsertAll(
            listOf(
                update("update-old", now - 91 * INBOX_DAY),
                update("update-fresh", now - 89 * INBOX_DAY),
            ),
        )

        lib.updates.record(emptyList(), now)

        assertEquals(
            setOf("pending-old", "acked-at-cutoff", "acked-recent"),
            lib.db.inbox().list().map { it.itemId }.toSet(),
        )
        assertEquals(setOf("update-fresh"), lib.db.updates().list().map { it.itemId }.toSet())
    }

    @Test fun theAcknowledgedEventPruneWritesNoSyncTombstone() = runTest {
        val now = INBOX_START + 500 * INBOX_DAY
        val lib = testGraph(now = now)
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent(
                    "old",
                    firstSeenAtMillis = now - 400 * INBOX_DAY,
                    publishedAtMillis = now - 400 * INBOX_DAY,
                    ackAtMillis = now - 400 * INBOX_DAY,
                    ackOrigin = InboxAckOrigin.OPEN,
                ),
            ),
        )
        val store = SyncStore(lib.db)
        store.start("a")
        val pk = """["rss","old"]"""
        assertNotNull(store.logged("inbox_events", pk))

        lib.updates.record(emptyList(), now)

        assertEquals(emptyList(), lib.db.inbox().list())
        assertNull(store.logged("inbox_events", pk))
    }
}
