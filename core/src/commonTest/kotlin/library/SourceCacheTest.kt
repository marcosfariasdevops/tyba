package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceCacheTest {
    @Test fun aFreshRowStandsInForTheSourceAndAStaleOneIsFetchedAgain() = runBlocking<Unit> {
        var now = 1_000_000L
        val l = testLibrary(clock = { now })
        var calls = 0
        suspend fun get() = l.cachedOrFetch("s", SOURCE_OWNER, "k", 1_000) { calls++; listOf("v$calls") }
        assertEquals(listOf("v1"), get())
        now += 999
        assertEquals(listOf("v1"), get())
        now += 1
        assertEquals(listOf("v2"), get())
        assertEquals(2, calls)
    }

    @Test fun aRowFromAClockAheadOfOursIsNotFresh() = runBlocking<Unit> {
        var now = 1_000_000L
        val l = testLibrary(clock = { now })
        l.cachePut("s", SOURCE_OWNER, "k", "peer")
        now -= 10
        assertFalse(l.isFresh("s", SOURCE_OWNER, "k", 1_000))
        assertEquals("ours", l.cachedOrFetch("s", SOURCE_OWNER, "k", 1_000) { "ours" })
    }

    @Test fun aFailedFetchStoresNothing() = runBlocking<Unit> {
        val l = testLibrary()
        runCatching { l.cachedOrFetch<String>("s", SOURCE_OWNER, "k", 1_000) { error("down") } }
        assertNull(l.db.channelCache().get("s", SOURCE_OWNER, "k"))
    }

    @Test fun pruneDropsRowsAndFilesPastTheKeepTime() = runBlocking<Unit> {
        val dir = Files.createTempDirectory("tyba-cache-test").toFile()
        try {
            var now = CACHE_KEEP_MILLIS * 2
            val l = Library(testDatabase(), clock = { now }, cacheDir = dir)
            l.cachePut("s", "old", "k", "x")
            val subs = File(dir, SUBTITLES_DIR).apply { mkdirs() }
            val oldFile = File(subs, "old.vtt").apply { writeText("x"); setLastModified(1_000) }
            now += CACHE_KEEP_MILLIS + 1
            val newFile = File(subs, "new.vtt").apply { writeText("x"); setLastModified(now) }
            l.cachePut("s", "new", "k", "y")
            l.pruneCaches()
            assertNull(l.db.channelCache().get("s", "old", "k"))
            assertNotNull(l.db.channelCache().get("s", "new", "k"))
            assertFalse(oldFile.exists())
            assertTrue(newFile.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun lruMapKeepsTheEntriesUsedLast() {
        val m = lruMap<String, Int>(2)
        m["a"] = 1; m["b"] = 2
        m["a"]
        m["c"] = 3
        assertEquals(setOf("a", "c"), m.keys)
    }

    @Test fun reuseOffAlwaysAsksTheSource() = runBlocking<Unit> {
        val l = testLibrary()
        l.set(ReusePagesPref, ReusePages.OFF)
        l.cachePut("s", SOURCE_OWNER, "k", "old")
        assertEquals(0, l.pagesFreshMillis())
        assertFalse(l.isFresh("s", SOURCE_OWNER, "k", l.pagesFreshMillis()))
        assertEquals(30 * 60_000L, testLibrary().pagesFreshMillis())
    }
}
