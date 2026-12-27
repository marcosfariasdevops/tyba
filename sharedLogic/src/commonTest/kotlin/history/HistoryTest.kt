package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.row
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.today
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HistoryTest {
    private fun item(id: String = "a", title: String = "Title", type: ContentType = ContentType.VIDEO) = PlayItem("rss", id, type, title, "http://$id", "c", "Chan")

    private fun entry(pos: Long, dur: Long?, finished: Boolean = false) = HistoryEntry("rss", "a", ContentType.VIDEO, "t", "u", positionMillis = pos, durationMillis = dur, lastWatchedAtMillis = 0, finished = finished)

    @Test fun resumeBoundaries() {
        assertEquals(0, resumePositionOf(null))
        assertEquals(0, resumePositionOf(entry(10_000, 600_000)))
        assertEquals(10_001, resumePositionOf(entry(10_001, 600_000)))
        assertEquals(0, resumePositionOf(entry(570_000, 600_000, finished = true)))
        assertEquals(0, resumePositionOf(entry(540_000, 600_000)))
        assertEquals(539_999, resumePositionOf(entry(539_999, 600_000)))
        assertEquals(0, resumePositionOf(entry(60_000, 299_999)))
        assertEquals(60_000, resumePositionOf(entry(60_000, 300_000)))
        assertEquals(50_000, resumePositionOf(entry(50_000, null)))
        assertTrue(Progress.reached(ContentType.VIDEO, 95_000, 100_000))
        assertFalse(Progress.reached(ContentType.VIDEO, 94_999, 100_000))
        assertFalse(Progress.reached(ContentType.VIDEO, 5, null))
        assertFalse(Progress.reached(ContentType.VIDEO, 5, 0))
    }

    @Test fun recordAndResume() = runTest {
        val lib = testGraph(now = 5)
        lib.history.recordProgress(item(), 50_000, 600_000, live = false)
        assertEquals(50_000, lib.history.resumePosition(item()))
        lib.history.recordProgress(item(), 576_000, 600_000, live = false)
        assertTrue(lib.db.history().get("rss", "a")!!.finished)
        assertEquals(0, lib.history.resumePosition(item()))
        lib.history.recordProgress(item(), 1_000, 100_000, live = false)
        assertFalse(lib.db.history().get("rss", "a")!!.finished)
    }

    @Test fun theSearchFindsTheTitleTheSeriesAndTheCreatorWithoutAccents() = runTest {
        val lib = testGraph()
        lib.db.history().upsert(HistoryEntry("s", "a", ContentType.VIDEO, "Café culture", "u", creatorName = "Ana Björk", lastWatchedAtMillis = 1))
        lib.db.history().upsert(HistoryEntry("s", "b", ContentType.COMIC, "Chapter 3", "u", lastWatchedAtMillis = 2, entry = EntryRef("x", "Pokémon", null, 1, 3.0)))
        suspend fun found(query: String) = lib.history.entries(query).first().map { it.itemId }
        assertEquals(listOf("a"), found("CAFE cult"))
        assertEquals(listOf("a"), found("bjork"))
        assertEquals(listOf("b"), found("pokemon 3"))
        assertEquals(emptyList(), found("pokemon cafe"))
    }

    @Test fun pausedRecordsNothing() = runTest {
        val lib = testGraph()
        lib.history.recordProgress(item(), 50_000, 100_000, live = false)
        lib.prefs.set(HistoryPausedPref, true)
        assertTrue(lib.prefs.pref(HistoryPausedPref).first())
        lib.history.recordProgress(item(), 70_000, 100_000, live = false)
        lib.history.recordProgress(item("b"), 70_000, 100_000, live = false)
        assertEquals(50_000, lib.db.history().get("rss", "a")!!.positionMillis)
        assertEquals(1, lib.db.history().list().size)
        lib.prefs.set(HistoryPausedPref, false)
        assertFalse(lib.prefs.pref(HistoryPausedPref).first())
    }

    @Test fun liveKeepsNoPosition() = runTest {
        val lib = testGraph()
        val live = item("l", type = ContentType.LIVE)
        lib.history.recordProgress(live, 50_000, 100_000, live = true)
        val row = lib.db.history().get("rss", "l")!!
        assertEquals(0, row.positionMillis)
        assertFalse(row.finished)
        assertEquals(0, lib.history.resumePosition(live))
    }

    @Test fun reRecordUpdatesDisplayFields() = runTest {
        val lib2 = testGraph(now = 2)
        lib2.history.recordProgress(item(title = "Old"), 20_000, 100_000, live = false)
        assertEquals(2, lib2.db.history().get("rss", "a")!!.lastWatchedAtMillis)
        lib2.history.recordProgress(item(title = "New"), 30_000, 100_000, live = false)
        assertEquals("New", lib2.db.history().get("rss", "a")!!.title)
        assertEquals(1, lib2.db.history().list().size)
    }

    @Test fun searchIsCaseInsensitive() = runTest {
        val lib = testGraph()
        lib.history.recordProgress(item("a", "Kotlin Tips"), 0, null, live = false)
        lib.history.recordProgress(item("b", "Other"), 0, null, live = false)
        assertEquals(listOf("a"), lib.history.entries("kOtLiN").first().map { it.itemId })
        assertEquals(2, lib.history.entries("  ").first().size)
    }

    @Test fun groupsByDay() {
        val utc = TimeZone.UTC
        val today = LocalDate(2026, 11, 17)
        fun at(d: LocalDate, id: String) = HistoryEntry("rss", id, ContentType.VIDEO, id, "u", lastWatchedAtMillis = LocalDateTime(d.year, d.month, d.day, 12, 0).toInstant(utc).toEpochMilliseconds())
        val groups = groupByDay(listOf(at(today, "1"), at(today, "2"), at(today.minus(1, DateTimeUnit.DAY), "3"), at(today.minus(3, DateTimeUnit.DAY), "4")), today, utc) { it.lastWatchedAtMillis }
        assertEquals(listOf(HistoryDay.Today, HistoryDay.Yesterday, HistoryDay.On(today.minus(3, DateTimeUnit.DAY))), groups.map { it.first })
        assertEquals(listOf("1", "2"), groups[0].second.map { it.itemId })
    }

    @Test fun watchedRemoveClear() = runTest {
        val lib = testGraph()
        lib.history.recordProgress(item("a"), 0, null, live = false)
        lib.history.recordProgress(item("b"), 0, null, live = false)
        assertEquals(setOf("rss/a", "rss/b"), lib.history.watched().first().keys)
        lib.history.remove("rss", "a")
        assertEquals(setOf("rss/b"), lib.history.watched().first().keys)
        lib.history.clear()
        assertTrue(lib.history.watched().first().isEmpty())
    }

    @Test fun aPartUnderTheResumeThresholdStartsOver() = runTest {
        val lib = testGraph()
        lib.history.recordPartProgress(item(), PartRef("p1", 1, 3, "parts"), 5_000, 600_000)
        assertEquals(0, lib.history.resumePartPosition(item(), "p1"))
    }

    @Test fun partProgress() = runTest {
        val lib = testGraph()
        val ids = listOf("p1", "p2", "p3")
        lib.history.recordPartProgress(item(), PartRef("p2", 2, 3, "parts"), 50_000, 600_000)
        val row = lib.db.history().get("rss", "a")!!
        assertEquals(listOf("p2", 2, 3, "parts"), listOf(row.partId, row.partIndex, row.partCount, row.partsKind))
        assertFalse(row.finished)
        assertEquals("p2", lib.history.resumePart(item(), ids))
        assertEquals(50_000, lib.history.resumePartPosition(item(), "p2"))
        lib.history.recordPartProgress(item(), PartRef("p2", 2, 3, "parts"), 99_000, 100_000)
        assertFalse(lib.db.history().get("rss", "a")!!.finished)
        assertEquals("p3", lib.history.resumePart(item(), ids))
        assertEquals(0, lib.history.resumePartPosition(item(), "p2"))
        assertEquals(null, lib.history.resumePart(item(), listOf("x")))
        lib.history.recordPartProgress(item(), PartRef("p3", 3, 3, "parts"), 99_000, 100_000)
        assertTrue(lib.db.history().get("rss", "a")!!.finished)
        assertEquals(setOf("p2", "p3"), lib.history.partProgress("rss", "a").keys)
        lib.history.remove("rss", "a")
        assertTrue(lib.history.partProgress("rss", "a").isEmpty())
    }

    @Test fun pausedPartRecordsNothing() = runTest {
        val lib = testGraph()
        lib.prefs.set(HistoryPausedPref, true)
        lib.history.recordPartProgress(item(), PartRef("p1", 1, 3, "parts"), 50_000, 100_000)
        assertTrue(lib.db.history().list().isEmpty())
        assertTrue(lib.db.partProgress().list().isEmpty())
    }
}
