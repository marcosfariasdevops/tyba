package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesFeed
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SRC = "test.ext"
private const val SERIES_ID = "sr"

class InboxReviewTest {
    private suspend fun TestGraph.followSeries(): Subscription {
        val sub = Subscription(SRC, SERIES_ID, "Show", kind = SubscriptionKind.SERIES)
        db.subscriptions().upsert(sub)
        db.followStates().upsert(FollowState(SRC, SERIES_ID, baselineComplete = true, baselineAtMillis = INBOX_START))
        return sub
    }

    @Test fun applyingPendingProgressResolvesItsInboxEvent() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        val sub = lib.followSeries()
        val entry = EntryRef(SERIES_ID, "Show", sectionId = "s1", section = 1, number = 1.0)
        val url = "https://site.test/chapter/a1/"
        RefreshWrites(lib.koin.get()).run {
            add(
                sub,
                listOf(
                    FeedItem(
                        SRC, "a1", SERIES_ID, "Show", ContentType.COMIC, "Ch 1", url,
                        publishedAtMillis = INBOX_START + INBOX_DAY, entry = entry,
                    ),
                ),
                null,
            )
            flush()
        }
        assertEquals(1, lib.db.inbox().list().size)
        val addedAt = INBOX_START + 2 * INBOX_DAY
        lib.db.pendingProgress().insertAll(
            listOf(PendingProgress(SRC, SERIES_ID, "/chapter/a1", 1.0, "Ch 1", finished = true, page = 0, addedAtMillis = addedAt)),
        )

        lib.get<SeriesFeed>().applyPendingSafely(
            SRC,
            SERIES_ID,
            EntryRef(SERIES_ID, "Show", sectionId = "s1", section = 1),
            listOf(Item("a1", ContentType.COMIC, "Ch 1", url, entry = entry)),
        )

        val event = lib.db.inbox().list().single()
        assertNotNull(event.ackAtMillis)
        assertEquals(InboxAckOrigin.CONSUMED, event.ackOrigin)
        assertEquals(addedAt, event.ackAtMillis)
        assertTrue(assertNotNull(lib.db.history().get(SRC, "a1")).finished)
        assertTrue(lib.db.pendingProgress().list().isEmpty())
    }

    @Test fun markingWatchedUsesTheItemsEntryWhenTheHistoryRowHasNone() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        val sub = lib.followSeries()
        val entry = EntryRef(SERIES_ID, "Show", sectionId = "s1", section = 1, number = 1.0)
        RefreshWrites(lib.koin.get()).run {
            add(
                sub,
                listOf(
                    FeedItem(
                        SRC, "a1", SERIES_ID, "Show", ContentType.COMIC, "Ch 1", "https://x/a1",
                        publishedAtMillis = INBOX_START + INBOX_DAY, entry = entry,
                    ),
                ),
                null,
            )
            flush()
        }
        lib.db.history().upsert(
            HistoryEntry(SRC, "a1", ContentType.COMIC, "Ch 1", "https://x/a1", lastWatchedAtMillis = INBOX_START, entry = null),
        )

        lib.history.markWatched(PlayItem(SRC, "a1", ContentType.COMIC, "Ch 1", "https://x/a1", entry = entry))

        val event = lib.db.inbox().list().single()
        assertNotNull(event.ackAtMillis)
        assertEquals(InboxAckOrigin.CONSUMED, event.ackOrigin)
    }

    @Test fun entriesInDifferentSectionsKeepDistinctKeysAndConsumeSeparately() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        val sub = lib.followSeries()
        val first = EntryRef(SERIES_ID, "Show", sectionId = "s1", section = 1, number = 1.0)
        val second = EntryRef(SERIES_ID, "Show", sectionId = "s2", section = 2, number = 1.0)
        RefreshWrites(lib.koin.get()).run {
            add(
                sub,
                listOf(
                    FeedItem(
                        SRC, "a1", SERIES_ID, "Show", ContentType.COMIC, "S1 Ch 1", "https://x/a1",
                        publishedAtMillis = INBOX_START + INBOX_DAY, entry = first,
                    ),
                    FeedItem(
                        SRC, "a2", SERIES_ID, "Show", ContentType.COMIC, "S2 Ch 1", "https://x/a2",
                        publishedAtMillis = INBOX_START + INBOX_DAY, entry = second,
                    ),
                ),
                null,
            )
            flush()
        }

        val events = lib.db.inbox().list()
        assertEquals(2, events.size)
        val one = events.single { it.itemId == "a1" }
        val two = events.single { it.itemId == "a2" }
        assertTrue(one.entryKey != two.entryKey)

        lib.history.recordProgress(
            PlayItem(SRC, "a1", ContentType.COMIC, "S1 Ch 1", "https://x/a1", entry = first),
            positionMillis = 1,
            durationMillis = 20,
            live = false,
        )

        val after = lib.db.inbox().list().associateBy { it.itemId }
        assertNotNull(after.getValue("a1").ackAtMillis)
        assertEquals(InboxAckOrigin.CONSUMED, after.getValue("a1").ackOrigin)
        assertNull(after.getValue("a2").ackAtMillis)
        assertNull(after.getValue("a2").ackOrigin)
    }
}
