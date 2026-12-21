package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.inboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class InboxDevice(val id: String) {
    val library: TestGraph = testGraph()
    val store = SyncStore(library.db)
    val cursors = mutableMapOf<String, Long>()
}

private suspend fun inboxDevice(id: String) = InboxDevice(id).also { it.store.start(id) }

private suspend fun pullInbox(to: InboxDevice, from: InboxDevice) {
    val all = mutableListOf<Change>()
    var cursor = to.cursors[from.id] ?: 0
    while (true) {
        val page = from.store.after(cursor, to.id, limit = 100)
        if (page.isEmpty()) break
        all += page
        cursor = page.last().seq
    }
    to.cursors[from.id] = cursor
    to.store.apply(all)
}

private fun inboxRow(e: InboxEvent, ackOrigin: String? = e.ackOrigin?.name): String = JsonObject(
    mapOf(
        "source" to JsonPrimitive(e.source),
        "itemId" to JsonPrimitive(e.itemId),
        "creatorId" to JsonPrimitive(e.creatorId),
        "creatorName" to JsonPrimitive(e.creatorName),
        "type" to JsonPrimitive(e.type.name),
        "title" to JsonPrimitive(e.title),
        "url" to JsonPrimitive(e.url),
        "thumbnail" to (e.thumbnail?.let { JsonPrimitive(it) } ?: JsonNull),
        "durationSeconds" to (e.durationSeconds?.let { JsonPrimitive(it) } ?: JsonNull),
        "publishedAtMillis" to (e.publishedAtMillis?.let { JsonPrimitive(it) } ?: JsonNull),
        "episode" to (e.entry?.let { JsonPrimitive(Json.encodeToString(EntryRef.serializer(), it)) } ?: JsonNull),
        "thumbnails" to JsonPrimitive("[]"),
        "contentRating" to (e.contentRating?.let { JsonPrimitive(it.name.lowercase()) } ?: JsonNull),
        "kind" to JsonPrimitive(e.kind.name),
        "entryKey" to JsonPrimitive(e.entryKey),
        "subSource" to JsonPrimitive(e.subSource),
        "subCreatorId" to JsonPrimitive(e.subCreatorId),
        "generation" to JsonPrimitive(e.generation),
        "firstSeenAtMillis" to JsonPrimitive(e.firstSeenAtMillis),
        "discovery" to JsonPrimitive(e.discovery.name),
        "ackAtMillis" to (e.ackAtMillis?.let { JsonPrimitive(it) } ?: JsonNull),
        "ackOrigin" to (ackOrigin?.let { JsonPrimitive(it) } ?: JsonNull),
    ),
).toString()

private fun followRow(s: FollowState): String = JsonObject(
    mapOf(
        "source" to JsonPrimitive(s.source),
        "creatorId" to JsonPrimitive(s.creatorId),
        "generation" to JsonPrimitive(s.generation),
        "baselineComplete" to JsonPrimitive(if (s.baselineComplete) 1 else 0),
        "baselineAtMillis" to (s.baselineAtMillis?.let { JsonPrimitive(it) } ?: JsonNull),
    ),
).toString()

class InboxSyncTest {
    @Test fun aPeersUnreadReplayNeverClearsALocalAcknowledgement() = runTest {
        val b = inboxDevice("b")
        val local = inboxEvent("e1", ackAtMillis = 100, ackOrigin = InboxAckOrigin.OPEN)
        b.library.db.inbox().upsertAll(listOf(local))
        val pk = """["rss","e1"]"""
        val ts = assertNotNull(b.store.logged("inbox_events", pk)).ts + 10
        val replay = Change("inbox_events", pk, ts, "a", false, inboxRow(local.copy(ackAtMillis = null, ackOrigin = null)))

        b.store.apply(listOf(replay))

        val kept = b.library.db.inbox().list().single()
        assertEquals(100L, kept.ackAtMillis)
        assertEquals(InboxAckOrigin.OPEN, kept.ackOrigin)
    }

