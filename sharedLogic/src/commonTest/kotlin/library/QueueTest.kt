package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QueueTest {
    private fun item(id: String) = PlayItem("s", id, ContentType.VIDEO, "T$id", "https://t/$id")
    private suspend fun Library.ids() = queue().first().map { it.itemId }

    private suspend fun filled(): Library = testLibrary().also { l -> listOf("a", "b", "c").forEach { l.enqueue(item(it)) } }

    @Test
    fun enqueueDedupes() = runTest {
        val l = filled()
        l.enqueue(item("a"))
        assertEquals(listOf("a", "b", "c"), l.ids())
        assertEquals(listOf(0, 1, 2), l.queue().first().map { it.position })
    }

    @Test
    fun playNext() = runTest {
        val l = filled()
        l.playNext(item("x"))
        assertEquals(listOf("x", "a", "b", "c"), l.ids())
        l.playNext(item("c"))
        assertEquals(listOf("c", "x", "a", "b"), l.ids())
        assertEquals(listOf(0, 1, 2, 3), l.queue().first().map { it.position })
    }

    @Test
    fun advanceKeepsPlayedAndPointsAtCurrent() = runTest {
        val l = filled()
        assertEquals("a", l.advanceQueue()?.itemId)
        assertEquals("b", l.advanceQueue()?.itemId)
        val q = l.queue().first()
        assertEquals(listOf("a", "b", "c"), q.map { it.itemId })
        assertEquals(1, q.pointerIndex())
        assertEquals(listOf("a"), q.played().map { it.itemId })
        assertEquals(listOf("c"), q.upNext().map { it.itemId })
    }

    @Test
    fun endOfQueueKeepsPointerOnLast() = runTest {
        val l = filled()
        repeat(3) { l.advanceQueue() }
        assertNull(l.advanceQueue())
        assertEquals(2, l.queue().first().pointerIndex())
    }

    @Test
    fun retreatMovesPointerBackThenReleasesFirstRow() = runTest {
        val l = filled()
        repeat(3) { l.advanceQueue() }
        assertEquals("b", l.retreatQueue(item("c"))?.itemId)
        assertEquals("a", l.retreatQueue(item("b"))?.itemId)
        assertNull(l.retreatQueue(item("a")))
        assertEquals(-1, l.queue().first().pointerIndex())
        assertNull(l.retreatQueue(item("zzz")))
    }

    @Test
    fun retreatIgnoresItemsFromOutsideTheQueue() = runTest {
        val l = filled()
        l.advanceQueue()
        l.advanceQueue()
        assertNull(l.retreatQueue(item("outside")))
        assertEquals(1, l.queue().first().pointerIndex())
    }

    @Test
    fun playFromQueueMovesPointerWithoutRemoving() = runTest {
        val l = filled()
        val c = l.queue().first()[2]
        assertEquals("c", l.playFromQueue(c.id)?.itemId)
        assertEquals(listOf("a", "b", "c"), l.ids())
        assertEquals(2, l.queue().first().pointerIndex())
    }

    @Test
    fun playNextInsertsAfterPointer() = runTest {
        val l = filled()
        l.advanceQueue()
        l.advanceQueue()
        l.playNext(item("x"))
        assertEquals(listOf("a", "b", "x", "c"), l.ids())
    }

    @Test
    fun playNextOfAPlayedItemMovesItAfterPointer() = runTest {
        val l = filled()
        l.advanceQueue()
        l.advanceQueue()
        l.playNext(item("a"))
        assertEquals(listOf("b", "a", "c"), l.ids())
        assertEquals(0, l.queue().first().pointerIndex())
    }

    @Test
    fun enqueueOfAPlayedItemMovesItToTheEnd() = runTest {
        val l = filled()
        l.advanceQueue()
        l.advanceQueue()
        l.enqueue(item("a"))
        assertEquals(listOf("b", "c", "a"), l.ids())
        assertEquals(listOf("c", "a"), l.queue().first().upNext().map { it.itemId })
        l.enqueue(item("c"))
        assertEquals(listOf("b", "c", "a"), l.ids())
    }

    @Test
    fun removingTheCurrentRowFallsBackToThePreviousOne() = runTest {
        val l = filled()
        l.advanceQueue()
        l.advanceQueue()
        l.removeFromQueue(l.queue().first()[1].id)
        assertEquals(listOf("a", "c"), l.ids())
        assertEquals(0, l.queue().first().pointerIndex())
        l.removeFromQueue(l.queue().first()[0].id)
        assertEquals(-1, l.queue().first().pointerIndex())
    }

    @Test
    fun reorderingAcrossThePointerChangesPlayedness() = runTest {
        val l = filled()
        l.advanceQueue()
        l.advanceQueue()
        l.moveInQueue(l.queue().first()[0].id, 2)
        assertEquals(listOf("b", "c", "a"), l.ids())
        assertEquals(listOf("c", "a"), l.queue().first().upNext().map { it.itemId })
    }

    @Test
    fun clearPlayedKeepsCurrentAndUpNext() = runTest {
        val l = filled()
        l.advanceQueue()
        l.advanceQueue()
        l.clearPlayed()
        assertEquals(listOf("b", "c"), l.ids())
        assertEquals(0, l.queue().first().pointerIndex())
    }

    @Test
    fun playedIsTrimmedToTheCap() = runTest {
        val l = testLibrary()
        repeat(MAX_PLAYED + 10) { l.enqueue(item("i$it")) }
        repeat(MAX_PLAYED + 10) { l.advanceQueue() }
        val q = l.queue().first()
        assertEquals(MAX_PLAYED, q.played().size)
        assertEquals("i${MAX_PLAYED + 9}", q.last().itemId)
        assertEquals("i9", q.first().itemId)
    }

    @Test
    fun move() = runTest {
        val l = filled()
        suspend fun idOf(x: String) = l.queue().first().first { it.itemId == x }.id
        l.moveInQueue(idOf("a"), 2)
        assertEquals(listOf("b", "c", "a"), l.ids())
        l.moveInQueue(idOf("a"), 0)
        assertEquals(listOf("a", "b", "c"), l.ids())
        l.moveInQueue(idOf("a"), 99)
        assertEquals(listOf("b", "c", "a"), l.ids())
        l.moveInQueue(idOf("a"), -5)
        assertEquals(listOf("a", "b", "c"), l.ids())
        assertEquals(listOf(0, 1, 2), l.queue().first().map { it.position })
    }

    @Test
    fun restoringARemovedRowPutsItBackWhereItWas() = runTest {
        val l = filled()
        val removed = l.queue().first()[1]
        l.removeFromQueue(removed.id)
        l.restoreToQueue(removed, 1)
        assertEquals(listOf("a", "b", "c"), l.ids())
        assertEquals(listOf(0, 1, 2), l.queue().first().map { it.position })
    }

    @Test
    fun restoringTheCurrentRowTakesThePointerBack() = runTest {
        val l = filled()
        l.advanceQueue()
        l.advanceQueue()
        val removed = l.queue().first()[1]
        l.removeFromQueue(removed.id)
        l.restoreToQueue(removed, 1)
        assertEquals(listOf("a", "b", "c"), l.ids())
        assertEquals(1, l.queue().first().pointerIndex())
        assertEquals(1, l.queue().first().count { it.current })
    }

    @Test
    fun restoringAnAlreadyQueuedItemChangesNothing() = runTest {
        val l = filled()
        l.restoreToQueue(l.queue().first()[0], 2)
        assertEquals(listOf("a", "b", "c"), l.ids())
    }

    @Test
    fun removeAndClear() = runTest {
        val l = filled()
        l.removeFromQueue(l.queue().first()[1].id)
        assertEquals(listOf("a", "c"), l.ids())
        l.clearQueue()
        assertEquals(emptyList(), l.ids())
    }

    @Test
    fun enqueueReportsWhatHappened() = runTest {
        val l = testLibrary()
        assertEquals(QueueOutcome.Added, l.enqueue(item("a")).outcome)
        assertEquals(QueueOutcome.Added, l.enqueue(item("b")).outcome)
        assertEquals(QueueOutcome.AlreadyQueued, l.enqueue(item("a")).outcome)
        assertEquals(listOf("a", "b"), l.ids())
        l.advanceQueue()
        val again = l.enqueue(item("a"))
        assertEquals(QueueOutcome.Added, again.outcome)
        assertEquals(0, again.previousIndex)
        assertEquals(listOf("b", "a"), l.ids())
    }

    @Test
    fun playNextReportsWhatHappened() = runTest {
        val l = testLibrary()
        val first = l.playNext(item("a"))
        assertEquals(QueueOutcome.Added, first.outcome)
        assertEquals(true, first.upNextWasEmpty)
        l.enqueue(item("b"))
        l.enqueue(item("c"))
        assertEquals(QueueOutcome.AlreadyNext, l.playNext(item("a")).outcome)
        val moved = l.playNext(item("c"))
        assertEquals(QueueOutcome.MovedNext, moved.outcome)
        assertEquals(2, moved.previousIndex)
        assertEquals(listOf("c", "a", "b"), l.ids())
        val fresh = l.playNext(item("d"))
        assertEquals(QueueOutcome.Added, fresh.outcome)
        assertEquals(false, fresh.upNextWasEmpty)
    }

    @Test
    fun undoRestoresTheQueue() = runTest {
        val l = filled()
        val added = l.enqueue(item("x"))
        l.undoQueue(item("x"), added)
        assertEquals(listOf("a", "b", "c"), l.ids())
        val moved = l.playNext(item("c"))
        l.undoQueue(item("c"), moved)
        assertEquals(listOf("a", "b", "c"), l.ids())
        val dup = l.enqueue(item("a"))
        l.undoQueue(item("a"), dup)
        assertEquals(listOf("a", "b", "c"), l.ids())
    }

    @Test
    fun itemStateSeesQueuedOnlyWhileUpNext() = runTest {
        val l = filled()
        assertEquals(true, l.itemState(item("a")).first().queued)
        l.advanceQueue()
        assertEquals(false, l.itemState(item("a")).first().queued)
        assertEquals(false, l.itemState(item("zzz")).first().queued)
    }
}
