package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.WATCH_MIN_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.WatchMeter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.watchStats
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WatchSessionsTest {
    private val day = 24 * 60 * 60 * 1000L
    private fun item(id: String, creator: String? = "c1", name: String? = "One") = PlayItem("rss", id, ContentType.VIDEO, "T$id", "http://$id", creator, name)
    private fun session(id: String, creator: String?, start: Long, watched: Long, name: String? = creator) = WatchSession("rss", id, ContentType.VIDEO, "T$id", creator, name, start, start + watched, watched)

    @Test fun meterCountsOnlyAdvancingTimeAndCapsGaps() {
        val m = WatchMeter(maxStepMillis = 5_000)
        m.tick(0, true)
        m.tick(1_000, true)
        m.tick(2_000, false)
        m.tick(60_000, false)
        m.tick(61_000, true)
        m.tick(62_000, true)
        m.tick(162_000, true)
        assertEquals(1_000 + 1_000 + 1_000 + 5_000, m.watchedMillis)
        m.reset()
        m.tick(200_000, true)
        assertEquals(0, m.watchedMillis)
    }

    @Test fun statsRankChannelsAndSplitDays() {
        val s = watchStats(
            listOf(
                session("a", "c1", 0, 60_000),
                session("a", "c1", day, 30_000),
                session("b", "c2", day + 1, 120_000),
                session("c", null, day + 2, 15_000),
            ),
            TimeZone.UTC,
        )
        assertEquals(225_000, s.watchedMillis)
        assertEquals(3, s.items)
        assertEquals(listOf("c2", "c1", null), s.channels.map { it.creatorId })
        assertEquals(1, s.channels[1].items)
        assertEquals(90_000, s.channels[1].watchedMillis)
        assertEquals(listOf(LocalDate(1970, 1, 1) to 60_000L, LocalDate(1970, 1, 2) to 165_000L), s.days)
    }

    @Test fun recordSkipsShortAndPausedAndFollowsHistory() = runTest {
        var now = 10 * day
        val lib = testGraph(clock = { now })
        lib.history.recordWatch(item("short"), now, WATCH_MIN_MILLIS - 1)
        lib.history.recordWatch(item("a"), now, 20_000)
        lib.history.recordWatch(item("a"), now, 40_000)
        lib.history.recordWatch(item("old"), 0, 50_000)
        lib.prefs.set(HistoryPausedPref, true)
        lib.history.recordWatch(item("b"), now, 50_000)
        lib.prefs.set(HistoryPausedPref, false)
        assertEquals(listOf("a" to 40_000L, "old" to 50_000L), lib.db.watchSessions().list().map { it.itemId to it.watchedMillis }.sortedBy { it.first })
        assertEquals(40_000, lib.history.watchStats(StatsPeriod.WEEK).first().watchedMillis)
        assertEquals(90_000, lib.history.watchStats(StatsPeriod.ALL).first().watchedMillis)
        lib.history.remove("rss", "a")
        assertEquals(listOf("old"), lib.db.watchSessions().list().map { it.itemId })
        lib.history.clear()
        assertTrue(lib.db.watchSessions().list().isEmpty())
    }
}
