package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Several releases of one numbered entry on one source, alone and beside a linked series whose source is preferred. */
class InboxReleasesTest {
    private val preferred = Subscription("manga.a", "ma", "Show", kind = SubscriptionKind.SERIES)
    private val other = Subscription("manga.b", "mb", "Show", kind = SubscriptionKind.SERIES)

    private fun chapter(sub: Subscription, id: String, hour: Int, number: Double = 12.0) = FeedItem(
        sub.source, id, sub.creatorId, sub.name, ContentType.COMIC, "Ch $number", "https://x/$id",
        publishedAtMillis = INBOX_START + hour * INBOX_HOUR,
        entry = EntryRef(sub.creatorId, sub.name, sectionId = "s1", section = 1, number = number),
    )

    private val a = chapter(preferred, "a", hour = 1)

    // why: a match group holds only the newest release of a source, so the older one has no match row
    private val older = chapter(other, "b1", hour = 2)
    private val newer = chapter(other, "b2", hour = 3)

    private suspend fun linkedSeries(): TestGraph {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        lib.db.subscriptions().insertIgnore(listOf(preferred, other))
        lib.db.followStates().upsertAll(
            listOf(preferred, other).map { FollowState(it.source, it.creatorId, baselineComplete = true, baselineAtMillis = INBOX_START) },
        )
        lib.mediaLinkRepository.newMediaLink(preferred.asMember(ContentType.COMIC), other.asMember(ContentType.COMIC))
        lib.mediaLinkRepository.setSourceOrder(listOf(preferred.source, other.source))
        return lib
    }

    private suspend fun TestGraph.round(vararg items: FeedItem) {
        RefreshWrites(koin.get()).run {
            for (sub in listOf(preferred, other)) {
                val own = items.filter { it.source == sub.source }
                if (own.isNotEmpty()) add(sub, own, null)
            }
            flush()
        }
    }

    @Test fun anAcknowledgedOlderReleaseSettlesThePendingLinkedChapterUnlessItWasUndone() = runTest {
        for (origin in listOf(null, InboxAckOrigin.UNDONE)) {
            val lib = linkedSeries()
            lib.round(older)
            val acknowledged = lib.db.inbox().list().single()
            lib.get<InboxRepository>().acknowledge(setOf(acknowledged.entryKey), InboxAckOrigin.OPEN)
            val next = chapter(preferred, "a13", hour = 4, number = 13.0)
            lib.round(a, newer, next)
            // why: another device recorded the preferred copy before it saw the acknowledgement, so the two rows do not share a key
            lib.db.inbox().insertIgnore(
                listOf(
                    acknowledged.copy(
                        source = a.source, itemId = a.itemId, creatorId = a.creatorId, entry = a.entry, entryKey = "manga.a:ma:s1/1:12.0",
                        subSource = a.source, subCreatorId = a.creatorId, ackAtMillis = null, ackOrigin = origin,
                    ),
                ),
            )

            lib.inbox.settle()

            val rows = lib.db.inbox().list().associateBy { it.itemId }
            assertEquals(setOf("b1", "a", "a13"), rows.keys)
            assertEquals(if (origin == null) InboxAckOrigin.OPEN else InboxAckOrigin.UNDONE, rows.getValue("a").ackOrigin)
            assertEquals(if (origin == null) rows.getValue("b1").ackAtMillis else null, rows.getValue("a").ackAtMillis)
            assertEquals(null, rows.getValue("a13").ackAtMillis)
        }
    }

    /** The one acknowledged release of the other source, and the chapter's rows of both sources in the feed. */
    private suspend fun TestGraph.acknowledgedOlderRelease(): InboxEvent {
        round(older)
        val recorded = db.inbox().list().single()
        inbox.acknowledge(setOf(recorded.entryKey), InboxAckOrigin.OPEN)
        round(a, newer, chapter(preferred, "a13", hour = 4, number = 13.0))
        return db.inbox().list().single { it.itemId == "b1" }
    }

    private fun InboxEvent.pendingCopy(item: FeedItem, key: String, origin: InboxAckOrigin? = null) = copy(
        source = item.source, itemId = item.itemId, creatorId = item.creatorId, entry = item.entry, entryKey = key,
        subSource = item.source, subCreatorId = item.creatorId, ackAtMillis = null, ackOrigin = origin,
    )

    @Test fun theGroupsOfAnEntryAreTheOnesWhereACopyIsPendingWhateverItsKey() = runTest {
        val lib = linkedSeries()
        val acknowledged = lib.acknowledgedOlderRelease()
        val pending = acknowledged.pendingCopy(newer, "device-1:12")
        lib.db.inbox().insertIgnore(listOf(acknowledged.pendingCopy(a, "device-2:12"), pending))
        fun series(sub: Subscription) = InboxGroupKey.Series(WorkKey(sub.source, sub.creatorId))

        assertEquals(setOf<InboxGroupKey>(series(other), series(preferred)), lib.inbox.groupsOf(pending))

        lib.inbox.acknowledge(setOf("device-2:12"), InboxAckOrigin.OPEN)
        assertEquals(setOf<InboxGroupKey>(series(other)), lib.inbox.groupsOf(pending))
        val alone = lib.db.inbox().list().single { it.itemId == "a13" }
        assertEquals(setOf<InboxGroupKey>(series(preferred)), lib.inbox.groupsOf(alone))
    }

