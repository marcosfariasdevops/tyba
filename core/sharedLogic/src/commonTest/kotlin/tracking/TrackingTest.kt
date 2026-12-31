package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BTracked
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.toEntity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackingTest {
    private val utc = TimeZone.UTC

    // why: the automatic rules date by the system zone, and the test clock sits at 1_000_000 ms
    private val today = io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf(1_000_000, systemTimeZone()).toString()
    private val series = Series("s1", "Show", "https://e/s1", ongoing = false, sections = listOf(Section("a", "S1", 1, 2), Section("b", "S2", 2, 1)))

    private fun ep(n: Int, season: String = if (n <= 2) "a" else "b", number: Int = if (n <= 2) n else n - 2) = PlayItem("x", "e$n", ContentType.VIDEO, "E$n", "u", entry = EntryRef("s1", "Show", season, if (season == "a") 1 else 2, number.toDouble()))

    private suspend fun lib(cached: Series? = series) = testGraph().also { l -> cached?.let { l.sourceCalls.write(CacheEntry.series("x", "s1"), it) } }

    private suspend fun TestGraph.finish(n: Int) = history.recordProgress(ep(n), 100_000, 100_000, live = false)
    private suspend fun TestGraph.row() = db.tracked().get("x", "s1")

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
        l.history.recordProgress(ep(1), 30_000, 100_000, live = false)
        assertNull(l.row())
    }

    @Test fun theSettingTurnsAutomaticTrackingOff() = runBlocking {
        val l = lib()
        l.prefs.set(TrackSeriesPref, false)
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
            l.tracking.save(l.tracking.newWork("x", series).copy(status = from))
            l.finish(1)
            assertEquals(TrackStatus.CURRENT, l.row()!!.status, "from $from")
        }
    }

    @Test fun rewatchingCompletesOnTheLastEpisodeAndCountsTheRewatch() = runBlocking {
        val l = lib()
        (1..3).forEach { l.finish(it) }
        l.tracking.setStatus("x", "s1", TrackStatus.REPEATING, utc)
        l.history.markWatched(ep(1).copy(itemId = "e1b"))
        assertEquals(TrackStatus.REPEATING, l.row()!!.status)
        l.history.markUnwatched("x", "e3")
        l.finish(3)
        val r = l.row()!!
        assertEquals(TrackStatus.COMPLETED, r.status)
        assertEquals(1, r.repeats)
    }

    @Test fun aFractionalNumberIsNotTheLastEntry() {
        val s = Series("s1", "Show", "u", sections = listOf(Section("a", "S1", 1, 12)))
        fun ref(n: Double) = EntryRef("s1", "Show", "a", 1, n)
        assertFalse(s.isLast(ref(12.5)))
        assertTrue(s.isLast(ref(12.0)))
        assertFalse(s.isLast(ref(11.0)))
    }

    @Test fun finishedEntriesBySeriesMatchesThePerSeriesCount() = runBlocking {
        val l = testGraph()
        fun h(src: String, id: String, series: String, finished: Boolean) = HistoryEntry(src, id, ContentType.COMIC, id, "u", lastWatchedAtMillis = 1, finished = finished, entry = EntryRef(series, series, null, null, 1.0))
        l.db.history().insertAll(
            listOf(
                h("x", "a1", "A", true),
                h("x", "a2", "A", true),
                h("x", "a3", "A", false),
                h("x", "b1", "B", true),
                h("x", "c1", "C", false),
                h("y", "z1", "A", true),
            ),
        )
        l.db.pendingProgress().insertIgnore(
            listOf(
                PendingProgress("x", "A", "/p1", 1.0, "p1", finished = true, page = 0, addedAtMillis = 1),
                PendingProgress("x", "D", "/p2", 1.0, "p2", finished = true, page = 0, addedAtMillis = 1),
                PendingProgress("x", "D", "/p3", 2.0, "p3", finished = false, page = 2, addedAtMillis = 1),
                PendingProgress("y", "Q", "/p4", 1.0, "p4", finished = true, page = 0, addedAtMillis = 1),
            ),
        )
        val counts = l.db.tracked().finishedEntriesBySeries("x").associate { it.seriesId to it.n }
        assertEquals(mapOf("A" to 3, "B" to 1, "D" to 1), counts)
        for (id in listOf("A", "B", "C", "D")) assertEquals(l.db.tracked().finishedEntries("x", id), counts[id] ?: 0)
    }

    @Test fun markingUnwatchedRecountsProgressAndKeepsTheStatus() = runBlocking {
        val l = lib()
        l.finish(1)
        l.finish(2)
        l.history.markUnwatched("x", "e2")
        val r = l.row()!!
        assertEquals(1, r.progress)
        assertEquals(TrackStatus.CURRENT, r.status)
    }

    @Test fun episodesMarkedTogetherCountOnTheirWorkAtOnce() = runBlocking {
        val l = lib()
        l.history.markWatched(listOf(ep(1), ep(2)))
        assertEquals(TrackStatus.CURRENT to 2, l.row()!!.let { it.status to it.progress })
        // why: episode 1 is finished already, so only episode 3 is new
        l.history.markWatched(listOf(ep(1), ep(3)))
        assertEquals(TrackStatus.COMPLETED to 3, l.row()!!.let { it.status to it.progress })
        l.history.markUnwatched("x", listOf("e1", "e3"))
        assertEquals(1, l.row()!!.progress)
    }

    @Test fun rewatchedEpisodesMarkedTogetherCompleteWhereverTheLastOneIs() = runBlocking {
        val l = lib()
        l.tracking.save(l.tracking.newWork("x", series).copy(status = TrackStatus.REPEATING))
        l.history.markWatched(listOf(ep(3), ep(1), ep(2)))
        val r = l.row()!!
        assertEquals(TrackStatus.COMPLETED, r.status)
        assertEquals(1, r.repeats)
    }

    @Test fun markingEpisodesOfSeveralWorksCountsEach() = runBlocking {
        val l = lib()
        val other = ep(1).copy(itemId = "o1", entry = EntryRef("s2", "Other", "a", 1, 1.0))
        l.history.markWatched(listOf(ep(1), other, ep(2)))
        assertEquals(2, l.row()!!.progress)
        assertEquals(1, l.db.tracked().get("x", "s2")!!.progress)
    }

    @Test fun completedByHandSetsTheFinishDateOnce() {
        val r = TrackedWork("x", "s1", ContentType.VIDEO, "Show", addedAtMillis = 0, updatedAtMillis = 0)
        val done = r.withStatus(TrackStatus.COMPLETED, "2026-01-02")
        assertEquals("2026-01-02", done.finishedOn)
        assertEquals("2026-01-02", done.startedOn)
        assertEquals("2026-01-02", done.withStatus(TrackStatus.COMPLETED, "2026-05-05").finishedOn)
    }

    @Test fun firstRunSeedsFromHistoryAndSavesNoFollowedSeries() = runBlocking {
        val l = lib()
        l.prefs.set(TrackSeriesPref, false)
        (1..3).forEach { l.finish(it) }
        l.db.subscriptions().insertIgnore(listOf(Subscription("x", "s2", "Other", kind = SubscriptionKind.SERIES)))
        l.prefs.set(TrackSeriesPref, true)
        l.tracking.seedOnce(utc)
        assertEquals(TrackStatus.COMPLETED, l.row()!!.status)
        assertNull(l.db.tracked().get("x", "s2"), "following a series does not save it")
        l.tracking.untrack("x", "s1")
        l.tracking.seedOnce(utc)
        assertNull(l.row(), "the seeding runs once")
    }

    @Test fun followingAndUnfollowingLeaveTheLibraryAlone() = runBlocking {
        val l = lib()
        l.seriesRepository.followSeries("x", series, emptySet())
        assertNull(l.row(), "following does not save")
        l.tracking.save(l.tracking.newWork("x", series).copy(status = TrackStatus.PAUSED, score = 70))
        l.subscriptions.remove("x", "s1")
        assertEquals(TrackStatus.PAUSED to 70, l.row()?.let { it.status to it.score })
    }

    @Test fun savingFinishingAndRemovingLeaveTheFollowAlone() = runBlocking {
        val l = lib()
        l.finish(1)
        assertNotNull(l.row())
        assertNull(l.db.subscriptions().get("x", "s1"), "neither saving nor finishing an entry follows")
        l.seriesRepository.followSeries("x", series, emptySet())
        l.tracking.untrack("x", "s1")
        assertNull(l.row())
        assertTrue(l.db.subscriptions().get("x", "s1") != null, "removing a work from the library does not unfollow it")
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
        fun w(id: String, s: TrackStatus, score: Int? = null, done: String? = null, p: Int = 0) = TrackedWork("x", id, ContentType.VIDEO, id, status = s, score = score, finishedOn = done, progress = p, addedAtMillis = 0, updatedAtMillis = 0)
        val st = trackingStats(
            listOf(
                w("a", TrackStatus.COMPLETED, 80, "2025-03-01", 12),
                w("b", TrackStatus.COMPLETED, 61, "2026-01-01", 10),
                w("c", TrackStatus.CURRENT, p = 3),
                w("d", TrackStatus.PLANNED),
            ),
        )
        assertEquals(2, st.byStatus[TrackStatus.COMPLETED])
        assertEquals(25, st.entries)
        assertEquals(70.5, st.meanScore)
        assertEquals(mapOf(80 to 1, 70 to 1), st.scores)
        assertEquals(mapOf(2025 to 1, 2026 to 1), st.completedByYear)
    }

    @Test fun completedYearsAreSortedNumericAndSkipIncompleteOrInvalidWorks() {
        fun w(id: String, s: TrackStatus, done: String?) = TrackedWork("x", id, ContentType.VIDEO, id, addedAtMillis = 0, updatedAtMillis = 0, status = s, finishedOn = done)
        val st = trackingStats(
            listOf(
                w("new", TrackStatus.COMPLETED, "2026-02-01"),
                w("bad", TrackStatus.COMPLETED, "not-a-date"),
                w("repeat", TrackStatus.COMPLETED, "2025-06-01"),
                w("incomplete", TrackStatus.COMPLETED, null),
                w("current", TrackStatus.CURRENT, "2024-01-01"),
                w("older", TrackStatus.COMPLETED, "2025-12-31"),
            ),
        )
        assertEquals(listOf(2025, 2026), st.completedByYear.keys.toList())
        assertEquals(mapOf(2025 to 2, 2026 to 1), st.completedByYear)
    }

    @Test fun backupCarriesTrackedWorks() = runBlocking {
        val l = lib()
        l.tracking.save(l.tracking.newWork("x", series).copy(status = TrackStatus.PAUSED, score = 70, notes = "n", startedOn = "2026-01-01"))
        val wire = l.db.tracked().list().map { it.toWire() }
        assertEquals(l.db.tracked().list(), wire.map { it.toEntity() })
    }

    private suspend fun TestGraph.track(id: String, vararg tags: String) = tracking.save(tracking.newWork("x", series).copy(seriesId = id).withTags(tags.toList()))

    @Test fun aWorkKeepsManyTagsAndTheirNamesAreListedOnce() = runBlocking {
        val l = lib()
        l.track("s1", "Best adaptations", "Cozy", " Cozy ", "")
        l.track("s2", "Cozy")
        assertEquals(listOf("Best adaptations", "Cozy"), l.db.tracked().get("x", "s1")!!.tagList)
        assertEquals(listOf("Best adaptations", "Cozy"), trackTags(l.db.tracked().list()))
    }

    @Test fun renamingATagRenamesItOnEveryWorkAndMergesIntoAnExistingOne() = runBlocking {
        val l = lib()
        l.track("s1", "Cozy", "Best")
        l.track("s2", "Cozy")
        l.track("s3", "Other")
        l.tracking.renameTag("Cozy", "Best")
        assertEquals(listOf("Best"), l.db.tracked().get("x", "s1")!!.tagList)
        assertEquals(listOf("Best"), l.db.tracked().get("x", "s2")!!.tagList)
        assertEquals(listOf("Other"), l.db.tracked().get("x", "s3")!!.tagList)
    }

    @Test fun deletingATagTakesItOffEveryWorkAndMarksThemUpdated() = runBlocking {
        var now = 1_000L
        val l = testGraph(clock = { now }).also { it.sourceCalls.write(CacheEntry.series("x", "s1"), series) }
        l.track("s1", "Cozy", "Best")
        l.track("s2", "Other")
        now = 2_000
        l.tracking.deleteTag("Cozy")
        assertEquals(listOf("Best"), l.db.tracked().get("x", "s1")!!.tagList)
        assertEquals(2_000, l.db.tracked().get("x", "s1")!!.updatedAtMillis)
        assertEquals(1_000, l.db.tracked().get("x", "s2")!!.updatedAtMillis)
    }

    @Test fun untrackingAWorkDropsItsTags() = runBlocking {
        val l = lib()
        l.track("s1", "Cozy")
        l.tracking.untrack("x", "s1")
        assertEquals(emptyList(), trackTags(l.db.tracked().list()))
    }

    @Test fun backupCarriesTagsAndAnOlderBackupReadsNone() = runBlocking {
        val l = lib()
        l.track("s1", "Cozy", "Best")
        val dst = testGraph()
        dst.backup.restore(l.backup.export())
        assertEquals(listOf("Cozy", "Best"), dst.db.tracked().get("x", "s1")!!.tagList)
        val old = kotlinx.serialization.json.Json.decodeFromString<BTracked>("""{"source":"x","seriesId":"s1","type":"VIDEO","title":"T","status":"PLANNED","addedAtMillis":1,"updatedAtMillis":1}""")
        assertEquals(emptyList(), old.toEntity().tagList)
    }
}
