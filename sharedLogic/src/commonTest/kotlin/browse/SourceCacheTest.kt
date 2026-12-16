package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CACHE_KEEP_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelCacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReuseHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReuseHeadersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReusePages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReusePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SUBTITLES_DIR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TabPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.isFresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.lruMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pruneCaches
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import okio.Path.Companion.toOkioPath
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val ENTRY = CacheEntry.exploreSections("s")
private val SECTIONS = listOf(FeedSection("a", "A"))

class SourceCacheTest {
    @Test fun aFreshRowStandsInForTheSourceAndAStaleOneIsFetchedAgain() = runBlocking<Unit> {
        var now = 1_000_000L
        val l = testGraph(clock = { now })
        l.prefs.set(ReuseHeadersPref, ReuseHeaders.HOURS_6)
        var calls = 0
        suspend fun get() = l.sourceCalls.cachedOrFetch(ENTRY) {
            calls++
            listOf(FeedSection("v$calls", "V"))
        }
        assertEquals("v1", get().single().id)
        now += 6 * 60 * 60_000L - 1
        assertEquals("v1", get().single().id)
        now += 1
        assertEquals("v2", get().single().id)
        assertEquals(2, calls)
    }

    @Test fun aRowFromAClockAheadOfOursIsNotFresh() = runBlocking<Unit> {
        var now = 1_000_000L
        val l = testGraph(clock = { now })
        l.sourceCalls.write(ENTRY, SECTIONS)
        now -= 10
        assertFalse(l.sourceCalls.read(ENTRY)!!.fresh)
        assertEquals("ours", l.sourceCalls.cachedOrFetch(ENTRY) { listOf(FeedSection("ours", "O")) }.single().id)
    }

    @Test fun aFailedFetchStoresNothing() = runBlocking<Unit> {
        val l = testGraph()
        runCatching { l.sourceCalls.cachedOrFetch(ENTRY) { error("down") } }
        assertNull(l.db.channelCache().get("s", "", "explore:sections"))
    }

