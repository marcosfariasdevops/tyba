package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.titlesSeenLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.titlesStaleBeforePref
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TitlesReloadTest {
    @Test fun theFirstLookOnlyRecordsTheLanguage() = runBlocking<Unit> {
        val l = testGraph(now = 2_000)
        l.titles.noteLanguage("x.ext", "en")
        assertEquals("en", l.prefs.prefValue(titlesSeenLanguagePref("x.ext")))
        assertEquals(0L, l.prefs.prefValue(titlesStaleBeforePref("x.ext")))
    }

    @Test fun anUpgradeFromAValueWithoutTheReadListReloadsNothing() = runBlocking<Unit> {
        var now = 1_000L
        val l = testGraph(clock = { now })
        l.prefs.set(titlesSeenLanguagePref("x.ext"), "en")
        now = 2_000
        l.titles.noteLanguage("x.ext", "en|en")
        assertEquals("en|en", l.prefs.prefValue(titlesSeenLanguagePref("x.ext")))
        assertEquals(0L, l.prefs.prefValue(titlesStaleBeforePref("x.ext")))
    }

    @Test fun aChangeMarksThatSourcesCacheStaleAndTellsTheScreens() = runBlocking<Unit> {
        var now = 1_000L
        val l = testGraph(clock = { now })
        l.sourceCalls.write(CacheEntry.exploreSections("x.ext#films"), listOf(FeedSection("a", "A")))
        l.sourceCalls.write(CacheEntry.exploreSections("y.ext"), listOf(FeedSection("b", "B")))
        l.titles.noteLanguage("x.ext", "en")
        now = 2_000
        val told = async(start = CoroutineStart.UNDISPATCHED) { l.titles.changed.first() }
        l.titles.noteLanguage("x.ext", "pt-BR")
        assertEquals("x.ext", told.await())
        assertEquals(2_000L, l.prefs.prefValue(titlesStaleBeforePref("x.ext")))
        assertFalse(assertNotNull(l.sourceCalls.read(CacheEntry.exploreSections("x.ext#films"))).fresh)
        assertTrue(assertNotNull(l.sourceCalls.read(CacheEntry.exploreSections("y.ext"))).fresh)
        l.sourceCalls.write(CacheEntry.exploreSections("x.ext#films"), listOf(FeedSection("a", "A")))
        assertTrue(assertNotNull(l.sourceCalls.read(CacheEntry.exploreSections("x.ext#films"))).fresh)
    }

    @Test fun aChangeReloadsTheSourcesWorksFetchedBeforeIt() = runBlocking<Unit> {
        var now = 1_000L
        val l = testGraph(clock = { now })
        val dao = l.db.subscriptions()
        dao.insertIgnore(
            listOf(
                Subscription("x.ext", "old", "Old", lastRefreshMillis = 500),
                Subscription("x.ext", "never", "Never"),
                Subscription("y.ext", "other", "Other", lastRefreshMillis = 500),
            ),
        )
        l.titles.noteLanguage("x.ext", "en")
        now = 2_000
        l.titles.noteLanguage("x.ext", "ja")
        // why: the extension is not installed, so the reload ends as a refresh that failed, stamped now
        withTimeout(10_000) { while (dao.get("x.ext", "old")?.lastRefreshMillis != 2_000L) delay(20) }
        assertEquals(2_000L, dao.get("x.ext", "old")?.lastRefreshMillis)
        assertEquals(null, dao.get("x.ext", "never")?.lastRefreshMillis)
        assertEquals(500L, dao.get("y.ext", "other")?.lastRefreshMillis)
    }

    @Test fun aKeptListChangeOrAReorderCountsAsAChange() = runBlocking<Unit> {
        var now = 1_000L
        val l = testGraph(clock = { now })
        l.titles.noteLanguage("x.ext", "en|pt-BR,ja")
        now = 2_000
        l.titles.noteLanguage("x.ext", "en|ja,pt-BR")
        assertEquals("en|ja,pt-BR", l.prefs.prefValue(titlesSeenLanguagePref("x.ext")))
        assertEquals(2_000L, l.prefs.prefValue(titlesStaleBeforePref("x.ext")))
        now = 3_000
        l.titles.noteLanguage("x.ext", "en|ja,pt-BR")
        assertEquals(2_000L, l.prefs.prefValue(titlesStaleBeforePref("x.ext")))
        l.titles.noteLanguage("x.ext", "en|ja,pt-BR,en")
        assertEquals(3_000L, l.prefs.prefValue(titlesStaleBeforePref("x.ext")))
    }

    @Test fun theOldSeenValueWithoutTheKeptListMarksOneReloadOnUpgrade() = runBlocking<Unit> {
        var now = 1_000L
        val l = testGraph(clock = { now })
        l.prefs.set(titlesSeenLanguagePref("x.ext"), "en")
        now = 2_000
        l.titles.noteLanguage("x.ext", "en|pt-BR")
        assertEquals(2_000L, l.prefs.prefValue(titlesStaleBeforePref("x.ext")))
    }

    @Test fun aWorkRefreshedSinceTheChangeIsNotAskedAgain() = runBlocking<Unit> {
        val l = testGraph(now = 3_000)
        l.db.subscriptions().insertIgnore(listOf(Subscription("x.ext", "a", "A", lastRefreshMillis = 2_500)))
        l.prefs.set(titlesStaleBeforePref("x.ext"), 2_000)
        l.titles.reload(SubKey("x.ext", "a"))
        assertEquals(2_500L, l.db.subscriptions().get("x.ext", "a")?.lastRefreshMillis)
    }
}
