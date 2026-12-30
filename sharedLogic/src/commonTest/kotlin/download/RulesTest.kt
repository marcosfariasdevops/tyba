package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus.DONE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus.FAILED
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus.MISSING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus.PAUSED
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus.QUEUED
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus.RUNNING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadAction as A

class RulesTest {
    @Test fun transitionTable() {
        val table = mapOf(
            DownloadEvent.FAIL to mapOf(RUNNING to QUEUED),
            DownloadEvent.PAUSE to mapOf(QUEUED to PAUSED, RUNNING to PAUSED),
            DownloadEvent.RESUME to mapOf(PAUSED to QUEUED, FAILED to QUEUED, MISSING to QUEUED),
            DownloadEvent.FILE_MISSING to mapOf(DONE to MISSING),
            DownloadEvent.RELAUNCH to mapOf(RUNNING to QUEUED),
        )
        for (ev in DownloadEvent.values()) {
            for (st in DownloadStatus.values()) {
                assertEquals(table.getValue(ev)[st], nextStatus(st, ev, attempts = 1), "$st $ev")
            }
        }
        assertEquals(QUEUED, nextStatus(RUNNING, DownloadEvent.FAIL, 2))
        assertEquals(QUEUED, nextStatus(RUNNING, DownloadEvent.FAIL, 3))
        assertEquals(FAILED, nextStatus(RUNNING, DownloadEvent.FAIL, 4))
        assertNull(nextStatus(DONE, DownloadEvent.PAUSE))
    }

    @Test fun retryDelays() {
        assertEquals(listOf(30_000L, 60_000L, 120_000L), (1..3).map(::retryDelayMillis))
    }

    @Test fun triggerFiresOnceAtThirtySeconds() {
        val t = ArchiveTrigger()
        val fired = (0..60).filter { t.onState(true, it * 1000L) }
        assertEquals(listOf(30), fired)
    }

    @Test fun triggerPauseDelaysFiring() {
        val t = ArchiveTrigger()
        var now = 0L
        val fired = mutableListOf<Long>()
        fun tick(playing: Boolean) {
            if (t.onState(playing, now)) fired += now
            now += 1000
        }
        repeat(10) { tick(true) }
        repeat(20) { tick(false) }
        repeat(40) { tick(true) }
        assertEquals(listOf(51_000L), fired) // 20 s paused + the 1 s step into the first playing state is not counted
    }

    @Test fun triggerCapsGaps() {
        val t = ArchiveTrigger()
        t.onState(true, 0)
        t.onState(true, 60_000)
        assertEquals(5_000, t.accumulatedMillis)
    }

    @Test fun triggerResetReArms() {
        val t = ArchiveTrigger(1000)
        t.onState(true, 0)
        assertTrue(t.onState(true, 1000))
        assertFalse(t.onState(true, 2000))
        t.reset()
        assertEquals(0, t.accumulatedMillis)
        t.onState(true, 0)
        assertTrue(t.onState(true, 1000))
    }

    private fun dl(id: String, kind: DownloadKind = DownloadKind.ARCHIVE, status: DownloadStatus = DONE, pinned: Boolean = false, size: Long = 0, completed: Long? = null) = DownloadEntry("s", id, ContentType.VIDEO, id, "u", kind = kind, status = status, pinned = pinned, sizeBytes = size, createdAtMillis = 1, completedAtMillis = completed)

    @Test fun eviction() {
        val a = dl("A", size = 60, completed = 10)
        val b = dl("B", size = 60, completed = 10)
        val c = dl("C", size = 60, completed = 70)
        val all = listOf(
            dl("M", DownloadKind.MANUAL, size = 500),
            dl("P", pinned = true, size = 500),
            a,
            b,
            c,
            dl("D", status = QUEUED),
        )
        val watched = mapOf("s/A" to 100L, "s/B" to 50L)
        assertEquals(180, archiveUsedBytes(all))
        assertEquals(listOf(b, c), evictionPlan(all, watched, 100))
        assertEquals(emptyList(), evictionPlan(all, watched, 200))
        assertEquals(listOf(b), evictionPlan(all, watched, 200, incomingBytes = 50))
    }

