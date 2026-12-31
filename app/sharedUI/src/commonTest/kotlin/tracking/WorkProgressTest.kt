package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** docs/ui.md: a saved work's card says how far the work is, and draws a bar only where that has a length. */
class WorkProgressTest {
    private fun work(status: TrackStatus, progress: Int, total: Int?) = TrackedWork("x", "a", ContentType.BOOK, "Alpha", status = status, progress = progress, total = total, addedAtMillis = 1, updatedAtMillis = 1)

    private fun opened(position: Long, finished: Boolean = false) = HistoryEntry("x", "a-1", ContentType.BOOK, "One", "https://x.test/a/1", positionMillis = position, durationMillis = 100, finished = finished, lastWatchedAtMillis = 5, entry = EntryRef("a", "a", null, null, 1.0))

    @Test fun entriesOfAKnownLengthFillTheBar() {
        val progress = work(TrackStatus.CURRENT, 3, 12).cardProgress(null)
        assertEquals(WorkProgress.Entries(3, 12), progress)
        assertEquals(0.25f, progress.fraction)
    }

    @Test fun moreEntriesThanTheSourceListsStillEndTheBar() = assertEquals(1f, work(TrackStatus.CURRENT, 14, 12).cardProgress(null).fraction)

    @Test fun aWorkStartedWithNothingFinishedHasNoBar() {
        val progress = work(TrackStatus.CURRENT, 0, 12).cardProgress(null)
        assertEquals(WorkProgress.Entries(0, 12), progress)
        assertNull(progress.fraction)
    }

    @Test fun aWorkOfUnknownLengthOnlyCounts() {
        val progress = work(TrackStatus.CURRENT, 11, null).cardProgress(null)
        assertEquals(WorkProgress.Count(11), progress)
        assertNull(progress.fraction)
    }

    @Test fun aWorkOfOneEntryTellsHowFarTheEntryIs() {
        assertEquals(WorkProgress.Part(0.42f), work(TrackStatus.CURRENT, 0, 1).cardProgress(opened(42)))
        assertEquals(WorkProgress.Part(0.42f), work(TrackStatus.REPEATING, 1, 1).cardProgress(opened(42)))
    }

    @Test fun anEntryPartWayDoesNotSpeakForAWorkOfMany() = assertEquals(WorkProgress.Entries(3, 12), work(TrackStatus.CURRENT, 3, 12).cardProgress(opened(42)))

    @Test fun aWorkReadToItsOneEntryIsFinished() {
        assertEquals(WorkProgress.Finished, work(TrackStatus.COMPLETED, 1, 1).cardProgress(null))
        assertEquals(WorkProgress.Finished, work(TrackStatus.REPEATING, 1, 1).cardProgress(opened(100, finished = true)))
    }

    @Test fun aWorkCompletedByHandIsFinished() = assertEquals(WorkProgress.Finished, work(TrackStatus.COMPLETED, 0, 12).cardProgress(null))

    @Test fun aPlannedWorkNamesItsList() {
        assertEquals(WorkProgress.None, work(TrackStatus.PLANNED, 0, 40).cardProgress(null))
        assertEquals(WorkProgress.None, work(TrackStatus.PAUSED, 0, null).cardProgress(null))
        assertEquals(WorkProgress.Entries(2, 40), work(TrackStatus.PLANNED, 2, 40).cardProgress(null))
    }

    @Test fun aWorkFinishedWhileInProgressIsTaggedFinished() {
        val work = work(TrackStatus.CURRENT, 1, 1)
        assertEquals(TrackStatus.COMPLETED, work.coverStatus(work.cardProgress(null)))
    }

    @Test fun theListAWorkIsInTagsItOtherwise() {
        val dropped = work(TrackStatus.DROPPED, 1, 1)
        assertEquals(TrackStatus.DROPPED, dropped.coverStatus(dropped.cardProgress(null)))
        val behind = work(TrackStatus.CURRENT, 12, 12)
        assertEquals(TrackStatus.CURRENT, behind.coverStatus(behind.cardProgress(null)))
    }

    @Test fun onlyAWorkBegunAndNotSetAsideDrawsABar() {
        assertEquals(0.25f, coverFraction(TrackStatus.CURRENT, WorkProgress.Entries(3, 12)))
        assertEquals(0.42f, coverFraction(TrackStatus.REPEATING, WorkProgress.Part(0.42f)))
        assertNull(coverFraction(TrackStatus.CURRENT, WorkProgress.Count(11)))
        // why: these say where they are with an icon, and one cover carries one signal
        listOf(TrackStatus.COMPLETED, TrackStatus.PLANNED, TrackStatus.PAUSED, TrackStatus.DROPPED).forEach {
            assertNull(coverFraction(it, WorkProgress.Entries(3, 12)))
        }
    }

    @Test fun countsDoNotFinishAWorkThatStillHasUnreadEntries() {
        val entries = WorkProgress.Entries(12, 12)
        assertEquals(WorkProgress.None, entries.unlessUnread(2))
        assertEquals(WorkProgress.None, WorkProgress.Finished.unlessUnread(2))
        assertEquals(entries, entries.unlessUnread(0))
        assertEquals(WorkProgress.Entries(3, 12), WorkProgress.Entries(3, 12).unlessUnread(2))
    }
}
