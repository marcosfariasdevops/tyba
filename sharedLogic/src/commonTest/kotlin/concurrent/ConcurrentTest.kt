package io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConcurrentTest {
    @Test fun getOrCreateMakesTheValueOnce() {
        val map = concurrentMap<String, Int>()
        var made = 0
        assertEquals(
            1,
            map.getOrCreate("a") {
                made++
                1
            },
        )
        assertEquals(
            1,
            map.getOrCreate("a") {
                made++
                2
            },
        )
        assertEquals(1, made)
    }

    @Test fun updateSeesTheCurrentValueAndNullRemoves() {
        val map = concurrentMap<String, Int>()
        assertEquals(1, map.update("a") { _, v -> (v ?: 0) + 1 })
        assertEquals(2, map.update("a") { _, v -> (v ?: 0) + 1 })
        assertNull(map.update("a") { _, _ -> null })
        assertFalse("a" in map)
    }

    @Test fun mergeValueStoresOrCombines() {
        val map = concurrentMap<String, Int>()
        assertEquals(3, map.mergeValue("a", 3, Int::plus))
        assertEquals(7, map.mergeValue("a", 4, Int::plus))
    }

    @Test fun putIfMissingKeepsTheFirstValue() {
        val map = concurrentMap<String, Int>()
        assertNull(map.putIfMissing("a", 1))
        assertEquals(1, map.putIfMissing("a", 2))
        assertEquals(1, map["a"])
    }

    @Test fun removeIfAndReplaceIfActOnlyOnTheExpectedValue() {
        val map = concurrentMap<String, Int>()
        map["a"] = 1
        assertFalse(map.removeIf("a", 2))
        assertFalse(map.replaceIf("a", 2, 3))
        assertTrue(map.replaceIf("a", 1, 3))
        assertEquals(3, map["a"])
        assertTrue(map.removeIf("a", 3))
        assertTrue(map.isEmpty())
    }

    @Test fun aCopyOfACollectionWhoseOnlyElementLeftIsEmpty() {
        // as another thread leaves it between the two questions: one element by its size, none by the time it is read
        val leaving = object : AbstractCollection<String>() {
            override val size = 1

            override fun iterator(): Iterator<String> = emptyList<String>().iterator()
        }
        assertFailsWith<NoSuchElementException> { leaving.toList() }
        assertEquals(emptyList(), leaving.copied())
        assertEquals(listOf("a"), setOf("a").copied())
    }

    @Test fun setAndListBehaveAsCollections() {
        val set = concurrentSet<String>()
        assertTrue(set.add("a"))
        assertFalse(set.add("a"))
        val list = copyOnWriteList(listOf(1, 2))
        for (n in list) list.add(n + 10)
        assertEquals(listOf(1, 2, 11, 12), list)
    }

    @Test fun lockReturnsTheBlockValueAndIsReentrant() {
        val lock = newLock()
        assertEquals(2, lock.withLock { lock.withLock { 1 } + 1 })
    }

    @Test fun lockReleasesWhenTheBlockThrows() {
        val lock = newLock()
        assertFailsWith<IllegalStateException> { lock.withLock { error("boom") } }
        assertEquals(1, lock.withLock { 1 })
    }
}
