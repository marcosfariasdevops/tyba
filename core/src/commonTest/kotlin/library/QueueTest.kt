package io.gitlab.marcosfariasdev.tyba.core.library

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
    fun removeClearTake() = runTest {
        val l = filled()
        l.removeFromQueue(l.queue().first()[1].id)
        assertEquals(listOf("a", "c"), l.ids())
        assertEquals("a", l.takeNext()?.itemId)
        assertEquals("c", l.takeNext()?.itemId)
        assertNull(l.takeNext())
        l.enqueue(item("z"))
        l.clearQueue()
        assertEquals(emptyList(), l.ids())
    }
}