    @Test fun theEarlierOfTwoAcknowledgementsWinsInSync() = runTest {
        val b = inboxDevice("b")
        val first = inboxEvent("e1", ackAtMillis = 100, ackOrigin = InboxAckOrigin.OPEN)
        val second = inboxEvent("e2", ackAtMillis = 300, ackOrigin = InboxAckOrigin.PEER)
        b.library.db.inbox().upsertAll(listOf(first, second))
        val pk1 = """["rss","e1"]"""
        val pk2 = """["rss","e2"]"""
        val ts1 = assertNotNull(b.store.logged("inbox_events", pk1)).ts + 10
        val ts2 = assertNotNull(b.store.logged("inbox_events", pk2)).ts + 10
        val changes = listOf(
            Change("inbox_events", pk1, ts1, "a", false, inboxRow(first.copy(ackAtMillis = 300, ackOrigin = InboxAckOrigin.PEER))),
            Change("inbox_events", pk2, ts2, "a", false, inboxRow(second.copy(ackAtMillis = 100, ackOrigin = InboxAckOrigin.MARK_SEEN))),
        )

        b.store.apply(changes)

        val rows = b.library.db.inbox().list().associateBy { it.itemId }
        assertEquals(100L, rows.getValue("e1").ackAtMillis)
        assertEquals(InboxAckOrigin.OPEN, rows.getValue("e1").ackOrigin)
        assertEquals(100L, rows.getValue("e2").ackAtMillis)
        assertEquals(InboxAckOrigin.MARK_SEEN, rows.getValue("e2").ackOrigin)
    }

    @Test fun anEventOfAnOlderGenerationFromAnOfflinePeerIsDroppedAfterUnfollow() = runTest {
        val a = inboxDevice("a")
        val b = inboxDevice("b")
        a.library.db.subscriptions().upsert(Subscription("rss", "c1", "C1"))
        a.library.db.followStates().upsert(
            FollowState("rss", "c1", generation = 0, baselineComplete = true, baselineAtMillis = 10),
        )
        val event = inboxEvent("e1", subSource = "rss", subCreatorId = "c1", generation = 0)
        a.library.db.inbox().upsertAll(listOf(event))
        pullInbox(b, a)
        assertEquals(1, b.library.db.inbox().list().size)

        a.library.subscriptions.remove("rss", "c1")
        assertEquals(1, assertNotNull(a.library.db.followStates().get("rss", "c1")).generation)
        assertTrue(a.library.db.inbox().list().isEmpty())

        b.library.db.inbox().upsertAll(listOf(event.copy(title = "edited offline")))
        val pk = """["rss","e1"]"""
        val tombstone = assertNotNull(a.store.logged("inbox_events", pk))
        assertTrue(tombstone.deleted)
        val stale = b.store.after(0, "a", tables = setOf("inbox_events")).single { it.device == "b" }
        a.store.apply(listOf(stale.copy(ts = tombstone.ts + 1)))

        assertTrue(a.library.db.inbox().list().isEmpty())
        assertEquals(1, assertNotNull(a.library.db.followStates().get("rss", "c1")).generation)
    }

    @Test fun followStateSyncKeepsTheHigherGeneration() = runTest {
        val pk = """["rss","c1"]"""
        val localLower = inboxDevice("b")
        localLower.library.db.followStates().upsert(
            FollowState("rss", "c1", generation = 3, baselineComplete = false, baselineAtMillis = 30),
        )
        val ts = assertNotNull(localLower.store.logged("follow_states", pk)).ts
        localLower.store.apply(
            listOf(
                Change(
                    "follow_states",
                    pk,
                    ts + 10,
                    "a",
                    false,
                    followRow(FollowState("rss", "c1", generation = 2, baselineComplete = true, baselineAtMillis = 20)),
                ),
            ),
        )
        val kept = assertNotNull(localLower.library.db.followStates().get("rss", "c1"))
        assertEquals(3, kept.generation)
        assertFalse(kept.baselineComplete)
        assertEquals(30L, kept.baselineAtMillis)

        val localHigher = inboxDevice("b")
        localHigher.library.db.followStates().upsert(
            FollowState("rss", "c1", generation = 3, baselineComplete = false, baselineAtMillis = 30),
        )
        localHigher.store.apply(
            listOf(
                Change(
                    "follow_states",
                    pk,
                    1,
                    "a",
                    false,
                    followRow(FollowState("rss", "c1", generation = 4, baselineComplete = false, baselineAtMillis = 40)),
                ),
            ),
        )
        val updated = assertNotNull(localHigher.library.db.followStates().get("rss", "c1"))
        assertEquals(4, updated.generation)
        assertEquals(40L, updated.baselineAtMillis)
    }

