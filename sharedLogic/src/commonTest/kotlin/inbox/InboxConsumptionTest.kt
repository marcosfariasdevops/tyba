package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.PartRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private fun linkedVideo(sub: Subscription, id: String, title: String, at: Long, duration: Long = 600) = FeedItem(
    source = sub.source,
    itemId = id,
    creatorId = sub.creatorId,
    creatorName = sub.name,
    type = ContentType.VIDEO,
    title = title,
    url = "https://x/$id",
    durationSeconds = duration,
    publishedAtMillis = at,
)

private suspend fun TestGraph.consumed(source: String, itemId: String): InboxEvent {
    val event = db.inbox().list().single { it.source == source && it.itemId == itemId }
    assertNotNull(event.ackAtMillis)
    assertEquals(InboxAckOrigin.CONSUMED, event.ackOrigin)
    return event
}

class InboxConsumptionTest {
    @Test fun recordingProgressResolvesTheEventAndItsLinkedCopy() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        val a = Subscription("youtube", "UCa", "Alice")
        val b = Subscription("peertube", "alice@pt", "Alice")
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        lib.db.followStates().upsertAll(
            listOf(
                FollowState(a.source, a.creatorId, baselineComplete = true, baselineAtMillis = INBOX_START),
                FollowState(b.source, b.creatorId, baselineComplete = true, baselineAtMillis = INBOX_START),
            ),
        )
        lib.mediaLinkRepository.newMediaLink(a.asMember(), b.asMember())
        lib.mediaLinkRepository.setSourceOrder(listOf(a.source, b.source))
        val at = INBOX_START + INBOX_DAY
        val first = linkedVideo(a, "ya", "Rockets explained", at = at - 1_000, duration = 600)
        val copy = linkedVideo(b, "pb", "Rockets Explained!", at = at - 500, duration = 601)
        RefreshWrites(lib.koin.get()).run {
            add(a, listOf(first), null)
            add(b, listOf(copy), null)
            flush()
        }
        assertEquals(setOf("youtube:ya"), lib.db.inbox().list().map { it.entryKey }.toSet())
        assertEquals(2, lib.db.inbox().list().size)

        lib.history.recordProgress(
            PlayItem(b.source, "pb", ContentType.VIDEO, "Rockets Explained!", "https://x/pb", durationSeconds = 601),
            positionMillis = 60_000,
            durationMillis = 601_000,
            live = false,
        )

        assertEquals(2, lib.db.inbox().list().size)
        lib.consumed(a.source, "ya")
        lib.consumed(b.source, "pb")
        val row = assertNotNull(lib.db.history().get(b.source, "pb"))
        assertFalse(row.finished)
    }

    @Test fun recordingProgressAndMarkingWatchedResolveEventsWithConsumedOrigin() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        lib.follow("rss", "c1")
        lib.follow("manga", "show", name = "Show")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("v1", source = "rss", subCreatorId = "c1"),
                chapterEvent(7.0, "ch7", INBOX_START + INBOX_HOUR),
            ),
        )
        val inbox = lib.get<InboxRepository>()

        lib.history.recordProgress(
            PlayItem(
                source = "manga",
                itemId = "ch7",
                type = ContentType.COMIC,
                title = "Ch. 7",
                url = "https://x/ch7",
                entry = EntryRef("series-1", "Show", sectionId = "s1", section = 1, number = 7.0),
            ),
            positionMillis = 1,
            durationMillis = 20,
            live = false,
        )
        lib.consumed("manga", "ch7")
        assertFalse(assertNotNull(lib.db.history().get("manga", "ch7")).finished)

        lib.history.markWatched(PlayItem("rss", "v1", ContentType.VIDEO, "v1", "https://x/v1", durationSeconds = 600))
        lib.consumed("rss", "v1")
        assertTrue(assertNotNull(lib.db.history().get("rss", "v1")).finished)

        assertEquals(emptyList(), inbox.pendingGroups().first())
        assertEquals(0, inbox.pendingGroupCount().first())
    }

    @Test fun markingSeveralWatchedResolvesEachOnesEvent() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(listOf("v1", "v2", "v3").map { inboxEvent(it, source = "rss", subCreatorId = "c1") })
        lib.history.markWatched(listOf("v1", "v2").map { PlayItem("rss", it, ContentType.VIDEO, it, "https://x/$it", durationSeconds = 600) })
        lib.consumed("rss", "v1")
        lib.consumed("rss", "v2")
        assertEquals(listOf("v3"), lib.db.inbox().list().filter { it.ackAtMillis == null }.map { it.itemId })
    }

    @Test fun recordingPartProgressResolvesThePendingEvent() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(listOf(inboxEvent("v1", source = "rss", subCreatorId = "c1")))

        lib.history.recordPartProgress(
            PlayItem("rss", "v1", ContentType.VIDEO, "v1", "https://x/v1", durationSeconds = 600),
            PartRef("p1", 1, 2, "parts"),
            positionMillis = 5_000,
            durationMillis = 600_000,
        )

        lib.consumed("rss", "v1")
    }

    @Test fun laterProgressKeepsTheFirstConsumptionTime() = runTest {
        var now = INBOX_START + INBOX_DAY
        val lib = testGraph(clock = { now })
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(listOf(inboxEvent("v1", source = "rss", subCreatorId = "c1")))
        val item = PlayItem("rss", "v1", ContentType.VIDEO, "v1", "https://x/v1", durationSeconds = 600)

        lib.history.recordProgress(item, positionMillis = 60_000, durationMillis = 600_000, live = false)
        now += INBOX_HOUR
        lib.history.recordProgress(item, positionMillis = 120_000, durationMillis = 600_000, live = false)

        assertEquals(INBOX_START + INBOX_DAY, lib.consumed("rss", "v1").ackAtMillis)
    }

    @Test fun consumingACopyThatArrivedAfterItsEventResolvesTheEvent() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        val a = Subscription("youtube", "UCa", "Alice")
        val b = Subscription("peertube", "alice@pt", "Alice")
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        lib.db.followStates().upsertAll(
            listOf(
                FollowState(a.source, a.creatorId, baselineComplete = true, baselineAtMillis = INBOX_START),
                FollowState(b.source, b.creatorId, baselineComplete = true, baselineAtMillis = INBOX_START),
            ),
        )
        lib.mediaLinkRepository.newMediaLink(a.asMember(), b.asMember())
        // why: the copy's source is preferred, so its logical key differs from the key recorded before the copy arrived
        lib.mediaLinkRepository.setSourceOrder(listOf(b.source, a.source))
        val at = INBOX_START + INBOX_DAY
        val first = linkedVideo(a, "ya", "Rockets explained", at = at - 1_000, duration = 600)
        RefreshWrites(lib.koin.get()).run {
            add(a, listOf(first), null)
            flush()
        }
        val event = lib.db.inbox().list().single()
        assertEquals("${a.source}:ya", event.entryKey)

        val copy = linkedVideo(b, "pb", "Rockets Explained!", at = at - 500, duration = 601)
        RefreshWrites(lib.koin.get()).run {
            add(b, listOf(copy), null)
            flush()
        }
        assertEquals(setOf("${b.source}:pb"), lib.db.inbox().list().map { it.entryKey }.toSet())

        lib.history.recordProgress(
            PlayItem(b.source, "pb", ContentType.VIDEO, "Rockets Explained!", "https://x/pb", durationSeconds = 601),
            positionMillis = 60_000,
            durationMillis = 601_000,
            live = false,
        )

        assertEquals(2, lib.db.inbox().list().size)
        lib.consumed(a.source, "ya")
        lib.consumed(b.source, "pb")
    }
}
