package io.gitlab.marcosfariasdev.tyba.sharedlogic.queue

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.fakeHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class QueueTest {
    private fun item(id: String) = PlayItem("s", id, ContentType.VIDEO, "T$id", "https://t/$id")
    private suspend fun TestGraph.ids() = queueRepository.queue().first().map { it.itemId }

    private suspend fun filled(): TestGraph = testGraph().also { l -> listOf("a", "b", "c").forEach { l.queueRepository.enqueue(item(it)) } }

    @Test
    fun enqueueDedupes() = runTest {
        val l = filled()
        l.queueRepository.enqueue(item("a"))
        assertEquals(listOf("a", "b", "c"), l.ids())
        assertEquals(listOf(0, 1, 2), l.queueRepository.queue().first().map { it.position })
    }

    @Test
    fun playNext() = runTest {
        val l = filled()
        l.queueRepository.playNext(item("x"))
        assertEquals(listOf("x", "a", "b", "c"), l.ids())
        l.queueRepository.playNext(item("c"))
        assertEquals(listOf("c", "x", "a", "b"), l.ids())
        assertEquals(listOf(0, 1, 2, 3), l.queueRepository.queue().first().map { it.position })
    }

    @Test
    fun advanceKeepsPlayedAndPointsAtCurrent() = runTest {
        val l = filled()
        assertEquals("a", l.queueRepository.advanceQueue()?.itemId)
        assertEquals("b", l.queueRepository.advanceQueue()?.itemId)
        val q = l.queueRepository.queue().first()
        assertEquals(listOf("a", "b", "c"), q.map { it.itemId })
        assertEquals(1, q.pointerIndex())
        assertEquals(listOf("a"), q.played().map { it.itemId })
        assertEquals(listOf("c"), q.upNext().map { it.itemId })
    }

    @Test
    fun endOfQueueKeepsPointerOnLast() = runTest {
        val l = filled()
        repeat(3) { l.queueRepository.advanceQueue() }
        assertNull(l.queueRepository.advanceQueue())
        assertEquals(2, l.queueRepository.queue().first().pointerIndex())
    }

    @Test
    fun retreatMovesPointerBackThenReleasesFirstRow() = runTest {
        val l = filled()
        repeat(3) { l.queueRepository.advanceQueue() }
        assertEquals("b", l.queueRepository.retreatQueue(item("c"))?.itemId)
        assertEquals("a", l.queueRepository.retreatQueue(item("b"))?.itemId)
        assertNull(l.queueRepository.retreatQueue(item("a")))
        assertEquals(-1, l.queueRepository.queue().first().pointerIndex())
        assertNull(l.queueRepository.retreatQueue(item("zzz")))
    }

    @Test
    fun retreatIgnoresItemsFromOutsideTheQueue() = runTest {
        val l = filled()
        l.queueRepository.advanceQueue()
        l.queueRepository.advanceQueue()
        assertNull(l.queueRepository.retreatQueue(item("outside")))
        assertEquals(1, l.queueRepository.queue().first().pointerIndex())
    }

    @Test
    fun playFromQueueMovesPointerWithoutRemoving() = runTest {
        val l = filled()
        val c = l.queueRepository.queue().first()[2]
        assertEquals("c", l.queueRepository.playFromQueue(c.id)?.itemId)
        assertEquals(listOf("a", "b", "c"), l.ids())
        assertEquals(2, l.queueRepository.queue().first().pointerIndex())
    }

    @Test
    fun playNextInsertsAfterPointer() = runTest {
        val l = filled()
        l.queueRepository.advanceQueue()
        l.queueRepository.advanceQueue()
        l.queueRepository.playNext(item("x"))
        assertEquals(listOf("a", "b", "x", "c"), l.ids())
    }

    @Test
    fun playNextOfAPlayedItemMovesItAfterPointer() = runTest {
        val l = filled()
        l.queueRepository.advanceQueue()
        l.queueRepository.advanceQueue()
        l.queueRepository.playNext(item("a"))
        assertEquals(listOf("b", "a", "c"), l.ids())
        assertEquals(0, l.queueRepository.queue().first().pointerIndex())
    }

    @Test
    fun enqueueOfAPlayedItemMovesItToTheEnd() = runTest {
        val l = filled()
        l.queueRepository.advanceQueue()
        l.queueRepository.advanceQueue()
        l.queueRepository.enqueue(item("a"))
        assertEquals(listOf("b", "c", "a"), l.ids())
        assertEquals(listOf("c", "a"), l.queueRepository.queue().first().upNext().map { it.itemId })
        l.queueRepository.enqueue(item("c"))
        assertEquals(listOf("b", "c", "a"), l.ids())
    }

    @Test
    fun removingTheCurrentRowFallsBackToThePreviousOne() = runTest {
        val l = filled()
        l.queueRepository.advanceQueue()
        l.queueRepository.advanceQueue()
        l.queueRepository.removeFromQueue(l.queueRepository.queue().first()[1].id)
        assertEquals(listOf("a", "c"), l.ids())
        assertEquals(0, l.queueRepository.queue().first().pointerIndex())
        l.queueRepository.removeFromQueue(l.queueRepository.queue().first()[0].id)
        assertEquals(-1, l.queueRepository.queue().first().pointerIndex())
    }

    @Test
    fun reorderingAcrossThePointerChangesPlayedness() = runTest {
        val l = filled()
        l.queueRepository.advanceQueue()
        l.queueRepository.advanceQueue()
        l.queueRepository.moveInQueue(l.queueRepository.queue().first()[0].id, 2)
        assertEquals(listOf("b", "c", "a"), l.ids())
        assertEquals(listOf("c", "a"), l.queueRepository.queue().first().upNext().map { it.itemId })
    }

    @Test
    fun clearPlayedKeepsCurrentAndUpNext() = runTest {
        val l = filled()
        l.queueRepository.advanceQueue()
        l.queueRepository.advanceQueue()
        l.queueRepository.clearPlayed()
        assertEquals(listOf("b", "c"), l.ids())
        assertEquals(0, l.queueRepository.queue().first().pointerIndex())
    }

    @Test
    fun playedIsTrimmedToTheCap() = runTest {
        val l = testGraph()
        repeat(MAX_PLAYED + 10) { l.queueRepository.enqueue(item("i$it")) }
        repeat(MAX_PLAYED + 10) { l.queueRepository.advanceQueue() }
        val q = l.queueRepository.queue().first()
        assertEquals(MAX_PLAYED, q.played().size)
        assertEquals("i${MAX_PLAYED + 9}", q.last().itemId)
        assertEquals("i9", q.first().itemId)
    }

    @Test
    fun move() = runTest {
        val l = filled()
        suspend fun idOf(x: String) = l.queueRepository.queue().first().first { it.itemId == x }.id
        l.queueRepository.moveInQueue(idOf("a"), 2)
        assertEquals(listOf("b", "c", "a"), l.ids())
        l.queueRepository.moveInQueue(idOf("a"), 0)
        assertEquals(listOf("a", "b", "c"), l.ids())
        l.queueRepository.moveInQueue(idOf("a"), 99)
        assertEquals(listOf("b", "c", "a"), l.ids())
        l.queueRepository.moveInQueue(idOf("a"), -5)
        assertEquals(listOf("a", "b", "c"), l.ids())
        assertEquals(listOf(0, 1, 2), l.queueRepository.queue().first().map { it.position })
    }

    @Test
    fun restoringARemovedRowPutsItBackWhereItWas() = runTest {
        val l = filled()
        val removed = l.queueRepository.queue().first()[1]
        l.queueRepository.removeFromQueue(removed.id)
        l.queueRepository.restoreToQueue(removed, 1)
        assertEquals(listOf("a", "b", "c"), l.ids())
        assertEquals(listOf(0, 1, 2), l.queueRepository.queue().first().map { it.position })
    }

    @Test
    fun restoringTheCurrentRowTakesThePointerBack() = runTest {
        val l = filled()
        l.queueRepository.advanceQueue()
        l.queueRepository.advanceQueue()
        val removed = l.queueRepository.queue().first()[1]
        l.queueRepository.removeFromQueue(removed.id)
        l.queueRepository.restoreToQueue(removed, 1)
        assertEquals(listOf("a", "b", "c"), l.ids())
        assertEquals(1, l.queueRepository.queue().first().pointerIndex())
        assertEquals(1, l.queueRepository.queue().first().count { it.current })
    }

    @Test
    fun restoringAnAlreadyQueuedItemChangesNothing() = runTest {
        val l = filled()
        l.queueRepository.restoreToQueue(l.queueRepository.queue().first()[0], 2)
        assertEquals(listOf("a", "b", "c"), l.ids())
    }

    @Test
    fun removeAndClear() = runTest {
        val l = filled()
        l.queueRepository.removeFromQueue(l.queueRepository.queue().first()[1].id)
        assertEquals(listOf("a", "c"), l.ids())
        l.queueRepository.clearQueue()
        assertEquals(emptyList(), l.ids())
    }

    @Test
    fun enqueueReportsWhatHappened() = runTest {
        val l = testGraph()
        assertEquals(QueueOutcome.Added, l.queueRepository.enqueue(item("a")).outcome)
        assertEquals(QueueOutcome.Added, l.queueRepository.enqueue(item("b")).outcome)
        assertEquals(QueueOutcome.AlreadyQueued, l.queueRepository.enqueue(item("a")).outcome)
        assertEquals(listOf("a", "b"), l.ids())
        l.queueRepository.advanceQueue()
        val again = l.queueRepository.enqueue(item("a"))
        assertEquals(QueueOutcome.Added, again.outcome)
        assertEquals(0, again.previousIndex)
        assertEquals(listOf("b", "a"), l.ids())
    }

    @Test
    fun playNextReportsWhatHappened() = runTest {
        val l = testGraph()
        val first = l.queueRepository.playNext(item("a"))
        assertEquals(QueueOutcome.Added, first.outcome)
        assertEquals(true, first.upNextWasEmpty)
        l.queueRepository.enqueue(item("b"))
        l.queueRepository.enqueue(item("c"))
        assertEquals(QueueOutcome.AlreadyNext, l.queueRepository.playNext(item("a")).outcome)
        val moved = l.queueRepository.playNext(item("c"))
        assertEquals(QueueOutcome.MovedNext, moved.outcome)
        assertEquals(2, moved.previousIndex)
        assertEquals(listOf("c", "a", "b"), l.ids())
        val fresh = l.queueRepository.playNext(item("d"))
        assertEquals(QueueOutcome.Added, fresh.outcome)
        assertEquals(false, fresh.upNextWasEmpty)
    }

    @Test
    fun undoRestoresTheQueue() = runTest {
        val l = filled()
        val added = l.queueRepository.enqueue(item("x"))
        l.queueRepository.undoQueue(item("x"), added)
        assertEquals(listOf("a", "b", "c"), l.ids())
        val moved = l.queueRepository.playNext(item("c"))
        l.queueRepository.undoQueue(item("c"), moved)
        assertEquals(listOf("a", "b", "c"), l.ids())
        val dup = l.queueRepository.enqueue(item("a"))
        l.queueRepository.undoQueue(item("a"), dup)
        assertEquals(listOf("a", "b", "c"), l.ids())
    }

    @Test
    fun shuffleReordersOnlyWhatIsUpNextAndCanBeUndone() = runTest {
        val l = filled()
        listOf("d", "e", "f").forEach { l.queueRepository.enqueue(item(it)) }
        repeat(2) { l.queueRepository.advanceQueue() }
        val before = l.queueRepository.shuffleUpNext(Random(3))
        val shuffled = l.ids()
        assertEquals(listOf("a", "b"), shuffled.take(2))
        assertEquals(setOf("c", "d", "e", "f"), shuffled.drop(2).toSet())
        assertNotEquals(listOf("c", "d", "e", "f"), shuffled.drop(2))
        assertEquals(1, l.queueRepository.queue().first().pointerIndex())
        l.queueRepository.enqueue(item("g"))
        l.queueRepository.orderUpNext(before)
        assertEquals(listOf("a", "b", "c", "d", "e", "f", "g"), l.ids(), "what was added since stays, at the end")
    }

    @Test
    fun aShuffleAlwaysChangesTheOrderShown() = runTest {
        repeat(8) { seed ->
            val l = filled()
            l.queueRepository.advanceQueue()
            l.queueRepository.shuffleUpNext(Random(seed))
            assertEquals(listOf("a", "c", "b"), l.ids(), "seed $seed")
        }
    }

    @Test
    fun aShuffleLeavesAHiddenRowInItsPlace() = runTest {
        val l = testGraph()
        listOf(item("a"), item("b"), item("x").copy(contentRating = ContentRating.PORNOGRAPHIC), item("c")).forEach { l.queueRepository.enqueue(it) }
        l.queueRepository.advanceQueue()
        assertEquals(listOf("a", "b", "c"), l.ids())
        l.queueRepository.shuffleUpNext(Random(1))
        assertEquals(listOf("a", "c", "b"), l.ids())
        l.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        assertEquals(listOf("a", "c", "x", "b"), l.ids())
    }

    @Test
    fun undoingAShuffleAfterPreviousKeepsWhatWasPlayingFirst() = runTest {
        val l = filled()
        listOf("d", "e").forEach { l.queueRepository.enqueue(item(it)) }
        repeat(2) { l.queueRepository.advanceQueue() }
        val before = l.queueRepository.shuffleUpNext(Random(3))
        l.queueRepository.retreatQueue(item("b"))
        l.queueRepository.orderUpNext(before)
        assertEquals(listOf("a", "b", "c", "d", "e"), l.ids())
    }

    @Test
    fun itemStateSeesQueuedOnlyWhileUpNext() = runTest {
        val l = filled()
        val actions = ItemActions(l, DownloadManager(l, fakeHost(tempDirectory("queue"))))
        assertEquals(true, actions.state(item("a")).first().queued)
        l.queueRepository.advanceQueue()
        assertEquals(false, actions.state(item("a")).first().queued)
        assertEquals(false, actions.state(item("zzz")).first().queued)
    }
}