    @Test fun followStateSyncKeepsACompleteBaselineAtTheSameGeneration() = runTest {
        val pk = """["rss","c1"]"""
        val localIncomplete = inboxDevice("b")
        localIncomplete.library.db.followStates().upsert(
            FollowState("rss", "c1", generation = 4, baselineComplete = false, baselineAtMillis = 30),
        )
        localIncomplete.store.apply(
            listOf(
                Change(
                    "follow_states",
                    pk,
                    1,
                    "a",
                    false,
                    followRow(FollowState("rss", "c1", generation = 4, baselineComplete = true, baselineAtMillis = 40)),
                ),
            ),
        )
        val completed = assertNotNull(localIncomplete.library.db.followStates().get("rss", "c1"))
        assertEquals(4, completed.generation)
        assertTrue(completed.baselineComplete)
        assertEquals(40L, completed.baselineAtMillis)

        val localComplete = inboxDevice("b")
        localComplete.library.db.followStates().upsert(
            FollowState("rss", "c1", generation = 4, baselineComplete = true, baselineAtMillis = 40),
        )
        val ts = assertNotNull(localComplete.store.logged("follow_states", pk)).ts
        localComplete.store.apply(
            listOf(
                Change(
                    "follow_states",
                    pk,
                    ts + 10,
                    "a",
                    false,
                    followRow(FollowState("rss", "c1", generation = 4, baselineComplete = false, baselineAtMillis = 50)),
                ),
            ),
        )
        val kept = assertNotNull(localComplete.library.db.followStates().get("rss", "c1"))
        assertEquals(4, kept.generation)
        assertTrue(kept.baselineComplete)
        assertEquals(40L, kept.baselineAtMillis)
    }

    @Test fun showInInboxSyncsWithItsSubscriptionAndCountsAsOnWhenAPeerRowLacksIt() = runTest {
        val a = inboxDevice("a")
        val b = inboxDevice("b")
        val sub = Subscription("rss", "c1", "C1")
        a.library.db.subscriptions().upsert(sub)
        pullInbox(b, a)
        assertTrue(assertNotNull(b.library.db.subscriptions().get("rss", "c1")).showInInbox)

        a.library.subscriptions.setShowInInbox(sub, false)
        pullInbox(b, a)
        assertFalse(assertNotNull(b.library.db.subscriptions().get("rss", "c1")).showInInbox)

        val row = """{"source":"rss","creatorId":"c2","name":"C2","addedAtMillis":1}"""
        b.store.apply(listOf(Change("subscriptions", """["rss","c2"]""", 1, "a", false, row)))
        assertTrue(assertNotNull(b.library.db.subscriptions().get("rss", "c2")).showInInbox)
    }

    @Test fun anAcknowledgementUnderAnOlderKeySettlesThePendingCopyOnBothDevices() = runTest {
        val youtube = Subscription("youtube", "UCa", "Alice")
        val peertube = Subscription("peertube", "alice@pt", "Alice")
        fun video(sub: Subscription, id: String) = FeedItem(sub.source, id, sub.creatorId, sub.name, ContentType.VIDEO, "Rockets explained", "https://x/$id", durationSeconds = 600, publishedAtMillis = 100)

        suspend fun InboxDevice.store(sub: Subscription, item: FeedItem) = RefreshWrites(library.koin.get()).run {
            add(sub, listOf(item), null)
            flush()
        }

        suspend fun InboxDevice.event(id: String) = library.db.inbox().list().single { it.itemId == id }

        val a = inboxDevice("a")
        val b = inboxDevice("b")
        a.library.db.subscriptions().insertIgnore(listOf(youtube, peertube))
        a.library.db.followStates().upsertAll(listOf(youtube, peertube).map { FollowState(it.source, it.creatorId, baselineComplete = true, baselineAtMillis = 10) })
        a.library.mediaLinkRepository.newMediaLink(youtube.asMember(), peertube.asMember())
        a.library.mediaLinkRepository.setSourceOrder(listOf(youtube.source, peertube.source))
        pullInbox(b, a)
        b.library.mediaLinkRepository.setSourceOrder(listOf(youtube.source, peertube.source))

        a.store(peertube, video(peertube, "pb"))
        a.library.get<InboxRepository>().acknowledge(setOf("peertube:pb"), InboxAckOrigin.OPEN)
        b.store(peertube, video(peertube, "pb"))
        b.store(youtube, video(youtube, "ya"))
        assertEquals(setOf("youtube:ya"), b.library.db.inbox().list().map { it.entryKey }.toSet())
        pullInbox(a, b)
        pullInbox(b, a)

        for (device in listOf(a, b)) {
            device.library.mediaLinkRepository.rematchAll()
            assertEquals("peertube:pb", device.event("pb").entryKey, device.id)
            assertNull(device.event("ya").ackAtMillis, device.id)

            device.library.updates.record(emptyList(), 1_000_000)

            val acknowledged = device.event("pb")
            assertNotNull(acknowledged.ackAtMillis, device.id)
            assertEquals(acknowledged.ackAtMillis, device.event("ya").ackAtMillis, device.id)
            assertEquals(InboxAckOrigin.OPEN, device.event("ya").ackOrigin, device.id)
            assertEquals(0, device.library.get<InboxRepository>().pendingGroupCount().first(), device.id)
        }
    }

