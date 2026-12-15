package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.collapseRuns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupByDay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Runs of chapters in History (#252). */
class HistoryRunsTest {
    private fun ch(series: String, n: Int, source: String = "s", at: Long = 1000L - n, type: ContentType = ContentType.COMIC, ref: Boolean = true) = HistoryEntry(
        source,
        "$series-$n",
        type,
        "$series $n",
        "u",
        lastWatchedAtMillis = at,
        entry = if (ref) EntryRef(series, series, null, 1, n.toDouble()) else null,
    )

    @Test fun adjacentChaptersOfOneComicAreOneRun() {
        val rows = collapseRuns(listOf(ch("a", 3), ch("a", 2), ch("a", 1)))
        val run = assertIs<HistoryRow.Run>(rows.single())
        assertEquals(3, run.entries.size)
        assertEquals("a-3", run.latest.itemId)
    }

    @Test fun aLoneChapterStaysSingle() {
        assertIs<HistoryRow.Single>(collapseRuns(listOf(ch("a", 1))).single())
    }

    @Test fun interleavedSeriesSplitRuns() {
        assertEquals(3, collapseRuns(listOf(ch("a", 1), ch("b", 1), ch("a", 2))).count { it is HistoryRow.Single })
        val rows = collapseRuns(listOf(ch("a", 1), ch("a", 2), ch("b", 1), ch("b", 2)))
        assertEquals(2, rows.size)
        assertEquals(true, rows.all { it is HistoryRow.Run })
    }

    @Test fun otherSourcesSplitRuns() {
        val rows = collapseRuns(listOf(ch("a", 2, source = "s1"), ch("a", 1, source = "s2")))
        assertEquals(2, rows.size)
        assertEquals(true, rows.all { it is HistoryRow.Single })
    }

    @Test fun nonComicRowsAreUntouched() {
        val v1 = ch("a", 1, type = ContentType.VIDEO)
        val v2 = ch("a", 2, type = ContentType.VIDEO)
        assertEquals(true, collapseRuns(listOf(v1, v2)).all { it is HistoryRow.Single })
        val rows = collapseRuns(listOf(ch("a", 3), ch("a", 2, type = ContentType.VIDEO), ch("a", 1)))
        assertEquals(3, rows.size)
        assertEquals(true, rows.all { it is HistoryRow.Single })
    }

    @Test fun runsAcrossDaysStaySplit() {
        val day = 86_400_000L
        val base = LocalDate(2026, 5, 10).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() + 3_600_000
        val entries = listOf(ch("a", 4, at = base + day + 2), ch("a", 3, at = base + day + 1), ch("a", 2, at = base + 2), ch("a", 1, at = base + 1))
        val perDay = groupByDay(entries, LocalDate(2026, 6, 1), TimeZone.UTC) { it.lastWatchedAtMillis }
            .map { (_, rows) -> collapseRuns(rows) }
        assertEquals(2, perDay.size)
        assertEquals(true, perDay.all { it.single() is HistoryRow.Run })
    }

    @Test fun aComicRowWithoutEntryIsSingle() {
        assertEquals(true, collapseRuns(listOf(ch("a", 2, ref = false), ch("a", 1, ref = false))).all { it is HistoryRow.Single })
    }
}
