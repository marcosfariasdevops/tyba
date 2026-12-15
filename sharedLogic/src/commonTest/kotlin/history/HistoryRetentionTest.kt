package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Retention
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.effectiveRetention
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.historyKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.historyRecordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.retentionCutoff
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class HistoryRetentionTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 1_000 * day

    private fun row(source: String, id: String, daysAgo: Int) = HistoryEntry(source, id, ContentType.VIDEO, id, "u", lastWatchedAtMillis = now - daysAgo * day, finished = true)

    @Test fun aSourceRuleBeatsTheGlobalOne() {
        assertEquals(Retention.DAYS_7, effectiveRetention(Retention.FOREVER, Retention.DAYS_7))
        assertEquals(Retention.FOREVER, effectiveRetention(Retention.FOREVER, null))
        assertEquals(Retention.FOREVER, effectiveRetention(Retention.DAYS_30, Retention.FOREVER))
        assertEquals(Retention.DAYS_90, effectiveRetention(Retention.DAYS_90, null))
    }

    @Test fun cutoffIsRetentionBeforeNow() {
        assertNull(retentionCutoff(Retention.FOREVER, now))
        assertEquals(now - 7 * day, retentionCutoff(Retention.DAYS_7, now))
        assertEquals(now - 365 * day, retentionCutoff(Retention.YEAR, now))
    }

    @Test fun foreverDeletesNothing() = runTest {
        val lib = testGraph(now = now)
        lib.db.history().insertAll(listOf(row("a", "old", 4000)))
        assertEquals(0, lib.history.prune(lib.clock()))
        assertNotNull(lib.db.history().get("a", "old"))
    }

    @Test fun pruneDeletesOnlyRowsOlderThanTheEffectiveRetention() = runTest {
        val lib = testGraph(now = now)
        lib.db.history().insertAll(listOf(row("a", "fresh", 5), row("a", "stale", 31), row("b", "stale", 31), row("b", "old", 100), row("c", "old", 400)))
        lib.db.partProgress().upsert(PartProgress("a", "stale", "p1", 5, 10, false, 1))
        lib.db.partProgress().upsert(PartProgress("a", "fresh", "p1", 5, 10, false, 1))
        lib.db.watchSessions().insertAll(listOf(WatchSession("a", "stale", ContentType.VIDEO, "t", "c", "n", startedAtMillis = 1, endedAtMillis = 2, watchedMillis = 30_000)))
        lib.prefs.set(HistoryKeepPref, Retention.DAYS_30)
        lib.prefs.set(historyKeepPref("b"), Retention.DAYS_90)
        lib.prefs.set(historyKeepPref("c"), Retention.FOREVER)

        assertEquals(2, lib.history.prune(lib.clock()))

        assertEquals(setOf("a/fresh", "b/stale", "c/old"), lib.db.history().list().map { "${it.source}/${it.itemId}" }.toSet())
        assertNull(lib.db.partProgress().get("a", "stale", "p1"))
        assertNotNull(lib.db.partProgress().get("a", "fresh", "p1"))
        assertEquals(1, lib.db.watchSessions().list().size)
    }

    @Test fun recordOffStopsNewRowsForThatSourceOnly() = runTest {
        val lib = testGraph(now = now)
        lib.prefs.set(historyRecordPref("a"), false)
        lib.history.recordProgress(PlayItem("a", "v", ContentType.VIDEO, "V", "u"), 50_000, 100_000, live = false)
        lib.history.recordProgress(PlayItem("b", "v", ContentType.VIDEO, "V", "u"), 50_000, 100_000, live = false)
        lib.history.recordWatch(PlayItem("a", "v", ContentType.VIDEO, "V", "u"), 1, 60_000)
        assertNull(lib.db.history().get("a", "v"))
        assertNotNull(lib.db.history().get("b", "v"))
        assertEquals(0, lib.db.watchSessions().list().count { it.source == "a" })
        lib.history.markWatched(PlayItem("a", "w", ContentType.VIDEO, "W", "u", durationSeconds = 10))
        assertNotNull(lib.db.history().get("a", "w"))
    }

    @Test fun clearingASourceLeavesTheOthers() = runTest {
        val lib = testGraph(now = now)
        lib.db.history().insertAll(listOf(row("a", "x", 1), row("b", "y", 1)))
        lib.db.partProgress().upsert(PartProgress("a", "x", "p", 1, 2, false, 1))
        lib.history.clear("a")
        assertEquals(listOf("b/y"), lib.db.history().list().map { "${it.source}/${it.itemId}" })
        assertNull(lib.db.partProgress().get("a", "x", "p"))
    }
}
