package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.progress
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgressTest {
    private class Case(
        val name: String,
        val type: ContentType,
        val pos: Long,
        val dur: Long?,
        val flag: Boolean = false,
        val finished: Boolean,
        val fraction: Float?,
        val resumeMillis: Long = 0,
        val resumePage: Int = 0,
        val label: PageLabel? = null,
        val resumeOffset: Int = 0,
        val percent: Int? = null,
    )

    private val cases = listOf(
        Case("video under 10 s", ContentType.VIDEO, 10_000, 600_000, finished = false, fraction = 10_000f / 600_000),
        Case("video past 10 s resumes", ContentType.VIDEO, 10_001, 600_000, finished = false, fraction = 10_001f / 600_000, resumeMillis = 10_001),
        Case("video past 90 % starts over", ContentType.VIDEO, 540_000, 600_000, finished = false, fraction = 0.9f),
        Case("song under 5 min starts over", ContentType.MUSIC, 60_000, 240_000, finished = false, fraction = 0.25f),
        Case("podcast of 5 min resumes", ContentType.PODCAST, 60_000, 300_000, finished = false, fraction = 0.2f, resumeMillis = 60_000),
        Case("video unknown length", ContentType.PODCAST, 50_000, null, finished = false, fraction = null, resumeMillis = 50_000),
        Case("video not started", ContentType.MUSIC, 0, 60_000, finished = false, fraction = null),
        Case("video flagged finished", ContentType.VIDEO, 95_000, 100_000, flag = true, finished = true, fraction = 1f),
        Case("live never resumes", ContentType.LIVE, 50_000, null, finished = false, fraction = null),
        Case("comic first page", ContentType.COMIC, 0, 20, finished = false, fraction = 0.05f, label = PageLabel(1, 20)),
        Case("comic middle page", ContentType.COMIC, 7, 20, finished = false, fraction = 0.4f, resumePage = 7, label = PageLabel(8, 20)),
        Case("comic last page is finished", ContentType.COMIC, 19, 20, finished = true, fraction = 1f),
        Case("book part way", ContentType.BOOK, 500, 1000, finished = false, fraction = 0.5f, resumeOffset = 500, percent = 50),
        Case("book at 95 percent is finished", ContentType.BOOK, 950, 1000, finished = true, fraction = 1f),
        Case("book flagged finished", ContentType.BOOK, 10, 1000, flag = true, finished = true, fraction = 1f),
        Case("book unknown length", ContentType.BOOK, 40, null, finished = false, fraction = null, resumeOffset = 40),
        Case("comic unknown count", ContentType.COMIC, 4, null, finished = false, fraction = null, resumePage = 4),
    )

    @Test fun table() {
        for (c in cases) {
            val p = Progress.of(c.type, c.pos, c.dur, c.flag)
            assertEquals(c.finished, p.finished, c.name)
            assertEquals(c.fraction, p.fraction, c.name)
            assertEquals(c.resumeMillis, p.resumeMillis, c.name)
            assertEquals(c.resumePage, p.resumePage, c.name)
            assertEquals(c.label, p.pageLabel, c.name)
            assertEquals(c.resumeOffset, p.resumeOffset, c.name)
            assertEquals(c.percent, p.percent, c.name)
        }
    }

    @Test fun reachedAt95PercentForTimeAndLastPageForComics() {
        assertTrue(Progress.reached(ContentType.VIDEO, 95_000, 100_000))
        assertFalse(Progress.reached(ContentType.VIDEO, 94_999, 100_000))
        assertFalse(Progress.reached(ContentType.VIDEO, 5, null))
        assertFalse(Progress.reached(ContentType.LIVE, 100_000, 100_000))
        assertTrue(Progress.reached(ContentType.COMIC, 19, 20))
        assertFalse(Progress.reached(ContentType.COMIC, 18, 20))
        assertFalse(Progress.reached(ContentType.COMIC, 3, null))
    }

    @Test fun markWatchedOnAComicWithoutARowIsFinished() = runBlocking {
        val l = testGraph()
        val comic = PlayItem("a", "c1", ContentType.COMIC, "Ch. 1", "u", "c", "n")
        l.history.markWatched(comic)
        val row = l.db.history().get("a", "c1")!!
        assertTrue(row.progress.finished)
        assertNull(row.pageCount)
        assertEquals(0, l.history.resumePage(comic))
    }

    @Test fun markWatchedKeepsAComicsKnownPageCount() = runBlocking {
        val l = testGraph()
        val comic = PlayItem("a", "c1", ContentType.COMIC, "Ch. 1", "u", "c", "n")
        l.history.recordPageProgress(comic, 3, 20)
        l.history.markWatched(comic)
        val row = l.db.history().get("a", "c1")!!
        assertTrue(row.progress.finished)
        assertEquals(20, row.pageCount)
        assertEquals(19, row.pageIndex)
    }
}