    @Test fun evictionNeverPicksSkippedButCountsIt() {
        val old = dl("old", size = 60, completed = 10)
        val fresh = dl("fresh", size = 60, completed = 5)
        assertEquals(listOf(old), evictionPlan(listOf(old, fresh), emptyMap(), 100, skip = "s/fresh"))
    }

    @Test fun alwaysArchive() {
        val subs = listOf(
            Subscription("s", "on", "On", alwaysArchiveSinceMillis = 1000),
            Subscription("s", "off", "Off"),
        )
        fun item(id: String, at: Long?, creator: String = "on", type: ContentType = ContentType.VIDEO) = FeedItem("s", id, creator, creator, type, id, "u", publishedAtMillis = at)
        val yes = item("yes", 1001)
        val items = listOf(
            item("old", 999),
            yes,
            item("nodate", null),
            item("live", 2000, type = ContentType.LIVE),
            item("have", 2000),
            item("off", 5000, creator = "off"),
        )
        assertEquals(listOf(yes), alwaysArchiveCandidates(subs, items, setOf("s/have")))
    }

    private fun row(status: DownloadStatus, error: String? = null, pinned: Boolean = false) = DownloadEntry("s", "x", ContentType.VIDEO, "x", "u", kind = DownloadKind.MANUAL, status = status, error = error, pinned = pinned, createdAtMillis = 1)

    @Test fun rowActionsTable() {
        val table = listOf(
            row(QUEUED) to RowActions(A.PAUSE, listOf(A.CANCEL, A.PIN)),
            row(RUNNING) to RowActions(A.PAUSE, listOf(A.CANCEL, A.PIN)),
            row(PAUSED) to RowActions(A.RESUME, listOf(A.CANCEL, A.PIN)),
            row(DONE) to RowActions(null, listOf(A.SUBTITLES, A.DELETE, A.PIN)),
            row(DONE, pinned = true) to RowActions(null, listOf(A.SUBTITLES, A.DELETE, A.UNPIN)),
            row(FAILED, "boom") to RowActions(A.RETRY, listOf(A.CANCEL, A.DELETE, A.PIN)),
            row(FAILED, UNAVAILABLE_ERROR) to RowActions(null, listOf(A.CANCEL, A.DELETE, A.PIN)),
            row(MISSING) to RowActions(A.DOWNLOAD_AGAIN, listOf(A.DELETE, A.PIN)),
        )
        for ((e, want) in table) assertEquals(want, rowActions(e), "${e.status} ${e.error} ${e.pinned}")
    }

    @Test fun onlyFinishedVideoAndAudioTakeMoreSubtitles() {
        assertEquals(RowActions(null, listOf(A.DELETE, A.PIN)), rowActions(row(DONE).copy(type = ContentType.COMIC)))
        assertEquals(RowActions(null, listOf(A.DELETE, A.PIN)), rowActions(row(DONE).copy(source = TORRENT_SOURCE)))
        assertEquals(RowActions(null, listOf(A.DELETE, A.PIN)), rowActions(row(DONE).copy(source = TELEGRAM_SOURCE)))
    }

    @Test fun unavailableCannotResume() {
        assertNull(nextStatus(FAILED, DownloadEvent.RESUME, error = UNAVAILABLE_ERROR))
        assertEquals(QUEUED, nextStatus(FAILED, DownloadEvent.RESUME, error = "boom"))
    }

    @Test fun usedBytesCountsWhatHasArrivedOfAnUnfinishedDownload() {
        val all = listOf(
            dl("M", DownloadKind.MANUAL, size = 5),
            dl("A", size = 100),
            dl("R", status = DownloadStatus.RUNNING).copy(downloadedBytes = 30, totalBytes = 90),
            dl("F", status = FAILED).copy(downloadedBytes = 2),
            dl("G", status = DownloadStatus.MISSING, size = 1000),
        )
        assertEquals(137, usedBytes(all))
    }

    @Test fun aDownloadedChapterIsKeptAndNeverEvicted() {
        val chapter = DownloadEntry("s", "ch", ContentType.COMIC, "ch", "u", kind = DownloadKind.MANUAL, status = DONE, sizeBytes = 40, createdAtMillis = 1, completedAtMillis = 1)
        val old = dl("old", size = 60, completed = 10)
        assertEquals(listOf(old), evictionPlan(listOf(chapter, old), emptyMap(), 50))
    }
}
