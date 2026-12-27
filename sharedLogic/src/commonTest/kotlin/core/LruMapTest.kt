package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LruMapTest {
    @Test fun dropsTheEntryUsedLongestAgoPastItsLimit() {
        val map = lruMap<String, Int>(2)
        map["a"] = 1
        map["b"] = 2
        map["c"] = 3
        assertEquals(listOf("b", "c"), map.keys.toList())
    }

    @Test fun aReadCountsAsAUse() {
        val map = lruMap<String, Int>(2)
        map["a"] = 1
        map["b"] = 2
        assertEquals(1, map["a"])
        assertNull(map["missing"])
        map["c"] = 3
        assertEquals(listOf("a", "c"), map.keys.toList())
    }

    @Test fun aWriteToAKnownKeyCountsAsAUseAndReturnsWhatItReplaced() {
        val map = lruMap<String, Int>(2)
        assertNull(map.put("a", 1))
        assertNull(map.put("b", 2))
        assertEquals(1, map.put("a", 10))
        map["c"] = 3
        assertEquals(mapOf("a" to 10, "c" to 3), map.toMap())
    }

    @Test fun addingSeveralAtOnceKeepsTheLimit() {
        val map = lruMap<Int, Int>(3)
        map.putAll((1..5).associateWith { it })
        assertEquals(listOf(3, 4, 5), map.keys.toList())
    }

    @Test fun aNullValueIsAnEntryToo() {
        val map = lruMap<String, Int?>(2)
        map["a"] = null
        map["b"] = 2
        assertNull(map["a"])
        map["c"] = 3
        assertTrue("a" in map)
        assertEquals(2, map.size)
    }
}