    @Test fun anUndoneCopyKeepsAPlainPendingCopyBesideAnAcknowledgedOne() = runTest {
        val lib = linkedSeries()
        val acknowledged = lib.acknowledgedOlderRelease()
        // why: three devices recorded the copies apart, so no two of the rows share a key
        lib.db.inbox().insertIgnore(listOf(acknowledged.pendingCopy(a, "device-1:12", InboxAckOrigin.UNDONE), acknowledged.pendingCopy(newer, "device-2:12")))

        lib.inbox.settle()

        val rows = lib.db.inbox().list().associateBy { it.itemId }
        assertNotNull(rows.getValue("b1").ackAtMillis)
        assertNull(rows.getValue("a").ackAtMillis)
        assertNull(rows.getValue("b2").ackAtMillis)
        assertNull(rows.getValue("b2").ackOrigin)
    }

    @Test fun anUndoUnderThePendingRowsOwnKeyKeepsItPendingAfterARematch() = runTest {
        val lib = linkedSeries()
        val acknowledged = lib.acknowledgedOlderRelease()
        // why: the undone release has left the feed, so the copies of the pending one no longer lead to it, only the key both were recorded under
        val gone = chapter(preferred, "gone", hour = 1)
        lib.db.inbox().insertIgnore(listOf(acknowledged.pendingCopy(a, "device-1:12"), acknowledged.pendingCopy(gone, "device-1:12", InboxAckOrigin.UNDONE)))

        lib.inbox.settle()

        assertNull(lib.db.inbox().list().single { it.itemId == "a" }.ackAtMillis)
    }

    @Test fun anAcknowledgedEntryLeavesTheSameNumberOfAnotherSectionPending() = runTest {
        val lib = linkedSeries()
        val firstSeason = chapter(preferred, "s1e1", hour = 1, number = 1.0)
        val secondSeason = chapter(other, "s2e1", hour = 2, number = 1.0).let { it.copy(entry = it.entry?.copy(sectionId = "s2", section = 2)) }
        lib.round(firstSeason)
        lib.inbox.acknowledge(setOf(lib.db.inbox().list().single().entryKey), InboxAckOrigin.OPEN)

        lib.round(secondSeason)
        lib.inbox.settle()

        val rows = lib.db.inbox().list().associateBy { it.itemId }
        assertNotNull(rows.getValue("s1e1").ackAtMillis)
        assertNull(rows.getValue("s2e1").ackAtMillis)
        assertEquals(1, lib.inbox.pendingGroupCount().first())
    }

    @Test fun theSameNumberOfASectionReadOnTheLinkedSourceIsStillNews() = runTest {
        val lib = linkedSeries()
        val firstSeason = chapter(other, "s1e1", hour = 1, number = 1.0)
        val secondSeason = chapter(preferred, "s2e1", hour = 2, number = 1.0).let { it.copy(entry = it.entry?.copy(sectionId = "s2", section = 2)) }
        lib.read(firstSeason)

        lib.round(firstSeason, secondSeason)

        assertEquals(listOf("s2e1"), lib.db.inbox().list().map { it.itemId })
        assertTrue(lib.db.matches().list().isEmpty())
    }

    /** Each follow has one event of the chapter under the preferred key, and the Inbox shows the chapter once, under the preferred series. */
    private suspend fun TestGraph.assertOneEntryOfBothFollows(message: String? = null) {
        val events = db.inbox().list()
        assertEquals(listOf("manga.a", "manga.b"), events.map { it.subSource }.sorted(), message)
        assertEquals(setOf("manga.a:ma:s1/1:12.0"), events.map { it.entryKey }.toSet(), message)
        val group = get<InboxRepository>().pendingGroups().first().single()
        assertEquals(InboxGroupKey.Series(WorkKey("manga.a", "ma")), group.key, message)
        assertEquals(1, group.pendingCount, message)
    }

    private suspend fun TestGraph.read(item: FeedItem) = history.recordProgress(
        PlayItem(item.source, item.itemId, ContentType.COMIC, item.title, item.url, entry = item.entry),
        positionMillis = 1,
        durationMillis = 20,
        live = false,
    )

    @Test fun twoReleasesOnTheOtherSourceInOneRoundGiveOneEntry() = runTest {
        val lib = linkedSeries()
        lib.round(a, newer, older)
        lib.assertOneEntryOfBothFollows()

        lib.round(a, newer, older)
        lib.assertOneEntryOfBothFollows()
    }

