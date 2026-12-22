package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SeriesDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.UNAVAILABLE_ERROR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.seriesDownloads
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun row(id: String, status: DownloadStatus = DownloadStatus.DONE, type: ContentType = ContentType.COMIC, number: Double? = 1.0, size: Long = 0, error: String? = null) = DownloadEntry(
    "s", id, type, "Title $id", "u", kind = DownloadKind.MANUAL, status = status, sizeBytes = size, error = error, createdAtMillis = 1,
    entry = number?.let { EntryRef("A", "Series A", "v1", 1, it) },
)

private fun words(s: SeriesDownloads) = SeriesWords("${s.done} of ${s.rows.size}", "${s.active} left", "${s.failed} failed")

@OptIn(ExperimentalTestApi::class)
class DownloadsSeriesTest : UiTest() {
    @Test fun aSelectedTileIsSelectedForAssistiveTech() = runComposeUiTest {
        val series = seriesDownloads(listOf(row("1"))).single()
        var picked by mutableStateOf(false)
        setContent { TestHost(testGraph()) { SeriesTile(series, picked, Modifier) { picked = true } } }
        onNodeWithTag("downloads-series-tile").assertIsNotSelected().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        onNodeWithTag("downloads-series-tile").performClick()
        onNodeWithTag("downloads-series-tile").assertIsSelected()
    }

    @Test fun summaryNamesSizeLeftAndFailed() {
        val s = seriesDownloads(
            listOf(row("1", size = 300_000_000), row("2", size = 289_000_000), row("3", DownloadStatus.RUNNING, number = 3.0), row("4", DownloadStatus.FAILED, number = 4.0)),
        ).single()
        assertEquals("2 of 4 · 589 MB · 1 left · 1 failed", seriesSummary(s, words(s)))
    }

    @Test fun summaryLeavesOutWhatIsZero() {
        val s = seriesDownloads(listOf(row("1", DownloadStatus.QUEUED), row("2", DownloadStatus.QUEUED, number = 2.0))).single()
        assertEquals("0 of 2 · 2 left", seriesSummary(s, words(s)))
    }

    @Test fun aSeriesAnyChapterOfWhichIsLeftShowsWithAllOfThem() {
        val rows = listOf(row("1", size = 5), row("2", DownloadStatus.FAILED, number = 2.0), row("v", type = ContentType.VIDEO, number = null))
        val series = seriesDownloads(rows)
        val shown = shownDownloads(rows.filter { it.state == DownloadState.FAILED }, series, "", DownloadSort.RECENT)
        assertEquals(listOf(2), shown.series.map { it.rows.size })
        assertEquals(emptyList(), shown.videos)
        assertEquals(series, shownDownloads(rows, series, "sériés a", DownloadSort.RECENT).series)
        assertEquals(listOf("v"), shownDownloads(rows, series, "title v", DownloadSort.RECENT).videos.map { it.itemId })
    }

    @Test fun theOrderAppliesToTheVideos() {
        fun video(id: String, size: Long) = row(id, type = ContentType.VIDEO, number = null, size = size)
        val rows = listOf(video("b", 1), video("c", 3), video("a", 2))
        fun ids(sort: DownloadSort) = shownDownloads(rows, emptyList(), "", sort).videos.map { it.itemId }
        assertEquals(listOf("b", "c", "a"), ids(DownloadSort.RECENT))
        assertEquals(listOf("a", "b", "c"), ids(DownloadSort.TITLE))
        assertEquals(listOf("c", "a", "b"), ids(DownloadSort.SIZE))
    }

    @Test fun chapterRowOffersOneActionPerState() {
        assertEquals(DownloadAction.CANCEL, chapterAction(row("1", DownloadStatus.RUNNING)))
        assertEquals(DownloadAction.CANCEL, chapterAction(row("1", DownloadStatus.PAUSED)))
        assertEquals(DownloadAction.DELETE, chapterAction(row("1")))
        assertEquals(DownloadAction.RETRY, chapterAction(row("1", DownloadStatus.FAILED, error = "HTTP 503")))
        assertEquals(DownloadAction.DOWNLOAD_AGAIN, chapterAction(row("1", DownloadStatus.MISSING)))
        assertEquals(DownloadAction.CANCEL, chapterAction(row("1", DownloadStatus.FAILED, error = UNAVAILABLE_ERROR)))
    }

    @Test fun bulkPausesWhileRunningThenResumes() {
        assertEquals(DownloadAction.PAUSE, seriesBulkAction(seriesDownloads(listOf(row("1", DownloadStatus.QUEUED), row("2", DownloadStatus.PAUSED, number = 2.0))).single()))
        assertEquals(DownloadAction.RESUME, seriesBulkAction(seriesDownloads(listOf(row("1"), row("2", DownloadStatus.PAUSED, number = 2.0))).single()))
        assertEquals(DownloadAction.RESUME, seriesBulkAction(seriesDownloads(listOf(row("1", DownloadStatus.FAILED, error = "HTTP 503"))).single()))
        assertNull(seriesBulkAction(seriesDownloads(listOf(row("1"), row("2", DownloadStatus.FAILED, number = 2.0, error = UNAVAILABLE_ERROR))).single()))
    }

    @Test fun chapterNumberDropsTheWholePart() {
        assertEquals("3", chapterNumber(row("1", number = 3.0)))
        assertEquals("10.5", chapterNumber(row("1", number = 10.5)))
        assertEquals("", chapterNumber(row("1", number = null)))
    }
}
