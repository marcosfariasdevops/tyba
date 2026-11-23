package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EpisodeRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Season
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import kotlinx.coroutines.runBlocking
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TrackingTest {
    private val utc = ZoneOffset.UTC
    // why: the automatic rules date by the system zone, and the test clock sits at 1_000_000 ms
    private val today = java.time.Instant.ofEpochMilli(1_000_000).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
    private val series = Series("s1", "Show", "https://e/s1", ongoing = false, seasons = listOf(Season("a", "S1", 1, 2), Season("b", "S2", 2, 1)))

    private fun ep(n: Int, season: String = if (n <= 2) "a" else "b", number: Int = if (n <= 2) n else n - 2) =
        PlayItem("x", "e$n", ContentType.VIDEO, "E$n", "u", episode = EpisodeRef("s1", "Show", season, if (season == "a") 1 else 2, number.toDouble()))

    private suspend fun lib(cached: Series? = series) = testLibrary().also { l -> cached?.let { l.write(CacheEntry.series("x", "s1"), it) } }

    private suspend fun Library.finish(n: Int) = recordProgress(ep(n), 100_000, 100_000, live = false)
    private suspend fun Library.row() = db.tracked().get("x", "s1")

    @Test fun finishingAnEpisodeTracksTheSeriesAsInProgress() = runBlocking {
        val l = lib()
        l.finish(1)
        val r = l.row()!!
        assertEquals(TrackStatus.CURRENT, r.status)
        assertEquals(1, r.progress)
        assertEquals(3, r.total)
        assertEquals("Show", r.title)
        assertEquals(today, r.startedOn)
    }

    @Test fun watchingWithoutFinishingTracksNothing() = runBlocking {
        val l = lib()
        l.recordProgress(ep(1), 30_000, 100_000, live = false)
        assertNull(l.row())
    }

    @Test fun theSettingTurnsAutomaticTrackingOff() = runBlocking {
        val l = lib()
        l.set(TrackSeriesPref, false)
        l.finish(1)
        assertNull(l.row())
    }

    @Test fun finishingEveryEntryOfAnEndedSeriesCompletesIt() = runBlocking {
        val l = lib()
        (1..3).forEach { l.finish(it) }
        val r = l.row()!!
        assertEquals(TrackStatus.COMPLETED, r.status)
        assertEquals(3, r.progress)
        assertEquals(today, r.finishedOn)
    }

    @Test fun anOngoingSeriesStaysInProgressWhenCaughtUp() = runBlocking {
        val l = lib(series.copy(ongoing = true))
        (1..3).forEach { l.finish(it) }
        assertEquals(TrackStatus.CURRENT, l.row()!!.status)
    }

    @Test fun plannedAndDroppedMoveToInProgressOnAFinishedEpisode() = runBlocking {
        for (from in listOf(TrackStatus.PLANNED, TrackStatus.DROPPED, TrackStatus.PAUSED)) {
            val l = lib()
            l.saveTracked(l.newTracked("x", series).copy(status = from))
            l.finish(1)
            assertEquals(TrackStatus.CURRENT, l.row()!!.status, "from $from")
        }
    }

    @Test fun rewatchingCompletesOnTheLastEpisodeAndCountsTheRewatch() = runBlocking {
        val l = lib()
        (1..3).forEach { l.finish(it) }
        l.setTrackStatus("x", "s1", TrackStatus.REPEATING, utc)
        l.markWatched(ep(1).copy(itemId = "e1b"))
        assertEquals(TrackStatus.REPEATING, l.row()!!.status)
        l.markUnwatched("x", "e3")
        l.finish(3)
        val r = l.row()!!
        assertEquals(TrackStatus.COMPLETED, r.status)
        assertEquals(1, r.repeats)
    }

    @Test fun markingUnwatchedRecountsProgressAndKeepsTheStatus() = runBlocking {
        val l = lib()
        l.finish(1)
        l.finish(2)
        l.markUnwatched("x", "e2")
        val r = l.row()!!
        assertEquals(1, r.progress)
        assertEquals(TrackStatus.CURRENT, r.status)
    }

    @Test fun completedByHandSetsTheFinishDateOnce() {
        val r = TrackedWork("x", "s1", ContentType.VIDEO, "Show", addedAtMillis = 0, updatedAtMillis = 0)
        val done = r.withStatus(TrackStatus.COMPLETED, "2026-01-02")
        assertEquals("2026-01-02", done.finishedOn)
        assertEquals("2026-01-02", done.startedOn)
        assertEquals("2026-01-02", done.withStatus(TrackStatus.COMPLETED, "2026-05-05").finishedOn)
    }

    @Test fun firstRunSeedsFromHistoryAndFollowedSeries() = runBlocking {
        val l = lib()
        l.set(TrackSeriesPref, false)
        (1..3).forEach { l.finish(it) }
        l.db.subscriptions().insertIgnore(listOf(Subscription("x", "s2", "Other", kind = SubscriptionKind.SERIES)))
        l.set(TrackSeriesPref, true)
        l.seedTrackingOnce(utc)
        assertEquals(TrackStatus.COMPLETED, l.row()!!.status)
        assertEquals(TrackStatus.PLANNED, l.db.tracked().get("x", "s2")!!.status)
        l.untrack("x", "s2")
        l.seedTrackingOnce(utc)
        assertNull(l.db.tracked().get("x", "s2"))
    }

    @Test fun scoresShowInEachScale() {
        assertEquals("8", ScoreScale.POINT_10.format(75))
        assertEquals("7.5", ScoreScale.POINT_10_DECIMAL.format(75))
        assertEquals("7", ScoreScale.POINT_10_DECIMAL.format(70))
        assertEquals("4", ScoreScale.STARS_5.format(75))
        assertEquals("2", ScoreScale.FACES_3.format(60))
        assertEquals(80, ScoreScale.STARS_5.snap(75))
    }

    @Test fun statsCountStatusesScoresAndYears() {
        fun w(id: String, s: TrackStatus, score: Int? = null, done: String? = null, p: Int = 0) =
            TrackedWork("x", id, ContentType.VIDEO, id, status = s, score = score, finishedOn = done, progress = p, addedAtMillis = 0, updatedAtMillis = 0)
        val st = trackingStats(listOf(
            w("a", TrackStatus.COMPLETED, 80, "2025-03-01", 12), w("b", TrackStatus.COMPLETED, 61, "2026-01-01", 10),
            w("c", TrackStatus.CURRENT, p = 3), w("d", TrackStatus.PLANNED),
        ))
        assertEquals(2, st.byStatus[TrackStatus.COMPLETED])
        assertEquals(25, st.entries)
        assertEquals(70.5, st.meanScore)
        assertEquals(mapOf(80 to 1, 70 to 1), st.scores)
        assertEquals(mapOf(2025 to 1, 2026 to 1), st.completedByYear)
    }

    @Test fun backupCarriesTrackedWorks() = runBlocking {
        val l = lib()
        l.saveTracked(l.newTracked("x", series).copy(status = TrackStatus.PAUSED, score = 70, notes = "n", startedOn = "2026-01-01"))
        val wire = l.db.tracked().list().map { it.toWire() }
        assertEquals(l.db.tracked().list(), wire.map { it.toEntity() })
    }
}
