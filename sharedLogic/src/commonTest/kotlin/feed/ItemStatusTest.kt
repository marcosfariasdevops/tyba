package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemStatus
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ItemStatusTest {
    private fun history(pos: Long = 0, dur: Long? = null, finished: Boolean = false) = HistoryEntry(
        "s", "i", ContentType.VIDEO, "T", "u", positionMillis = pos, durationMillis = dur, lastWatchedAtMillis = 1, finished = finished,
    )

    private fun download(status: DownloadStatus, id: String = "i") = DownloadEntry(
        "s",
        id,
        ContentType.VIDEO,
        "T",
        "u",
        kind = DownloadKind.MANUAL,
        status = status,
        createdAtMillis = 1,
    )

    @Test fun noneForUnknownItem() = runTest {
        assertEquals(ItemStatus.NONE, testGraph().history.status("s", "i").first())
    }

    @Test fun historyGivesWatchedAndProgress() = runTest {
        val lib = testGraph()
        lib.db.history().upsert(history(30_000, 60_000))
        assertEquals(ItemStatus(false, 0.5f), lib.history.status("s", "i").first { it != ItemStatus.NONE })
        lib.db.history().upsert(history(30_000, 60_000, finished = true))
        assertEquals(ItemStatus(true, 1f), lib.history.status("s", "i").first { it.watched })
        lib.db.history().upsert(history(30_000, null))
        assertNull(lib.history.status("s", "i").first { !it.watched }.progress)
    }

    @Test fun doneDownloadIsDownloaded() = runTest {
        val lib = testGraph()
        for (s in DownloadStatus.entries) {
            lib.db.downloads().upsert(download(s, "i-$s"))
            if (s == DownloadStatus.DONE) {
                assertEquals(true, lib.history.status("s", "i-$s").first { it.downloaded }.downloaded)
            } else {
                // a non-DONE row looks like no row: a DONE sentinel written after it proves the lookup has seen it
                lib.db.downloads().upsert(download(DownloadStatus.DONE, "sentinel-$s"))
                lib.history.status("s", "sentinel-$s").first { it.downloaded }
                assertEquals(false, lib.history.status("s", "i-$s").first().downloaded, "$s")
            }
        }
    }

    @Test fun updatesOnChange() = runTest {
        val lib = testGraph()
        lib.history.status("s", "i").test {
            assertEquals(ItemStatus.NONE, awaitItem())
            lib.db.history().upsert(history(30_000, 60_000))
            assertEquals(ItemStatus(false, 0.5f), awaitItem())
            lib.db.history().upsert(history(30_000, 60_000).copy(lastWatchedAtMillis = 2))
            lib.db.history().delete("s", "i")
            assertEquals(ItemStatus.NONE, awaitItem())
        }
    }

    @Test fun aProgressTickInsideTheSameWholePercentEmitsNothing() = runTest {
        val lib = testGraph()
        lib.db.history().upsert(history(30_000, 100_000))
        lib.history.status("s", "i").test {
            assertEquals(ItemStatus(false, 0.3f), awaitItem())
            lib.db.history().upsert(history(30_100, 100_000))
            expectNoEvents()
            lib.db.history().upsert(history(40_000, 100_000))
            assertEquals(ItemStatus(false, 0.4f), awaitItem())
        }
    }

    @Test fun aDownloadProgressWriteEmitsNothing() = runTest {
        val lib = testGraph()
        lib.db.downloads().upsert(download(DownloadStatus.RUNNING))
        lib.history.status("s", "i").test {
            assertEquals(ItemStatus(downloading = true), awaitItem())
            lib.db.downloads().setProgress("s", "i", 1, 2)
            expectNoEvents()
            // why: a later real change proves the stream is alive and the progress write added nothing before it
            lib.db.history().upsert(history(30_000, 60_000))
            assertEquals(ItemStatus(false, 0.5f, downloading = true), awaitItem())
        }
    }

    @Test fun aDownloadTurningDoneEmitsOnce() = runTest {
        val lib = testGraph()
        lib.db.downloads().upsert(download(DownloadStatus.RUNNING))
        lib.history.status("s", "i").test {
            assertEquals(ItemStatus(downloading = true), awaitItem())
            lib.db.downloads().upsert(download(DownloadStatus.DONE))
            assertEquals(ItemStatus(downloaded = true), awaitItem())
            expectNoEvents()
        }
    }

    @Test fun anItemFinishingEmitsOnce() = runTest {
        val lib = testGraph()
        lib.db.history().upsert(history(30_000, 60_000))
        lib.history.status("s", "i").test {
            assertEquals(ItemStatus(false, 0.5f), awaitItem())
            lib.db.history().upsert(history(30_000, 60_000, finished = true))
            assertEquals(ItemStatus(true, 1f), awaitItem())
            expectNoEvents()
        }
    }
}
