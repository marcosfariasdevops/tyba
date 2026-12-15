package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class TrackerEntryTest {
    private fun work(
        status: TrackStatus = TrackStatus.CURRENT,
        score: Int? = null,
        progress: Int = 3,
        startedOn: String? = null,
        finishedOn: String? = null,
    ) = TrackedWork(
        source = "s", seriesId = "1", type = ContentType.VIDEO, title = "T", status = status, score = score,
        progress = progress, repeats = 2, startedOn = startedOn, finishedOn = finishedOn, addedAtMillis = 0, updatedAtMillis = 0,
    )

    private fun record(score: Double = 0.0, read: Double = 0.0, started: String? = null, finished: String? = null) = TrackerRecord(
        source = "s", seriesId = "1", service = "mal", remoteId = "9", libraryId = null, title = "T", url = "", status = 1,
        score = score, chaptersRead = read, totalChapters = 0, startedOn = started, finishedOn = finished, updatedAtMillis = 0,
    )

    @Test fun everyStatusMaps() {
        val ani = listOf("CURRENT", "PLANNING", "COMPLETED", "PAUSED", "DROPPED", "REPEATING")
        assertEquals(ani, TrackStatus.entries.map { aniListStatus(it) })
        val mal = listOf("watching", "plan_to_watch", "completed", "on_hold", "dropped", "watching")
        assertEquals(mal, TrackStatus.entries.map { malStatus(it, comic = false) })
        val malComic = listOf("reading", "plan_to_read", "completed", "on_hold", "dropped", "reading")
        assertEquals(malComic, TrackStatus.entries.map { malStatus(it, comic = true) })
    }

    @Test fun recordScoreFillsMissingScoreOnTenScale() {
        assertEquals(80, trackerEntry(work(), record(score = 8.0)).score)
    }

    @Test fun recordScoreOnHundredScaleStays() {
        assertEquals(85, trackerEntry(work(), record(score = 85.0)).score)
    }

    @Test fun zeroRecordScoreIsNone() {
        assertEquals(null, trackerEntry(work(), record(score = 0.0)).score)
    }

    @Test fun ownScoreWins() {
        assertEquals(60, trackerEntry(work(score = 60), record(score = 8.0)).score)
    }

    @Test fun progressNeverDropsBelowRecord() {
        assertEquals(7, trackerEntry(work(progress = 3), record(read = 7.0)).progress)
        assertEquals(3, trackerEntry(work(progress = 3), record(read = 1.0)).progress)
        assertEquals(3, trackerEntry(work(progress = 3), null).progress)
    }

    @Test fun datesFallBackToRecord() {
        val e = trackerEntry(work(), record(started = "2024-01-02", finished = "2024-02-03"))
        assertEquals("2024-01-02", e.startedOn)
        assertEquals("2024-02-03", e.finishedOn)
        val own = trackerEntry(work(startedOn = "2023-05-06"), record(started = "2024-01-02"))
        assertEquals("2023-05-06", own.startedOn)
    }

    @Test fun fingerprintTracksEveryField() {
        val base = TrackerEntry(TrackStatus.CURRENT, 50, 3, 1, "2024-01-01", null)
        assertEquals(base.fingerprint(), base.copy().fingerprint())
        val changed = listOf(
            base.copy(status = TrackStatus.DROPPED),
            base.copy(score = 60),
            base.copy(progress = 4),
            base.copy(repeats = 2),
            base.copy(startedOn = "2024-01-02"),
            base.copy(finishedOn = "2024-03-01"),
        )
        changed.forEach { assertNotEquals(base.fingerprint(), it.fingerprint()) }
    }
}