    @Test fun pruneDropsRowsAndFilesPastTheKeepTime() = runBlocking<Unit> {
        val dir = Files.createTempDirectory("tyba-cache-test").toFile()
        try {
            var now = CACHE_KEEP_MILLIS * 2
            val l = TestGraph(testDatabase(), clock = { now }, cacheDir = dir.toOkioPath())
            l.sourceCalls.write(CacheEntry.channelHeader("s", "old"), Creator("old", "O", "u"))
            val subs = File(dir, SUBTITLES_DIR).apply { mkdirs() }
            val oldFile = File(subs, "old.vtt").apply {
                writeText("x")
                setLastModified(1_000)
            }
            val nested = File(subs, "nested").apply { mkdirs() }.also { it.setLastModified(1_000) }
            now += CACHE_KEEP_MILLIS + 1
            val newFile = File(subs, "new.vtt").apply {
                writeText("x")
                setLastModified(now)
            }
            l.sourceCalls.write(CacheEntry.channelHeader("s", "new"), Creator("new", "N", "u"))
            pruneCaches(l.db.channelCache(), l.db.textVariants(), l.cacheDir, l.ioDispatcher, l.clock())
            assertNull(l.db.channelCache().get("s", "old", "creator"))
            assertNotNull(l.db.channelCache().get("s", "new", "creator"))
            assertFalse(oldFile.exists())
            assertTrue(newFile.exists())
            assertTrue(nested.isDirectory)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun pruneDropsTextVariantsPastTheKeepTime() = runBlocking<Unit> {
        var now = CACHE_KEEP_MILLIS * 2
        val l = testGraph(clock = { now })
        l.db.textVariants().upsert(TextVariant("s", "old", "en", "Old", null, 1_000))
        now += CACHE_KEEP_MILLIS + 1
        l.db.textVariants().upsert(TextVariant("s", "new", "en", "New", null, now))
        pruneCaches(l.db.channelCache(), l.db.textVariants(), l.cacheDir, l.ioDispatcher, l.clock())
        assertNull(l.db.textVariants().get("s", "old", "en"))
        assertNotNull(l.db.textVariants().get("s", "new", "en"))
    }

    @Test fun lruMapKeepsTheEntriesUsedLast() {
        val m = lruMap<String, Int>(2)
        m["a"] = 1
        m["b"] = 2
        m["a"]
        m["c"] = 3
        assertEquals(setOf("a", "c"), m.keys)
    }

    @Test fun reuseOffAlwaysAsksTheSource() = runBlocking<Unit> {
        val l = testGraph()
        l.prefs.set(ReuseHeadersPref, ReuseHeaders.OFF)
        l.sourceCalls.write(ENTRY, SECTIONS)
        assertFalse(l.sourceCalls.read(ENTRY)!!.fresh)
        var calls = 0
        l.sourceCalls.cachedOrFetch(ENTRY) {
            calls++
            SECTIONS
        }
        assertEquals(1, calls)
    }

    @Test fun entriesKeepTheStoredKeys() = runBlocking<Unit> {
        val l = testGraph()
        l.sourceCalls.write(CacheEntry.channelHeader("src", "c1"), Creator("c1", "C", "u"))
        assertNotNull(l.db.channelCache().get("src", "c1", "creator"))
        for (t in CreatorTab.entries) {
            l.sourceCalls.write(CacheEntry.channelTab("src", "c1", t), TabPage())
            assertNotNull(l.db.channelCache().get("src", "c1", "tab:" + t.name.lowercase()), t.name)
        }
        l.sourceCalls.write(CacheEntry.exploreSections("src"), SECTIONS)
        assertNotNull(l.db.channelCache().get("src", "", "explore:sections"))
        l.sourceCalls.write(CacheEntry.explorePage("src", "trending"), Page<Item>(emptyList()))
        assertNotNull(l.db.channelCache().get("src", "", "explore:feed:trending"))
    }

    @Test fun aRowStoredBeforeIsFound() = runBlocking<Unit> {
        val l = testGraph(clock = { 5_000 })
        l.db.channelCache().put(ChannelCacheEntry("src", "c1", "creator", lenientJson.encodeToString(Creator("c1", "C", "u")), 5_000))
        val got = l.sourceCalls.read(CacheEntry.channelHeader("src", "c1"))!!
        assertEquals("C", got.value.name)
        assertTrue(got.fresh)
    }

    @Test fun aRowThatNoLongerDecodesIsAbsent() = runBlocking<Unit> {
        val l = testGraph()
        l.db.channelCache().put(ChannelCacheEntry("src", "c1", "creator", "{not json", 0))
        assertNull(l.sourceCalls.read(CacheEntry.channelHeader("src", "c1")))
    }

    @Test fun headersAndPagesUseTheirOwnWindow() = runBlocking<Unit> {
        var now = 1_000_000L
        val l = testGraph(clock = { now })
        l.prefs.set(ReuseHeadersPref, ReuseHeaders.HOURS_6)
        l.prefs.set(ReusePagesPref, ReusePages.MIN_15)
        l.sourceCalls.write(CacheEntry.channelHeader("src", "c1"), Creator("c1", "C", "u"))
        l.sourceCalls.write(CacheEntry.channelTab("src", "c1", CreatorTab.VIDEOS), TabPage())
        now += 20 * 60_000L
        assertTrue(l.sourceCalls.read(CacheEntry.channelHeader("src", "c1"))!!.fresh)
        assertFalse(l.sourceCalls.read(CacheEntry.channelTab("src", "c1", CreatorTab.VIDEOS))!!.fresh)
    }

    @Test fun isFreshRule() {
        assertTrue(isFresh(1000, 1000, 1))
        assertFalse(isFresh(1000, 1001, 1))
        assertFalse(isFresh(1000, 999, 10))
    }
}