    @Test fun acknowledgeSyncUndoSyncLeavesBothDevicesPending() = runTest {
        val a = inboxDevice("a")
        val b = inboxDevice("b")
        a.library.db.subscriptions().upsert(Subscription("rss", "c1", "C1"))
        a.library.db.followStates().upsert(FollowState("rss", "c1", generation = 0, baselineComplete = true, baselineAtMillis = 10))
        val event = inboxEvent("e1", source = "rss", subSource = "rss", subCreatorId = "c1")
        a.library.db.inbox().upsertAll(listOf(event))
        pullInbox(b, a)
        val inbox = a.library.get<InboxRepository>()
        val token = inbox.acknowledge(setOf(event.entryKey), InboxAckOrigin.OPEN)
        pullInbox(b, a)
        assertNotNull(b.library.db.inbox().list().single().ackAtMillis)

        inbox.undo(token)
        val undone = a.library.db.inbox().list().single()
        assertNull(undone.ackAtMillis)
        assertEquals("UNDONE", undone.ackOrigin?.name)
        pullInbox(b, a)

        val synced = b.library.db.inbox().list().single()
        assertNull(synced.ackAtMillis)
        assertEquals("UNDONE", synced.ackOrigin?.name)
    }

    @Test fun aClearedUndoneRowFollowsTheLaterWriteRule() = runTest {
        val b = inboxDevice("b")
        val local = inboxEvent("e1", ackAtMillis = 100, ackOrigin = InboxAckOrigin.OPEN)
        b.library.db.inbox().upsertAll(listOf(local))
        val pk = """["rss","e1"]"""
        val ts = assertNotNull(b.store.logged("inbox_events", pk)).ts
        val cleared = inboxRow(local.copy(ackAtMillis = null, ackOrigin = null), ackOrigin = "UNDONE")

        b.store.apply(listOf(Change("inbox_events", pk, ts - 10, "a", false, cleared)))
        val kept = b.library.db.inbox().list().single()
        assertEquals(100L, kept.ackAtMillis)
        assertEquals(InboxAckOrigin.OPEN, kept.ackOrigin)

        b.store.apply(listOf(Change("inbox_events", pk, ts + 10, "a", false, cleared)))
        val undone = b.library.db.inbox().list().single()
        assertNull(undone.ackAtMillis)
        assertEquals("UNDONE", undone.ackOrigin?.name)
    }

    @Test fun anAcknowledgementAgainstALocalUndoFollowsTheLaterWriteRule() = runTest {
        val b = inboxDevice("b")
        b.library.db.subscriptions().upsert(Subscription("rss", "c1", "C1"))
        b.library.db.followStates().upsert(FollowState("rss", "c1", generation = 0, baselineComplete = true, baselineAtMillis = 10))
        val local = inboxEvent("e1", source = "rss", subSource = "rss", subCreatorId = "c1")
        b.library.db.inbox().upsertAll(listOf(local))
        val inbox = b.library.get<InboxRepository>()
        val token = inbox.acknowledge(setOf(local.entryKey), InboxAckOrigin.OPEN)
        inbox.undo(token)
        val pk = """["rss","e1"]"""
        val ts = assertNotNull(b.store.logged("inbox_events", pk)).ts
        val incoming = inboxRow(local.copy(ackAtMillis = 200, ackOrigin = InboxAckOrigin.PEER))

        b.store.apply(listOf(Change("inbox_events", pk, ts - 10, "a", false, incoming)))
        val stillUndone = b.library.db.inbox().list().single()
        assertNull(stillUndone.ackAtMillis)
        assertEquals("UNDONE", stillUndone.ackOrigin?.name)

        b.store.apply(listOf(Change("inbox_events", pk, ts + 10, "a", false, incoming)))
        val acked = b.library.db.inbox().list().single()
        assertEquals(200L, acked.ackAtMillis)
        assertEquals(InboxAckOrigin.PEER, acked.ackOrigin)
    }
}
