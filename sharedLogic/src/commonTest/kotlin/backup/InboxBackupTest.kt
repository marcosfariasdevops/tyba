package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.follow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.inboxEvent
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InboxBackupTest {
    @Test fun backupMergeKeepsTheHigherFollowGenerationAndACompleteBaseline() = runTest {
        val src = testGraph()
        val dst = testGraph()
        src.db.followStates().upsertAll(
            listOf(
                FollowState("rss", "lower-src", generation = 2, baselineComplete = true, baselineAtMillis = 20),
                FollowState("rss", "higher-src", generation = 4, baselineComplete = false, baselineAtMillis = 40),
                FollowState("rss", "complete-src", generation = 5, baselineComplete = true, baselineAtMillis = 50),
                FollowState("rss", "incomplete-src", generation = 6, baselineComplete = false, baselineAtMillis = 70),
            ),
        )
        dst.db.followStates().upsertAll(
            listOf(
                FollowState("rss", "lower-src", generation = 3, baselineComplete = false, baselineAtMillis = 30),
                FollowState("rss", "higher-src", generation = 3, baselineComplete = true, baselineAtMillis = 35),
                FollowState("rss", "complete-src", generation = 5, baselineComplete = false, baselineAtMillis = 45),
                FollowState("rss", "incomplete-src", generation = 6, baselineComplete = true, baselineAtMillis = 65),
            ),
        )
        // why: a completed local baseline is kept only while this device still holds a feed row of the follow
        dst.db.subscriptions().upsert(Subscription("rss", "incomplete-src", "Incomplete"))
        dst.db.feed().upsertAll(
            listOf(
                FeedItem(
                    "rss", "known", "incomplete-src", "Incomplete", ContentType.VIDEO, "Known", "https://x/known",
                    fetchedAtMillis = 1, firstSeenAtMillis = 1,
                ),
            ),
        )

        dst.backup.restore(src.backup.export(), RestoreMode.MERGE)

        val rows = dst.db.followStates().list().associateBy { it.creatorId }
        assertEquals(3 to false, rows.getValue("lower-src").let { it.generation to it.baselineComplete })
        assertEquals(4 to false, rows.getValue("higher-src").let { it.generation to it.baselineComplete })
        assertEquals(5 to false, rows.getValue("complete-src").let { it.generation to it.baselineComplete })
        assertEquals(6 to true, rows.getValue("incomplete-src").let { it.generation to it.baselineComplete })
        assertEquals(null, rows.getValue("lower-src").baselineAtMillis)
        assertEquals(null, rows.getValue("higher-src").baselineAtMillis)
        assertEquals(null, rows.getValue("complete-src").baselineAtMillis)
        assertEquals(65L, rows.getValue("incomplete-src").baselineAtMillis)
    }

    @Test fun backupMergeDropsInboxEventsOfAnOlderGenerationThanTheLocalFollow() = runTest {
        val src = testGraph()
        val dst = testGraph()
        src.db.followStates().upsert(
            FollowState("rss", "c1", generation = 2, baselineComplete = true, baselineAtMillis = 20),
        )
        dst.db.followStates().upsert(
            FollowState("rss", "c1", generation = 3, baselineComplete = true, baselineAtMillis = 30),
        )
        src.db.inbox().insertIgnore(
            listOf(
                inboxEvent("old", source = "rss", subSource = "rss", subCreatorId = "c1", generation = 2),
                inboxEvent("current", source = "rss", subSource = "rss", subCreatorId = "c1", generation = 3),
            ),
        )

        dst.backup.restore(src.backup.export(), RestoreMode.MERGE)

        assertEquals(setOf("current"), dst.db.inbox().list().map { it.itemId }.toSet())
        assertEquals(3, dst.db.followStates().get("rss", "c1")?.generation)
    }

    // why: a file saved without the history section, or before the Inbox existed, has no events, so its restore leaves that table alone
    @Test fun aReplaceWithAFileWithoutInboxEventsDropsThePendingOnesOfFollowsItLacks() = runTest {
        val src = testGraph()
        src.follow("rss", "kept")
        val dst = testGraph()
        dst.follow("rss", "kept")
        dst.follow("rss", "gone")
        dst.db.inbox().insertIgnore(
            listOf(
                inboxEvent("k", source = "rss", subSource = "rss", subCreatorId = "kept"),
                inboxEvent("g", source = "rss", subSource = "rss", subCreatorId = "gone"),
                inboxEvent("read", source = "rss", subSource = "rss", subCreatorId = "gone").copy(ackAtMillis = 150, ackOrigin = InboxAckOrigin.OPEN),
            ),
        )

        dst.backup.restore(src.backup.export(DEFAULT_BACKUP_SECTIONS - BackupSection.HISTORY), RestoreMode.REPLACE)

        assertEquals(setOf("k", "read"), dst.db.inbox().list().map { it.itemId }.toSet())
    }

    @Test fun aBackupCarriesShowInInboxAndAMergeKeepsTheLocalChoice() = runTest {
        val src = testGraph()
        src.db.subscriptions().insertIgnore(listOf(Subscription("rss", "hidden", "Hidden", showInInbox = false), Subscription("rss", "shown", "Shown")))
        val dst = testGraph()
        dst.db.subscriptions().upsert(Subscription("rss", "shown", "Shown", showInInbox = false))
        suspend fun shown() = dst.db.subscriptions().list().associate { it.creatorId to it.showInInbox }

        dst.backup.restore(src.backup.export(), RestoreMode.MERGE)
        assertEquals(mapOf("hidden" to false, "shown" to false), shown())

        dst.backup.restore(src.backup.export(), RestoreMode.REPLACE)
        assertEquals(mapOf("hidden" to false, "shown" to true), shown())
    }

    @Test fun backupMergeKeepsALocalUndoneInboxRow() = runTest {
        val src = testGraph()
        val dst = testGraph()
        val event = inboxEvent("e1", source = "rss", subSource = "rss", subCreatorId = "c1")
        src.db.inbox().insertIgnore(listOf(event.copy(ackAtMillis = 150, ackOrigin = InboxAckOrigin.OPEN)))
        dst.follow("rss", "c1")
        dst.db.inbox().insertIgnore(listOf(event))
        val inbox = dst.get<InboxRepository>()
        val token = inbox.acknowledge(setOf(event.entryKey), InboxAckOrigin.OPEN)
        inbox.undo(token)

        dst.backup.restore(src.backup.export(), RestoreMode.MERGE)

        val kept = dst.db.inbox().list().single()
        assertNull(kept.ackAtMillis)
        assertEquals("UNDONE", kept.ackOrigin?.name)
    }
}
