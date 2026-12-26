package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the badge on Library ([DownloadManager.activeCount]) and Android's notification ([DownloadManager.running]) read. */
class ActiveDownloadsTest {
    private fun row(id: String, status: DownloadStatus, rating: ContentRating? = null) = DownloadEntry("s", id, ContentType.VIDEO, "Title $id", "u", kind = DownloadKind.MANUAL, status = status, createdAtMillis = 1, contentRating = rating)

    private fun manager(lib: TestGraph) = DownloadManager(lib, fakeHost(tempDirectory("active")))

    /** SFW mode in the Hide style, with the limit at the top. */
    private suspend fun TestGraph.hideAdult(on: Boolean) {
        prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        prefs.set(SfwStylePref, SfwStyle.HIDE)
        prefs.set(SfwModePref, on)
    }

    @Test fun theBadgeCountsWhatRunsOrIsQueuedAlone() = runTest {
        val lib = testGraph()
        DownloadStatus.entries.forEach { lib.db.downloads().upsert(row(it.name, it)) }
        assertEquals(2, manager(lib).activeCount().first())
    }

    @Test fun theBadgeLeavesOutWhatTheGateHidesAndFollowsIt() = runTest {
        val lib = testGraph()
        lib.hideAdult(true)
        lib.db.downloads().insertAll(listOf(row("safe", DownloadStatus.RUNNING, ContentRating.SAFE), row("adult", DownloadStatus.QUEUED, ContentRating.EROTICA)))
        manager(lib).activeCount().test {
            assertEquals(1, awaitItem())
            lib.prefs.set(SfwModePref, false)
            assertEquals(2, awaitItem())
        }
    }

    @Test fun theBadgeFollowsEachStateAndIgnoresProgress() = runTest {
        val lib = testGraph()
        val dao = lib.db.downloads()
        dao.insertAll(listOf(row("a", DownloadStatus.RUNNING), row("b", DownloadStatus.QUEUED), row("c", DownloadStatus.PAUSED)))
        manager(lib).activeCount().test {
            assertEquals(2, awaitItem())
            dao.setProgress("s", "a", 1, 2)
            dao.failIfRunning("s", "a", 1, "e")
            // why: the count after the failure comes next, so the progress write told nothing
            assertEquals(1, awaitItem())
            dao.pause("s", "b")
            assertEquals(0, awaitItem())
            dao.upsert(row("c", DownloadStatus.QUEUED))
            assertEquals(1, awaitItem())
        }
    }

    @Test fun theNotificationReadsTheTitleAndProgressOfWhatRunsAlone() = runTest {
        val lib = testGraph()
        val dao = lib.db.downloads()
        DownloadStatus.entries.forEach { dao.upsert(row(it.name, it)) }
        manager(lib).running().test {
            assertEquals(listOf("Title RUNNING"), awaitItem().map { it.title })
            dao.setProgress("s", "RUNNING", 5, 10)
            assertEquals(listOf(5L to 10L), awaitItem().map { it.downloadedBytes to it.totalBytes })
            dao.setPages("s", "RUNNING", 3, 7)
            assertEquals(listOf(3 to 7), awaitItem().map { it.pagesDone to it.pageCount })
            dao.pause("s", "RUNNING")
            assertEquals(emptyList(), awaitItem())
        }
    }

    @Test fun theNotificationLeavesOutWhatTheGateHides() = runTest {
        val lib = testGraph()
        lib.hideAdult(true)
        lib.db.downloads().insertAll(listOf(row("safe", DownloadStatus.RUNNING, ContentRating.SAFE), row("adult", DownloadStatus.RUNNING, ContentRating.EROTICA)))
        assertEquals(listOf("safe"), manager(lib).running().first().map { it.itemId })
    }
}
