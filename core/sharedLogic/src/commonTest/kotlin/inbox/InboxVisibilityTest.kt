package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** "Show in Inbox" of a follow (#1486): it filters what the Inbox reads and never what is recorded. */
class InboxVisibilityTest {
    private val youtube = Subscription("youtube", "UCa", "Alice")
    private val peertube = Subscription("peertube", "alice@pt", "Alice")
    private val preferredGroup = InboxGroupKey.Publisher(youtube.source, youtube.creatorId)
    private val otherGroup = InboxGroupKey.Publisher(peertube.source, peertube.creatorId)

    private suspend fun TestGraph.show(source: String, creatorId: String, shown: Boolean) = subscriptions.setShowInInbox(assertNotNull(db.subscriptions().get(source, creatorId)), shown)

    private suspend fun TestGraph.show(sub: Subscription, shown: Boolean) = show(sub.source, sub.creatorId, shown)

    private suspend fun TestGraph.groupKeys(): Set<InboxGroupKey> = inbox.pendingGroups().first().map { it.key }.toSet()

    private suspend fun TestGraph.pendingIds(): Set<String> = db.inbox().list().filter { it.ackAtMillis == null }.map { it.itemId }.toSet()

    private suspend fun TestGraph.store(sub: Subscription, vararg items: FeedItem) = RefreshWrites(koin.get()).run {
        add(sub, items.toList(), null)
        flush()
    }

    private fun video(sub: Subscription, id: String, title: String, seconds: Long) = FeedItem(
        sub.source, id, sub.creatorId, sub.name, ContentType.VIDEO, title, "https://x/$id",
        durationSeconds = seconds, publishedAtMillis = INBOX_START + INBOX_HOUR,
    )

    private val original = video(youtube, "ya", "Rockets explained", 600)
    private val copy = video(peertube, "pb", "Rockets Explained!", 601)

    private suspend fun linkedChannels(): TestGraph {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        lib.db.subscriptions().insertIgnore(listOf(youtube, peertube))
        lib.db.followStates().upsertAll(
            listOf(youtube, peertube).map { FollowState(it.source, it.creatorId, baselineComplete = true, baselineAtMillis = INBOX_START) },
        )
        lib.mediaLinkRepository.newMediaLink(youtube.asMember(), peertube.asMember())
        lib.mediaLinkRepository.setSourceOrder(listOf(youtube.source, peertube.source))
        return lib
    }

    private suspend fun twoChannels(): TestGraph {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("rss", "c1")
        lib.follow("rss", "c2")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("c1a", subCreatorId = "c1", publishedAtMillis = INBOX_START + INBOX_HOUR),
                inboxEvent("c1b", subCreatorId = "c1", publishedAtMillis = INBOX_START + 2 * INBOX_HOUR),
                inboxEvent("c2a", subCreatorId = "c2", publishedAtMillis = INBOX_START + 3 * INBOX_HOUR),
            ),
        )
        return lib
    }

    private val channelOne = InboxGroupKey.Publisher("rss", "c1")
    private val channelTwo = InboxGroupKey.Publisher("rss", "c2")

    @Test fun aHiddenFollowLeavesTheGroupsEntriesAndCountsAndComesBackUnchanged() = runTest {
        val lib = twoChannels()
        val before = lib.inbox.pendingGroups().first()
        val entries = lib.inbox.entries(channelOne).first()
        val events = lib.db.inbox().list()

        lib.show("rss", "c1", false)

        assertEquals(setOf<InboxGroupKey>(channelTwo), lib.groupKeys())
        assertEquals(1, lib.inbox.pendingGroupCount().first())
        assertEquals(1, lib.db.inbox().count())
        assertTrue(lib.inbox.entries(channelOne).first().isEmpty())
        assertTrue(lib.db.inbox().pending("rss", "c1", generation = 0).isEmpty())
        assertEquals(events, lib.db.inbox().list())

        lib.show("rss", "c1", true)

        assertEquals(before, lib.inbox.pendingGroups().first())
        assertEquals(entries, lib.inbox.entries(channelOne).first())
        assertEquals(2, lib.inbox.pendingGroupCount().first())
        assertEquals(3, lib.db.inbox().count())
    }

    @Test fun groupAcknowledgementsNeverTouchAHiddenFollow() = runTest {
        val lib = twoChannels()
        lib.show("rss", "c1", false)

        lib.inbox.acknowledgeGroup(channelOne)
        lib.inbox.acknowledgeGroup(channelOne, olderThanMillis = INBOX_START + INBOX_DAY)
        assertEquals(setOf("c1a", "c1b", "c2a"), lib.pendingIds())

        lib.inbox.acknowledgeAll(setOf(channelOne, channelTwo))
        assertEquals(setOf("c1a", "c1b"), lib.pendingIds())

        lib.show("rss", "c1", true)
        assertEquals(2, lib.inbox.pendingGroups().first().single().pendingCount)
    }

    @Test fun aSeriesIsHiddenLikeAChannel() = runTest {
        val lib = testGraph(now = INBOX_START)
        lib.follow("manga", "show", name = "Show")
        lib.db.inbox().insertIgnore(listOf(chapterEvent(1.0, "ch1", INBOX_START), chapterEvent(2.0, "ch2", INBOX_START)))
        val key = lib.groupKeys().single()

        lib.show("manga", "show", false)

        assertEquals(0, lib.inbox.pendingGroupCount().first())
        assertTrue(lib.inbox.entries(key).first().isEmpty())
        lib.inbox.acknowledgeGroup(key)
        assertEquals(setOf("ch1", "ch2"), lib.pendingIds())
    }

    @Test fun recordingGoesOnWhileTheFollowIsHidden() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        lib.follow(youtube.source, youtube.creatorId)
        lib.show(youtube, false)

        lib.store(youtube, original)

        assertEquals(setOf("ya"), lib.pendingIds())
        assertEquals(0, lib.inbox.pendingGroupCount().first())
        lib.show(youtube, true)
        assertEquals(listOf("ya"), lib.inbox.entries(preferredGroup).first().map { it.itemId })
    }

    @Test fun theNotificationChoiceAndTheSwitchDoNotAffectEachOther() = runTest {
        val lib = twoChannels()
        suspend fun row() = assertNotNull(lib.db.subscriptions().get("rss", "c1"))
        assertTrue(row().showInInbox)

        for (mode in NotifyMode.entries) {
            lib.subscriptions.setNotify(row(), mode)
            assertEquals(setOf<InboxGroupKey>(channelOne, channelTwo), lib.groupKeys(), mode.name)
        }
        lib.subscriptions.setNotify(row(), NotifyMode.ALWAYS)
        lib.show("rss", "c1", false)
        assertEquals(NotifyMode.ALWAYS, row().notify)
        assertEquals(setOf<InboxGroupKey>(channelTwo), lib.groupKeys())
    }

    @Test fun anEntryAShownFollowAlsoHoldsStaysWhicheverCopyCameFirst() = runTest {
        for (order in listOf(listOf(original, copy), listOf(copy, original))) {
            val lib = linkedChannels()
            for (item in order) lib.store(if (item.source == youtube.source) youtube else peertube, item)
            val name = order.map { it.itemId }.toString()
            assertEquals(setOf<InboxGroupKey>(preferredGroup), lib.groupKeys(), name)

            lib.show(youtube, false)
            assertEquals(setOf<InboxGroupKey>(otherGroup), lib.groupKeys(), name)
            assertEquals(listOf("pb"), lib.inbox.entries(otherGroup).first().map { it.itemId }, name)
            assertEquals(1, lib.db.inbox().count(), name)

            lib.show(peertube, false)
            assertEquals(0, lib.inbox.pendingGroupCount().first(), name)

            lib.show(youtube, true)
            assertEquals(setOf<InboxGroupKey>(preferredGroup), lib.groupKeys(), name)
        }
    }

    @Test fun acknowledgingTheShownCopySettlesTheHiddenOneAndUndoBringsBothBack() = runTest {
        val lib = linkedChannels()
        lib.store(youtube, original)
        lib.store(peertube, copy)
        lib.show(youtube, false)

        val token = lib.inbox.acknowledgeGroup(otherGroup)
        assertTrue(lib.pendingIds().isEmpty())
        lib.show(youtube, true)
        assertEquals(0, lib.inbox.pendingGroupCount().first())

        lib.inbox.undo(token)
        assertEquals(setOf("ya", "pb"), lib.pendingIds())
        assertEquals(setOf<InboxGroupKey>(preferredGroup), lib.groupKeys())
    }

    @Test fun acknowledgingAGroupLeavesTheEntriesAnotherGroupLists() = runTest {
        val lib = linkedChannels()
        lib.store(youtube, original)
        lib.store(peertube, copy, video(peertube, "own", "Only here", 90))
        assertEquals(setOf<InboxGroupKey>(preferredGroup, otherGroup), lib.groupKeys())
        assertEquals(listOf("own"), lib.inbox.entries(otherGroup).first().map { it.itemId })

        lib.inbox.acknowledgeGroup(otherGroup)

        assertEquals(setOf<InboxGroupKey>(preferredGroup), lib.groupKeys())
        assertEquals(setOf("ya", "pb"), lib.pendingIds())
    }

    @Test fun aCopyOfAnAcknowledgedEntryRecordsNothing() = runTest {
        val lib = linkedChannels()
        lib.store(youtube, original)
        lib.inbox.acknowledgeGroup(preferredGroup)

        lib.store(peertube, copy)

        assertEquals(listOf("ya"), lib.db.inbox().list().map { it.itemId })
        assertEquals(0, lib.inbox.pendingGroupCount().first())
    }

    /** One item that both channels of a source deliver, as a talk of two hosts. */
    private fun shared(creatorId: String, at: Long? = INBOX_START + INBOX_HOUR) = FeedItem("rss", "both", creatorId, creatorId, ContentType.VIDEO, "Both", "https://x/both", publishedAtMillis = at)

    private suspend fun twoHosts(): Pair<TestGraph, List<Subscription>> {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        val subs = listOf("c1", "c2").map { id ->
            lib.follow("rss", id)
            assertNotNull(lib.db.subscriptions().get("rss", id))
        }
        return lib to subs
    }

    private suspend fun TestGraph.holder() = db.inbox().list().single().let { it.subCreatorId to it.creatorName }

    @Test fun anItemOfTwoFollowsMovesToTheShownOneWhenTheOtherIsHidden() = runTest {
        val (lib, subs) = twoHosts()
        lib.store(subs[0], shared("c1"))
        lib.store(subs[1], shared("c2"))
        assertEquals("c1" to "c1", lib.holder())
        val first = lib.db.inbox().list().single()

        lib.show("rss", "c1", false)

        assertEquals("c2" to "c2", lib.holder())
        assertEquals(first.firstSeenAtMillis, lib.db.inbox().list().single().firstSeenAtMillis)
        assertEquals(setOf<InboxGroupKey>(channelTwo), lib.groupKeys())

        lib.show("rss", "c1", true)
        assertEquals(setOf<InboxGroupKey>(channelTwo), lib.groupKeys())
    }

    @Test fun aShownFollowThatDeliversTheItemOfAHiddenOneTakesItsEvent() = runTest {
        for (at in listOf(INBOX_START + INBOX_HOUR, null)) {
            val (lib, subs) = twoHosts()
            // why: an undated item is only news before a known one
            lib.db.feed().upsertAll(listOf(shared("c1", at).copy(itemId = "old", firstSeenAtMillis = INBOX_START)))
            val old = shared("c1", at).copy(itemId = "old")
            lib.show("rss", "c1", false)
            lib.store(subs[0], shared("c1", at), old)
            assertEquals("c1" to "c1", lib.db.inbox().list().single { it.itemId == "both" }.let { it.subCreatorId to it.creatorName }, "$at")

            lib.store(subs[1], shared("c2", at))

            assertEquals("c2", lib.db.inbox().list().single { it.itemId == "both" }.subCreatorId, "$at")
            assertTrue(channelTwo in lib.groupKeys(), "$at")
        }
    }

    @Test fun oneStoreOfBothFollowsGivesTheItemToTheShownOne() = runTest {
        val (lib, _) = twoHosts()
        lib.show("rss", "c1", false)

        lib.feedWrites.store(listOf(shared("c1"), shared("c2")))

        assertEquals("c2" to "c2", lib.holder())
    }

    @Test fun anEventStaysWhereItIsWhenNoShownFollowHadItAsNews() = runTest {
        val (lib, subs) = twoHosts()
        lib.store(subs[0], shared("c1"))
        // why: followed after the item came out, so it is part of the catalogue of c2
        lib.db.followStates().upsert(FollowState("rss", "c2", baselineComplete = true, baselineAtMillis = INBOX_START + 2 * INBOX_HOUR))
        lib.store(subs[1], shared("c2"))
        lib.show("rss", "c1", false)
        assertEquals("c1", lib.holder().first)

        val (both, _) = twoHosts()
        both.store(subs[0], shared("c1"))
        both.show("rss", "c2", false)
        both.store(subs[1], shared("c2"))
        both.show("rss", "c1", false)
        assertEquals("c1", both.holder().first)
    }

    @Test fun anAcknowledgedEventOfAHiddenFollowDoesNotMove() = runTest {
        val (lib, subs) = twoHosts()
        lib.store(subs[0], shared("c1"))
        lib.inbox.acknowledgeGroup(channelOne)
        lib.show("rss", "c1", false)

        lib.store(subs[1], shared("c2"))

        assertEquals("c1", lib.holder().first)
        assertEquals(0, lib.inbox.pendingGroupCount().first())
    }
}
