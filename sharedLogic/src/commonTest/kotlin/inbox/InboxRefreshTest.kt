package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class InboxRefreshTest {
    @Test fun acknowledgedEventsStayResolvedWhenARefreshRecordsTheSameItemAgain() = runTest {
        val lib = testGraph(clock = { INBOX_START + INBOX_DAY })
        val sub = Subscription("manga", "show", "Show", kind = SubscriptionKind.SERIES)
        lib.db.subscriptions().upsert(sub)
        lib.db.followStates().upsert(
            FollowState(sub.source, sub.creatorId, baselineComplete = true, baselineAtMillis = INBOX_START),
        )
        fun chapter(id: String) = FeedItem(
            source = sub.source,
            itemId = id,
            creatorId = sub.creatorId,
            creatorName = sub.name,
            type = ContentType.COMIC,
            title = "Chapter 12 $id",
            url = "https://x/$id",
            publishedAtMillis = INBOX_START + INBOX_DAY,
            entry = EntryRef("series-1", "Show", sectionId = "s1", section = 1, number = 12.0),
        )
        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(chapter("en")), null)
            flush()
        }
        val inbox = lib.get<InboxRepository>()
        val key = InboxGroupKey.Series(WorkKey("manga", "series-1"))
        val event = inbox.entries(key).first().single()
        inbox.acknowledge(setOf(event.entryKey), InboxAckOrigin.OPEN)
        assertEquals(emptyList(), inbox.pendingGroups().first())
        assertEquals(0, inbox.pendingGroupCount().first())

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(chapter("pt")), null)
            flush()
        }

        assertEquals(emptyList(), inbox.pendingGroups().first())
        assertEquals(0, inbox.pendingGroupCount().first())
        assertEquals(emptyList(), inbox.entries(key).first())
        val kept = lib.db.inbox().list().single()
        assertEquals("en", kept.itemId)
        assertEquals(InboxAckOrigin.OPEN, kept.ackOrigin)
        assertNotNull(kept.ackAtMillis)
    }
}
