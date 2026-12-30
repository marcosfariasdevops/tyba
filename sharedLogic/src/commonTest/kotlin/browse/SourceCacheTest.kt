package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.TabPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CACHE_KEEP_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReuseHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReuseHeadersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SUBTITLES_DIR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.lruMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.pruneCaches
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteTree
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.exists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isDirectory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.setLastModified
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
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
        runCatchingExceptions { l.sourceCalls.cachedOrFetch(ENTRY) { error("down") } }
        assertNull(l.db.channelCache().get("s", "", "explore:sections"))
    }

    @Test fun pruneDropsRowsAndFilesPastTheKeepTime() = runBlocking<Unit> {
        val dir = tempDirectory("tyba-cache-test")
        try {
            var now = CACHE_KEEP_MILLIS * 2
            val l = TestGraph(testDatabase(), clock = { now }, cacheDir = dir)
            l.sourceCalls.write(CacheEntry.channelHeader("s", "old"), Creator("old", "O", "u"))
            val subs = (dir / SUBTITLES_DIR).also { it.mkdirs() }
            val oldFile = (subs / "old.vtt").also {
                it.writeText("x")
                setLastModified(it, 1_000)
            }
            val nested = (subs / "nested").also {
                it.mkdirs()
                setLastModified(it, 1_000)
            }
            now += CACHE_KEEP_MILLIS + 1
            val newFile = (subs / "new.vtt").also {
                it.writeText("x")
                setLastModified(it, now)
            }
            l.sourceCalls.write(CacheEntry.channelHeader("s", "new"), Creator("new", "N", "u"))
            pruneCaches(l.db.channelCache(), l.db.textVariants(), l.cacheDir, l.ioDispatcher, l.clock())
            assertNull(l.db.channelCache().get("s", "old", "creator"))
            assertNotNull(l.db.channelCache().get("s", "new", "creator"))
            assertFalse(oldFile.exists())
            assertTrue(newFile.exists())
            assertTrue(nested.isDirectory())
        } finally {
            dir.deleteTree()
        }
    }

    @Test fun pruneDropsTextVariantsPastTheKeepTime() = runBlocking<Unit> {
        var now = CACHE_KEEP_MILLIS * 2
        val l = testGraph(clock = { now })
        l.db.textVariants().upsert(TextVariant("s", "old", "en", "Old", null, 1_000))
        now += CACHE_KEEP_MILLIS + 1
        l.db.textVariants().upsert(TextVariant("s", "new", "en", "New", null, now))
        pruneCaches(l.db.channelCache(), l.db.textVariants(), l.cacheDir, l.ioDispatcher, l.clock())
        assertNull(l.db.textVariants().get("s", TextVariantKind.ITEM, "old", "en"))
        assertNotNull(l.db.textVariants().get("s", TextVariantKind.ITEM, "new", "en"))
    }

    @Test fun lruMapKeepsTheEntriesUsedLast() {
        val m = lruMap<String, Int>(2)
        m["a"] = 1
        m["b"] = 2
        val _ = m["a"]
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

    @Test fun aRowOfAnOlderJsonShapeIsAbsent() = runBlocking<Unit> {
        val l = testGraph()
        l.db.channelCache().put(ChannelCacheEntry("src", "c1", "creator", "[1]", 0))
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
