package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InboxRepositoryTest {
    @Test fun oneOfThreePendingChaptersAcknowledgedLeavesTwoPendingAndGroupCountTwo() = runTest {
        val lib = testGraph(now = INBOX_START)
        lib.follow("manga", "show", name = "Show")
        lib.db.inbox().insertIgnore(
            listOf(
                chapterEvent(1.0, "ch1", INBOX_START + INBOX_HOUR),
                chapterEvent(2.0, "ch2", INBOX_START + 2 * INBOX_HOUR),
                chapterEvent(3.0, "ch3", INBOX_START + 3 * INBOX_HOUR),
            ),
        )
        val inbox = lib.get<InboxRepository>()
        val key = InboxGroupKey.Series(WorkKey("manga", "series-1"))

        val before = inbox.pendingGroups().first().single()
        assertEquals(key, before.key)
        assertEquals("Show", before.title)
        assertEquals(3, before.pendingCount)
        assertEquals(INBOX_START + 3 * INBOX_HOUR, before.newestAtMillis)
        assertEquals(INBOX_START + INBOX_HOUR, before.oldestPendingAtMillis)
        assertEquals(listOf("ch1", "ch2", "ch3"), inbox.entries(key).first().map { it.itemId })

        inbox.acknowledge(setOf("manga:series-1:s1/1:1.0"), InboxAckOrigin.OPEN)

        val after = inbox.pendingGroups().first().single()
        assertEquals(key, after.key)
        assertEquals(2, after.pendingCount)
        assertEquals(INBOX_START + 3 * INBOX_HOUR, after.newestAtMillis)
        assertEquals(INBOX_START + 2 * INBOX_HOUR, after.oldestPendingAtMillis)
        assertEquals(listOf("ch2", "ch3"), inbox.entries(key).first().map { it.itemId })
        assertEquals(1, inbox.pendingGroupCount().first())

        val acked = lib.db.inbox().list().single { it.itemId == "ch1" }
        assertEquals(INBOX_START, acked.ackAtMillis)
        assertEquals(InboxAckOrigin.OPEN, acked.ackOrigin)
        assertTrue(lib.db.history().list().isEmpty())
        assertTrue(lib.db.partProgress().list().isEmpty())
        assertTrue(lib.db.tracked().list().isEmpty())
    }

    @Test fun pendingGroupCountCountsGroupsNotEvents() = runTest {
        val lib = testGraph(now = INBOX_START)
        lib.follow("rss", "c1", name = "Channel One")
        lib.follow("rss", "c2", name = "Channel Two")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("c1a", subCreatorId = "c1", creatorName = "Channel One", publishedAtMillis = INBOX_START + INBOX_HOUR),
                inboxEvent("c1b", subCreatorId = "c1", creatorName = "Channel One", publishedAtMillis = INBOX_START + 2 * INBOX_HOUR),
                inboxEvent("c1c", subCreatorId = "c1", creatorName = "Channel One", publishedAtMillis = INBOX_START + 3 * INBOX_HOUR),
                inboxEvent("c2a", subCreatorId = "c2", creatorName = "Channel Two", publishedAtMillis = INBOX_START + 4 * INBOX_HOUR),
                inboxEvent("c2b", subCreatorId = "c2", creatorName = "Channel Two", publishedAtMillis = INBOX_START + 5 * INBOX_HOUR),
            ),
        )
        val inbox = lib.get<InboxRepository>()

        val groups = inbox.pendingGroups().first()
        assertEquals(2, groups.size)
        assertEquals(2, inbox.pendingGroupCount().first())
        assertEquals(mapOf("Channel One" to 3, "Channel Two" to 2), groups.associate { it.title to it.pendingCount })
        assertEquals(listOf("Channel Two", "Channel One"), groups.map { it.title })
    }

    @Test fun pendingByFollowCountsTheEntriesTheInboxListsOfEachFollow() = runTest {
        val lib = testGraph(now = INBOX_START + 5 * INBOX_HOUR)
        lib.follow("rss", "c1")
        lib.follow("rss", "c2")
        lib.follow("rss", "c3")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("a", subCreatorId = "c1", publishedAtMillis = INBOX_START + INBOX_HOUR),
                inboxEvent("b", subCreatorId = "c1", publishedAtMillis = INBOX_START + 2 * INBOX_HOUR),
                inboxEvent("c", subCreatorId = "c2", publishedAtMillis = INBOX_START + 3 * INBOX_HOUR),
            ),
        )
        val inbox = lib.get<InboxRepository>()
        assertEquals(mapOf(SubKey("rss", "c1") to FollowNews(2), SubKey("rss", "c2") to FollowNews(1)), inbox.pendingByFollow().first())

        inbox.acknowledge(setOf("rss:c"), InboxAckOrigin.OPEN)
        val c1 = checkNotNull(lib.db.subscriptions().list().firstOrNull { it.creatorId == "c1" })
        assertEquals(mapOf(SubKey("rss", "c1") to FollowNews(2)), inbox.pendingByFollow().first())
        lib.subscriptions.setShowInInbox(c1, false)
        assertEquals(emptyMap(), inbox.pendingByFollow().first())
    }

    @Test fun aFollowIsLiveOnlyWhileItsStreamIsRecent() = runTest {
        suspend fun live(hours: Int): Boolean? {
            val lib = testGraph(now = INBOX_START + hours * INBOX_HOUR)
            lib.follow("rss", "c1")
            lib.db.inbox().insertIgnore(listOf(inboxEvent("a", publishedAtMillis = INBOX_START).copy(type = ContentType.LIVE)))
            return lib.get<InboxRepository>().pendingByFollow().first()[SubKey("rss", "c1")]?.live
        }
        assertEquals(listOf(true, true, false), listOf(1, 12, 13).map { live(it) })
    }

    @Test fun aStreamDatedAheadDoesNotHideOneThatRuns() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_HOUR)
        lib.follow("rss", "c1")
        val streams = listOf("running" to 0, "over" to -20, "scheduled" to 3).map { (id, hours) -> inboxEvent(id, publishedAtMillis = INBOX_START + hours * INBOX_HOUR).copy(type = ContentType.LIVE) }
        lib.db.inbox().insertIgnore(streams)
        assertEquals(FollowNews(3, live = true), lib.inbox.pendingByFollow().first()[SubKey("rss", "c1")])

        lib.inbox.acknowledge(setOf("rss:running"), InboxAckOrigin.OPEN)

        assertEquals(FollowNews(2), lib.inbox.pendingByFollow().first()[SubKey("rss", "c1")], "the scheduled one has not started")
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aStreamStopsBeingLiveWhileTheListIsOpen() = runTest {
        val lib = testGraph(clock = { INBOX_START + currentTime })
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(listOf(inboxEvent("a", publishedAtMillis = INBOX_START).copy(type = ContentType.LIVE)))

        val seen = lib.get<InboxRepository>().pendingByFollow().map { it[SubKey("rss", "c1")] }.take(2).toList()

        assertEquals(listOf(FollowNews(1, live = true), FollowNews(1)), seen)
        assertEquals(12 * INBOX_HOUR + 1, currentTime)
    }

    @Test fun anEntryTwoFollowsHoldCountsForTheOneTheInboxListsItUnder() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_HOUR)
        lib.follow("a", "c1")
        lib.follow("b", "c2")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("best", source = "a", entryKey = "a:best"),
                inboxEvent("copy", source = "b", subCreatorId = "c2", entryKey = "a:best"),
                inboxEvent("own", source = "b", subCreatorId = "c2"),
            ),
        )
        val inbox = lib.get<InboxRepository>()

        assertEquals(mapOf(SubKey("a", "c1") to FollowNews(1), SubKey("b", "c2") to FollowNews(1)), inbox.pendingByFollow().first())
        assertEquals(2, inbox.pendingGroups().first().sumOf { it.pendingCount })
    }

    @Test fun groupsAreOrderedByNewestEventThenKey() = runTest {
        val lib = testGraph(now = INBOX_START)
        lib.follow("rss", "c1")
        lib.follow("rss", "c2")
        lib.follow("rss", "c3")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("c2a", subCreatorId = "c2", publishedAtMillis = INBOX_START + 5 * INBOX_HOUR),
                inboxEvent("c1a", subCreatorId = "c1", publishedAtMillis = INBOX_START + 5 * INBOX_HOUR),
                inboxEvent("c3a", subCreatorId = "c3", publishedAtMillis = INBOX_START + 6 * INBOX_HOUR),
            ),
        )
        val inbox = lib.get<InboxRepository>()

        assertEquals(
            listOf(
                InboxGroupKey.Publisher("rss", "c3"),
                InboxGroupKey.Publisher("rss", "c1"),
                InboxGroupKey.Publisher("rss", "c2"),
            ),
            inbox.pendingGroups().first().map { it.key },
        )
        assertEquals(3, inbox.pendingGroupCount().first())
    }

    @Test fun eventTimeFallsBackToFirstSeenWhenPublishedIsUntrustworthy() = runTest {
        val lib = testGraph(now = INBOX_START)
        lib.follow("rss", "trusted", name = "trusted")
        lib.follow("rss", "distrusted", name = "distrusted")
        lib.follow("rss", "undated", name = "undated")
        val seen = INBOX_START + 10 * INBOX_HOUR
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent(
                    "t1",
                    subCreatorId = "trusted",
                    creatorName = "trusted",
                    firstSeenAtMillis = seen,
                    publishedAtMillis = seen + INBOX_DAY,
                ),
                inboxEvent(
                    "d1",
                    subCreatorId = "distrusted",
                    creatorName = "distrusted",
                    firstSeenAtMillis = seen,
                    publishedAtMillis = seen + INBOX_DAY + 1,
                ),
                inboxEvent(
                    "u1",
                    subCreatorId = "undated",
                    creatorName = "undated",
                    firstSeenAtMillis = seen + 2 * INBOX_HOUR,
                    publishedAtMillis = null,
                ),
            ),
        )
        val inbox = lib.get<InboxRepository>()

        val groups = inbox.pendingGroups().first()
        assertEquals(listOf("trusted", "undated", "distrusted"), groups.map { it.title })
        val byTitle = groups.associateBy { it.title }
        assertEquals(seen + INBOX_DAY, byTitle.getValue("trusted").newestAtMillis)
        assertEquals(seen, byTitle.getValue("distrusted").newestAtMillis)
        assertEquals(seen + 2 * INBOX_HOUR, byTitle.getValue("undated").newestAtMillis)
    }

    @Test fun seriesEntriesFollowReadingOrderAndPublisherEntriesAreNewestFirst() = runTest {
        val lib = testGraph(now = INBOX_START)
        lib.follow("manga", "show", name = "Show")
        lib.follow("rss", "c1", name = "C1")
        lib.db.inbox().insertIgnore(
            listOf(
                chapterEvent(3.0, "ch3", INBOX_START + 3 * INBOX_HOUR),
                chapterEvent(1.0, "ch1", INBOX_START + 4 * INBOX_HOUR),
                chapterEvent(2.0, "ch2", INBOX_START + 5 * INBOX_HOUR),
                inboxEvent("old", subCreatorId = "c1", publishedAtMillis = INBOX_START + INBOX_HOUR),
                inboxEvent("new", subCreatorId = "c1", publishedAtMillis = INBOX_START + 3 * INBOX_HOUR),
                inboxEvent("mid", subCreatorId = "c1", publishedAtMillis = INBOX_START + 2 * INBOX_HOUR),
            ),
        )
        val inbox = lib.get<InboxRepository>()

        assertEquals(
            listOf("ch1", "ch2", "ch3"),
            inbox.entries(InboxGroupKey.Series(WorkKey("manga", "series-1"))).first().map { it.itemId },
        )
        assertEquals(
            listOf("new", "mid", "old"),
            inbox.entries(InboxGroupKey.Publisher("rss", "c1")).first().map { it.itemId },
        )
    }

    @Test fun pendingReadsUseOnlyPendingEventsOfTheCurrentGeneration() = runTest {
        val lib = testGraph(now = INBOX_START)
        lib.follow("rss", "c1", generation = 2)
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("old-gen", generation = 1, publishedAtMillis = INBOX_START + 4 * INBOX_HOUR),
                inboxEvent("current", generation = 2, publishedAtMillis = INBOX_START + INBOX_HOUR),
                inboxEvent(
                    "acked",
                    generation = 2,
                    publishedAtMillis = INBOX_START + 5 * INBOX_HOUR,
                    ackAtMillis = INBOX_START,
                    ackOrigin = InboxAckOrigin.OPEN,
                ),
            ),
        )
        val inbox = lib.get<InboxRepository>()
        val key = InboxGroupKey.Publisher("rss", "c1")

        val group = inbox.pendingGroups().first().single()
        assertEquals(1, group.pendingCount)
        assertEquals(INBOX_START + INBOX_HOUR, group.newestAtMillis)
        assertEquals(INBOX_START + INBOX_HOUR, group.oldestPendingAtMillis)
        assertEquals(listOf("current"), inbox.entries(key).first().map { it.itemId })
        assertEquals(1, inbox.pendingGroupCount().first())
        assertEquals(3, lib.db.inbox().list().size)
    }

    @Test fun groupMarkAllAndUndoRestoreExactlyTheAcknowledgedRows() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("manga", "show", name = "Show")
        lib.follow("rss", "c1", name = "C1")
        lib.db.inbox().insertIgnore(
            listOf(
                chapterEvent(1.0, "ch1", INBOX_START + INBOX_HOUR),
                chapterEvent(2.0, "ch2", INBOX_START + 2 * INBOX_HOUR),
                inboxEvent("v1", subCreatorId = "c1", publishedAtMillis = INBOX_START + INBOX_HOUR),
            ),
        )
        val inbox = lib.get<InboxRepository>()
        val series = InboxGroupKey.Series(WorkKey("manga", "series-1"))
        val publisher = InboxGroupKey.Publisher("rss", "c1")

        val seriesToken = inbox.acknowledgeGroup(series)
        assertEquals(listOf(publisher), inbox.pendingGroups().first().map { it.key })
        assertEquals(1, inbox.pendingGroupCount().first())
        val ackedSeries = lib.db.inbox().list().filter { it.source == "manga" }
        assertEquals(2, ackedSeries.size)
        assertTrue(ackedSeries.all { it.ackAtMillis != null && it.ackOrigin == InboxAckOrigin.MARK_SEEN })
        assertTrue(lib.db.history().list().isEmpty())
        assertTrue(lib.db.partProgress().list().isEmpty())

        val publisherToken = inbox.acknowledge(setOf("rss:v1"), InboxAckOrigin.OPEN)
        assertEquals(emptyList(), inbox.pendingGroups().first())
        assertEquals(0, inbox.pendingGroupCount().first())

        inbox.undo(seriesToken)
        assertEquals(listOf(series), inbox.pendingGroups().first().map { it.key })
        assertEquals(2, inbox.pendingGroups().first().single().pendingCount)
        assertTrue(lib.db.inbox().list().filter { it.source == "manga" }.all { it.ackAtMillis == null && it.ackOrigin?.name == "UNDONE" })
        val publisherRow = lib.db.inbox().list().single { it.itemId == "v1" }
        assertEquals(InboxAckOrigin.OPEN, publisherRow.ackOrigin)
        assertNotNull(publisherRow.ackAtMillis)

        inbox.undo(publisherToken)
        assertEquals(3, lib.db.inbox().list().size)
        assertTrue(lib.db.inbox().list().all { it.ackAtMillis == null && it.ackOrigin?.name == "UNDONE" })
        assertEquals(2, inbox.pendingGroupCount().first())
    }

    @Test fun olderThanAcknowledgesExactlyTheOlderOnesInA500EventChannelAndUndoRestores() = runTest {
        val lib = testGraph(now = INBOX_START + 600 * INBOX_HOUR)
        lib.follow("yt", "c1", name = "Busy")
        val events = (0 until 500).map { i ->
            val at = INBOX_START + i * INBOX_HOUR
            inboxEvent(
                "v$i",
                source = "yt",
                subCreatorId = "c1",
                creatorName = "Busy",
                publishedAtMillis = at,
                firstSeenAtMillis = at,
            )
        }
        lib.db.inbox().insertIgnore(events)
        val inbox = lib.get<InboxRepository>()
        val key = InboxGroupKey.Publisher("yt", "c1")
        val cutoff = INBOX_START + 250 * INBOX_HOUR

        val token = inbox.acknowledgeGroup(key, olderThanMillis = cutoff)

        val group = inbox.pendingGroups().first().single()
        assertEquals(250, group.pendingCount)
        assertEquals(INBOX_START + 499 * INBOX_HOUR, group.newestAtMillis)
        assertEquals(INBOX_START + 250 * INBOX_HOUR, group.oldestPendingAtMillis)
        assertEquals((250 until 500).map { "v$it" }.toSet(), inbox.entries(key).first().map { it.itemId }.toSet())
        assertEquals(250, inbox.entries(key).first().size)
        assertEquals(1, inbox.pendingGroupCount().first())
        val rows = lib.db.inbox().list()
        val acked = rows.filter { it.ackAtMillis != null }
        assertEquals((0 until 250).map { "v$it" }.toSet(), acked.map { it.itemId }.toSet())
        assertTrue(acked.all { it.ackOrigin == InboxAckOrigin.MARK_SEEN })
        assertTrue(rows.filter { it.ackAtMillis == null }.all { it.ackOrigin == null })

        inbox.undo(token)

        val restored = inbox.pendingGroups().first().single()
        assertEquals(500, restored.pendingCount)
        assertEquals(INBOX_START, restored.oldestPendingAtMillis)
        assertEquals(INBOX_START + 499 * INBOX_HOUR, restored.newestAtMillis)
        assertEquals(500, inbox.entries(key).first().size)
        val rowsAfterUndo = lib.db.inbox().list()
        assertTrue(rowsAfterUndo.all { it.ackAtMillis == null })
        assertEquals(
            (0 until 250).map { "v$it" }.toSet(),
            rowsAfterUndo.filter { it.ackOrigin?.name == "UNDONE" }.map { it.itemId }.toSet(),
        )
        assertEquals(1, inbox.pendingGroupCount().first())
    }

    @Test fun acknowledgeAllMarksOnlyTheGivenGroupsAndUndoRestoresThem() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("rss", "c1")
        lib.follow("rss", "c2")
        lib.follow("rss", "c3")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("c1a", subCreatorId = "c1", publishedAtMillis = INBOX_START + INBOX_HOUR),
                inboxEvent("c1b", subCreatorId = "c1", publishedAtMillis = INBOX_START + 2 * INBOX_HOUR),
                inboxEvent("c2a", subCreatorId = "c2", publishedAtMillis = INBOX_START + 3 * INBOX_HOUR),
                inboxEvent("c3a", subCreatorId = "c3", publishedAtMillis = INBOX_START + 4 * INBOX_HOUR),
            ),
        )
        val inbox = lib.get<InboxRepository>()
        val k1 = InboxGroupKey.Publisher("rss", "c1")
        val k2 = InboxGroupKey.Publisher("rss", "c2")
        val k3 = InboxGroupKey.Publisher("rss", "c3")

        val token = inbox.acknowledgeAll(setOf(k1, k2))

        assertEquals(listOf(k3), inbox.pendingGroups().first().map { it.key })
        assertEquals(1, inbox.pendingGroupCount().first())
        val acked = lib.db.inbox().list().filter { it.ackAtMillis != null }
        assertEquals(3, acked.size)
        assertTrue(acked.all { it.ackOrigin == InboxAckOrigin.MARK_SEEN })

        inbox.undo(token)

        assertEquals(setOf(k1, k2, k3), inbox.pendingGroups().first().map { it.key }.toSet())
        assertEquals(3, inbox.pendingGroupCount().first())
        val rows = lib.db.inbox().list()
        assertTrue(rows.all { it.ackAtMillis == null })
        assertEquals(setOf("c1a", "c1b", "c2a"), rows.filter { it.ackOrigin == InboxAckOrigin.UNDONE }.map { it.itemId }.toSet())
    }

    @Test fun twoPendingRowsSharingAnEntryKeyCountAndListOnce() = runTest {
        val lib = testGraph(now = INBOX_START)
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("one", subCreatorId = "c1", entryKey = "rss:same", publishedAtMillis = INBOX_START + INBOX_HOUR),
                inboxEvent("two", subCreatorId = "c1", entryKey = "rss:same", publishedAtMillis = INBOX_START + 2 * INBOX_HOUR),
            ),
        )
        val inbox = lib.get<InboxRepository>()
        val key = InboxGroupKey.Publisher("rss", "c1")

        val group = inbox.pendingGroups().first().single()
        assertEquals(1, group.pendingCount)
        val firstRead = inbox.entries(key).first().map { it.itemId }
        assertEquals(1, firstRead.size)
        assertEquals(firstRead, inbox.entries(key).first().map { it.itemId })
        assertEquals(1, inbox.pendingGroupCount().first())
    }

    @Test fun aPendingCopySharingAnAcknowledgedEntryKeyIsNotPendingAndDoesNotReturnAfterThePrune() = runTest {
        val now = INBOX_START + 500 * INBOX_DAY
        val lib = testGraph(now = now)
        lib.follow("rss", "c1")
        val shared = "rss:shared"
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent(
                    "acked",
                    subCreatorId = "c1",
                    entryKey = shared,
                    publishedAtMillis = INBOX_START,
                    firstSeenAtMillis = now - 400 * INBOX_DAY,
                    ackAtMillis = now - 400 * INBOX_DAY,
                    ackOrigin = InboxAckOrigin.OPEN,
                ),
                inboxEvent(
                    "pending",
                    subCreatorId = "c1",
                    entryKey = shared,
                    publishedAtMillis = INBOX_START + INBOX_HOUR,
                    firstSeenAtMillis = now - 400 * INBOX_DAY,
                ),
            ),
        )
        val inbox = lib.get<InboxRepository>()
        val key = InboxGroupKey.Publisher("rss", "c1")

        assertTrue(inbox.pendingGroups().first().isEmpty())
        assertTrue(inbox.entries(key).first().isEmpty())
        assertEquals(0, inbox.pendingGroupCount().first())

        lib.inbox.settle()

        assertTrue(lib.db.inbox().list().isEmpty())
    }

    @Test fun aPendingCopyTakesItsAcknowledgedTwinsAckBeforeThePrune() = runTest {
        val now = INBOX_START + 500 * INBOX_DAY
        val lib = testGraph(now = now)
        lib.follow("rss", "c1")
        val shared = "rss:shared"
        val ackedAt = now - 40 * INBOX_DAY
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent(
                    "acked",
                    subCreatorId = "c1",
                    entryKey = shared,
                    publishedAtMillis = INBOX_START,
                    firstSeenAtMillis = ackedAt,
                    ackAtMillis = ackedAt,
                    ackOrigin = InboxAckOrigin.PEER,
                ),
                inboxEvent(
                    "pending",
                    subCreatorId = "c1",
                    entryKey = shared,
                    publishedAtMillis = INBOX_START + INBOX_HOUR,
                    firstSeenAtMillis = ackedAt,
                ),
            ),
        )

        lib.inbox.settle()

        val settled = lib.db.inbox().list().single { it.itemId == "pending" }
        assertEquals(ackedAt, settled.ackAtMillis)
        assertEquals(InboxAckOrigin.PEER, settled.ackOrigin)
    }

    @Test fun anUndoOnOneDeviceWinsOverAnotherDevicesAcknowledgementOfACopy() = runTest {
        var now = INBOX_START + 2 * INBOX_DAY
        val lib = testGraph(clock = { now })
        lib.follow("rss", "c1")
        val shared = "rss:shared"
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("acked", entryKey = shared, ackAtMillis = INBOX_START + INBOX_DAY, ackOrigin = InboxAckOrigin.OPEN),
                inboxEvent("undone", entryKey = shared, ackOrigin = InboxAckOrigin.UNDONE),
            ),
        )
        val key = InboxGroupKey.Publisher("rss", "c1")
        assertEquals(1, lib.inbox.pendingGroupCount().first())
        assertEquals(listOf("undone"), lib.inbox.entries(key).first().map { it.itemId })

        lib.inbox.settle()
        assertNull(lib.db.inbox().list().single { it.itemId == "undone" }.ackAtMillis)

        // why: the prune takes the acknowledged copy a year later, which must not change what the Inbox shows
        now = INBOX_START + 400 * INBOX_DAY
        lib.inbox.settle()
        assertEquals(listOf("undone"), lib.db.inbox().list().map { it.itemId })
        assertEquals(1, lib.inbox.pendingGroupCount().first())

        assertEquals(1, lib.inbox.acknowledgeGroup(key).entries)
        assertEquals(0, lib.inbox.pendingGroupCount().first())
    }

    @Test fun undoBringsAnEntryBackWhenItsCopyIsInAnotherGroup() = runTest {
        val now = INBOX_START + INBOX_DAY
        val lib = testGraph(now = now)
        lib.follow("rss", "c1")
        lib.follow("rss", "c2")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("one", subCreatorId = "c1", entryKey = "rss:same", publishedAtMillis = INBOX_START + INBOX_HOUR),
                inboxEvent("two", subCreatorId = "c2", entryKey = "rss:same", publishedAtMillis = INBOX_START + INBOX_HOUR),
            ),
        )
        val inbox = lib.get<InboxRepository>()

        val token = inbox.acknowledgeGroup(InboxGroupKey.Publisher("rss", "c1"))
        assertTrue(lib.db.inbox().list().all { it.ackAtMillis == now })
        lib.inbox.settle()
        inbox.undo(token)

        assertTrue(lib.db.inbox().list().all { it.ackAtMillis == null && it.ackOrigin == InboxAckOrigin.UNDONE })
        assertEquals(1, inbox.pendingGroupCount().first())
    }

    @Test fun aPendingEventWithAHistoryRowIsSettledUnlessItWasUndone() = runTest {
        val now = INBOX_START + 2 * INBOX_DAY
        val lib = testGraph(now = now)
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("watched", subCreatorId = "c1"),
                inboxEvent("undone", subCreatorId = "c1", ackOrigin = InboxAckOrigin.UNDONE),
                inboxEvent("unseen", subCreatorId = "c1"),
            ),
        )
        for (id in listOf("watched", "undone")) {
            lib.db.history().upsert(HistoryEntry("rss", id, ContentType.VIDEO, id, "https://x/$id", lastWatchedAtMillis = INBOX_START + INBOX_HOUR))
        }

        lib.inbox.settle()

        val rows = lib.db.inbox().list().associateBy { it.itemId }
        assertEquals(INBOX_START + INBOX_HOUR, rows.getValue("watched").ackAtMillis)
        assertEquals(InboxAckOrigin.CONSUMED, rows.getValue("watched").ackOrigin)
        assertNull(rows.getValue("undone").ackAtMillis)
        assertNull(rows.getValue("unseen").ackAtMillis)
    }

    @Test fun undoClearsOnlyRowsStillHoldingTheAcknowledgementItWrote() = runTest {
        var now = INBOX_START + INBOX_DAY
        val lib = testGraph(clock = { now })
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("v1", subCreatorId = "c1", publishedAtMillis = INBOX_START + INBOX_HOUR),
                inboxEvent("v2", subCreatorId = "c1", publishedAtMillis = INBOX_START + 2 * INBOX_HOUR),
            ),
        )
        val inbox = lib.get<InboxRepository>()
        val token = inbox.acknowledge(setOf("rss:v1", "rss:v2"), InboxAckOrigin.OPEN)
        now += INBOX_HOUR
        lib.history.markWatched(PlayItem("rss", "v2", ContentType.VIDEO, "v2", "https://x/v2", durationSeconds = 600))
        val consumedAt = now

        inbox.undo(token)

        val rows = lib.db.inbox().list().associateBy { it.itemId }
        val undone = rows.getValue("v1")
        assertNull(undone.ackAtMillis)
        assertEquals("UNDONE", undone.ackOrigin?.name)
        val consumed = rows.getValue("v2")
        assertEquals(consumedAt, consumed.ackAtMillis)
        assertEquals(InboxAckOrigin.CONSUMED, consumed.ackOrigin)
    }
}
