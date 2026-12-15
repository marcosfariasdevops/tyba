package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MarkWatchedTest {
    private val video = PlayItem("a", "v1", ContentType.VIDEO, "Video", "u", "c", "n", durationSeconds = 100)

    @Test fun markingWatchedFinishesTheItemEvenWithHistoryPaused() = runBlocking {
        val l = testGraph()
        l.prefs.set(HistoryPausedPref, true)
        l.history.markWatched(video)
        val row = l.db.history().get("a", "v1")!!
        assertTrue(row.finished)
        assertEquals(100_000, row.durationMillis)
        assertEquals(0, l.history.resumePosition(video))
    }

    @Test fun markingWatchedKeepsAnEarlierRowsDetails() = runBlocking {
        val l = testGraph()
        l.history.recordProgress(video, 40_000, 200_000, live = false)
        l.history.markWatched(video)
        val row = l.db.history().get("a", "v1")!!
        assertTrue(row.finished)
        assertEquals(200_000, row.positionMillis)
    }

    @Test fun markingUnwatchedLeavesHistoryButKeepsWatchTime() = runBlocking {
        val l = testGraph()
        l.history.recordProgress(video, 40_000, 100_000, live = false)
        l.db.watchSessions().insertAll(listOf(WatchSession("a", "v1", ContentType.VIDEO, "Video", "c", "n", startedAtMillis = 1, endedAtMillis = 2, watchedMillis = 30_000)))
        l.history.markUnwatched("a", "v1")
        assertNull(l.db.history().get("a", "v1"))
        assertEquals(1, l.db.watchSessions().list().size)
    }

    @Test fun hideWatchedLeavesFinishedItemsOutOfTheFeed() = runBlocking {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c", "n")))
        l.db.feed().upsertAll(
            listOf(
                FeedItem("a", "v1", "c", "n", ContentType.VIDEO, "one", "u", publishedAtMillis = 2),
                FeedItem("a", "v2", "c", "n", ContentType.VIDEO, "two", "u", publishedAtMillis = 1),
            ),
        )
        l.history.markWatched(video)
        l.history.recordProgress(video.copy(itemId = "v2"), 20_000, 100_000, live = false)
        suspend fun ids() = l.feed.items(FeedFilter()).first().map { it.itemId }
        assertEquals(listOf("v1", "v2"), ids())
        l.prefs.set(HideWatchedPref, true)
        assertEquals(listOf("v2"), ids())
    }
}