    @Test fun aReleaseWithoutAMatchRowGetsThePreferredKey() = runTest {
        val lib = linkedSeries()
        lib.db.feed().upsertAll(listOf(a, newer))

        lib.round(older)

        assertEquals(setOf("a", "b2"), lib.db.matches().list().map { it.itemId }.toSet())
        val event = lib.db.inbox().list().single()
        assertEquals("b1", event.itemId)
        assertEquals("manga.a:ma:s1/1:12.0", event.entryKey)
    }

    @Test fun releasesArrivingInAnyOrderOneRoundApartGiveOneEntry() = runTest {
        for (order in listOf(listOf(a, older, newer), listOf(older, newer, a), listOf(older, a, newer), listOf(newer, a, older))) {
            val lib = linkedSeries()
            for (item in order) lib.round(item)
            lib.round(a, newer, older)
            lib.assertOneEntryOfBothFollows(order.map { it.itemId }.toString())
        }
    }

    @Test fun readingAnyOfTheReleasesResolvesTheEventOfEachFollow() = runTest {
        for (first in listOf(a, older)) {
            for (read in listOf(a, older, newer)) {
                val lib = linkedSeries()
                lib.round(first)
                lib.round(a, newer, older)

                lib.read(read)

                val events = lib.db.inbox().list()
                assertEquals(2, events.size)
                for (event in events) {
                    assertNotNull(event.ackAtMillis, "${first.itemId} recorded first, ${read.itemId} read, ${event.itemId} pending")
                    assertEquals(InboxAckOrigin.CONSUMED, event.ackOrigin)
                }
            }
        }
    }

    @Test fun releasesOfAChapterReadOnAnotherCopyRecordNothing() = runTest {
        for ((read, later) in listOf(a to listOf(newer, older), older to listOf(newer, a))) {
            val lib = linkedSeries()
            lib.read(read)
            lib.round(read)
            for (item in later) lib.round(item)
            assertTrue(lib.db.inbox().list().isEmpty(), "${read.itemId} read")
        }
    }

    @Test fun oneSeriesUnderTwoFollowsOfASourceGivesOneEntry() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        lib.follow(other.source, other.creatorId)
        lib.follow(other.source, "group")
        val sub = assertNotNull(lib.db.subscriptions().get(other.source, "group"))

        RefreshWrites(lib.koin.get()).run {
            add(other, listOf(older), null)
            add(sub, listOf(newer.copy(creatorId = "group")), null)
            flush()
        }

        val events = lib.db.inbox().list()
        assertEquals(setOf("b1" to "mb", "b2" to "group"), events.map { it.itemId to it.subCreatorId }.toSet())
        assertEquals(setOf("manga.b:mb:s1/1:12.0"), events.map { it.entryKey }.toSet())
        assertEquals(1, lib.get<InboxRepository>().pendingGroups().first().single().pendingCount)
    }

    @Test fun aChapterReadInAReleaseWithoutAFeedRowRecordsNothing() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        lib.follow(other.source, other.creatorId)
        val unlisted = chapter(other, "unlisted", hour = 1)
        lib.read(unlisted)
        // why: the same number in another section is another entry
        val elsewhere = chapter(other, "elsewhere", hour = 1, number = 13.0)
        lib.read(elsewhere.copy(entry = elsewhere.entry?.copy(sectionId = "s2", section = 2)))

        lib.round(newer, chapter(other, "next", hour = 4, number = 13.0))

        assertEquals(listOf("next"), lib.db.inbox().list().map { it.itemId })
    }

    @Test fun aChapterReadInAReleaseWithoutAFeedRowOnTheLinkedSourceRecordsNothing() = runTest {
        val lib = linkedSeries()
        lib.db.feed().upsertAll(listOf(newer))
        lib.read(chapter(other, "unlisted", hour = 1))

        lib.round(a)

        assertTrue(lib.db.inbox().list().isEmpty())
    }

    @Test fun readingAReleaseWithoutAFeedRowResolvesTheEventOfTheLinkedSource() = runTest {
        val lib = linkedSeries()
        lib.db.feed().upsertAll(listOf(newer))
        lib.round(a)
        assertEquals("a", lib.db.inbox().list().single().itemId)

        lib.read(chapter(other, "unlisted", hour = 1))

        val event = lib.db.inbox().list().single()
        assertNotNull(event.ackAtMillis)
        assertEquals(InboxAckOrigin.CONSUMED, event.ackOrigin)
    }

    @Test fun aSecondReleaseOfAChapterWithAHistoryRowRecordsNothing() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        lib.follow(other.source, other.creatorId)
        val old = older.copy(publishedAtMillis = INBOX_START - INBOX_DAY, firstSeenAtMillis = INBOX_START)
        lib.db.feed().upsertAll(listOf(old))
        lib.read(old)

        lib.round(newer, chapter(other, "next", hour = 4, number = 13.0))

        assertEquals(listOf("next"), lib.db.inbox().list().map { it.itemId })
    }
}
