package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.defaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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

    private fun chapter(n: Int) = PlayItem("a", "c$n", ContentType.COMIC, "Ch $n", "u", entry = EntryRef("m", "Manga", "v1", 1, n.toDouble()))

    // why: a parameter with the default, because detekt's InjectDispatcher flags Dispatchers.Default used in a body
    private fun CoroutineScope.readSizes(l: TestGraph, seen: MutableList<Int>, dispatcher: CoroutineDispatcher = Dispatchers.Default) = launch(dispatcher) {
        l.db.history().observeOfSeries("a", "m").takeWhile { it.size < 6 }.collect { seen += it.size }
    }

    @Test fun markingSeveralIsOneChangeForWhoeverReadsHistory() = runBlocking {
        val l = testGraph()
        val seen = mutableListOf<Int>()
        val reading = readSizes(l, seen)
        l.history.markWatched((1..5).map(::chapter))
        assertEquals((1..5).map { "c$it" }.toSet(), l.db.history().observeOfSeries("a", "m").first().filter { it.finished }.map { it.itemId }.toSet())
        l.history.markWatched(chapter(6))
        reading.join()
        assertTrue(seen.all { it == 0 || it == 5 }, seen.toString())
    }

    @Test fun aMarkThatFailsHalfwayWritesNothing() = runBlocking {
        val l = testGraph()
        val failing = object : TrackingRepository by l.tracking {
            override suspend fun trackAfterHistory(items: List<PlayItem>, finishedNow: Boolean, zone: TimeZone): Unit = error("disk full")
        }
        val history = RoomHistoryRepository(l.db, l.prefs, l.thisDevice, l.deviceSync, failing, lazy { l.mediaLinkRepository }, l.gatekeeper, l.sourceCalls, l.scope, l.defaultDispatcher, l.get()) { 1_000L }
        assertFailsWith<IllegalStateException> { history.markWatched((1..3).map(::chapter)) }
        assertEquals(emptyList(), l.db.history().observeOfSeries("a", "m").first())
    }

    @Test fun theLastOfSeveralMarkedIsTheLastRead() = runBlocking {
        val l = testGraph()
        l.history.markWatched(listOf(chapter(1), chapter(2), chapter(3)))
        assertEquals("c3", l.db.history().observeLastOfSeries("a", "m").first()?.itemId)
    }

    @Test fun markingSeveralUnwatchedTakesOnlyThemOut() = runBlocking {
        val l = testGraph()
        l.history.markWatched((1..3).map(::chapter))
        l.history.markUnwatched("a", listOf("c1", "c3", "never-seen"))
        assertEquals(listOf("c2"), l.db.history().observeOfSeries("a", "m").first().map { it.itemId })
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
