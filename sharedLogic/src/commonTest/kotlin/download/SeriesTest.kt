package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun ch(n: Int, read: Boolean = false, downloaded: Boolean = false) = SeriesChapter(PlayItem("s", "c$n", ContentType.COMIC, "Chapter $n", "u"), read, downloaded)

private fun ids(l: List<SeriesChapter>) = l.map { it.item.itemId }

private fun row(
    id: String,
    status: DownloadStatus = DownloadStatus.DONE,
    source: String = "s",
    type: ContentType = ContentType.COMIC,
    series: String? = "A",
    section: Int? = 1,
    number: Double? = 1.0,
    created: Long = 1,
    size: Long = 0,
    thumb: String? = null,
) = DownloadEntry(
    source, id, type, "Title $id", "u", kind = DownloadKind.MANUAL, status = status, sizeBytes = size, createdAtMillis = created, thumbnail = thumb,
    entry = series?.let { EntryRef(it, "Series $it", section?.toString(), section, number) },
)

class SeriesTest {
    private val pool = listOf(ch(1, read = true), ch(2), ch(3, read = true, downloaded = true), ch(4), ch(5, read = true), ch(6))

    @Test fun unreadKeepsOnlyUnreadChaptersInOrder() {
        assertEquals(listOf("c2", "c4", "c6"), ids(pickChapters(pool, ChapterSet.UNREAD, null)))
    }

    @Test fun readKeepsOnlyReadChaptersInOrder() {
        assertEquals(listOf("c1", "c5"), ids(pickChapters(pool, ChapterSet.READ, null)))
    }

    @Test fun allKeepsEveryChapterNotYetDownloaded() {
        assertEquals(listOf("c1", "c2", "c4", "c5", "c6"), ids(pickChapters(pool, ChapterSet.ALL, null)))
    }

    @Test fun downloadedChaptersAreDroppedWhateverTheSet() {
        for (s in ChapterSet.entries) assertEquals(false, "c3" in ids(pickChapters(pool, s, null)), s.name)
    }

    @Test fun limitTakesTheFirstChaptersAfterFiltering() {
        assertEquals(listOf("c1", "c2"), ids(pickChapters(pool, ChapterSet.ALL, 2)))
        assertEquals(listOf("c2", "c4"), ids(pickChapters(pool, ChapterSet.UNREAD, 2)))
    }

    @Test fun aLimitLargerThanThePoolReturnsThePool() {
        assertEquals(listOf("c2", "c4", "c6"), ids(pickChapters(pool, ChapterSet.UNREAD, 5)))
    }

    @Test fun theGivenOrderIsKeptNotSorted() {
        val shuffled = listOf(ch(9), ch(2), ch(5))
        assertEquals(listOf("c9", "c2", "c5"), ids(pickChapters(shuffled, ChapterSet.ALL, null)))
    }

    @Test fun consecutiveNumbersJoinIntoRuns() {
        assertEquals("1–3, 5, 7–8", chapterRanges(listOf(1.0, 2.0, 3.0, 5.0, 7.0, 8.0)))
    }

    @Test fun aSingleNumberPrintsWithoutDecimals() {
        assertEquals("4", chapterRanges(listOf(4.0)))
    }

    @Test fun unsortedAndDuplicateNumbersAreNormalised() {
        assertEquals("1–3, 5", chapterRanges(listOf(5.0, 3.0, 1.0, 2.0, 2.0, 1.0)))
    }

    @Test fun aFractionalNumberPrintsAsIsAndNeverJoinsARun() {
        assertEquals("9–10, 10.5, 11", chapterRanges(listOf(9.0, 10.0, 10.5, 11.0)))
        assertEquals("1–2, 2.5, 3–4", chapterRanges(listOf(1.0, 2.0, 2.5, 3.0, 4.0)))
    }

    @Test fun noNumbersGiveAnEmptyString() {
        assertEquals("", chapterRanges(emptyList()))
    }

    @Test fun rowsGroupBySeriesWithinASource() {
        val g = seriesDownloads(listOf(row("a1", series = "A"), row("b1", series = "B", created = 2), row("a2", series = "A", number = 2.0)))
        assertEquals(setOf("A", "B"), g.map { it.seriesId }.toSet())
        assertEquals(listOf("a1", "a2"), g.single { it.seriesId == "A" }.rows.map { it.itemId })
        assertEquals("Series A", g.single { it.seriesId == "A" }.title)
    }

    @Test fun theSameSeriesIdInTwoSourcesIsTwoGroups() {
        val g = seriesDownloads(listOf(row("x1", source = "s1"), row("x2", source = "s2", created = 2)))
        assertEquals(setOf("s1", "s2"), g.map { it.source }.toSet())
        assertEquals(2, g.size)
    }

    @Test fun videosAreLeftOut() {
        val g = seriesDownloads(listOf(row("v", type = ContentType.VIDEO, series = null), row("c1")))
        assertEquals(listOf("c1"), g.single().rows.map { it.itemId })
    }

    @Test fun episodesOfASeriesAreAGroupAndOneOnItsOwnIsNot() {
        val video = ContentType.VIDEO
        val g = seriesDownloads(listOf(row("e2", type = video, number = 2.0), row("e1", type = video), row("b1", type = video, series = "B")))
        assertEquals(listOf("e1", "e2"), g.single().rows.map { it.itemId })
        assertEquals("Series A", g.single().title)
        assertEquals(video, g.single().type)
    }

    @Test fun oneEpisodeIsAGroupWhileItsSeriesIsOpen() {
        val rows = listOf(row("a", type = ContentType.VIDEO), row("b", type = ContentType.VIDEO, series = "B"))
        assertEquals(listOf("B"), seriesDownloads(rows, open = "play:s/B").map { it.seriesId })
        assertEquals(emptyList(), seriesDownloads(rows, open = "play:s/C"))
    }

    @Test fun whatIsReadAndWhatPlaysOfOneSeriesAreGroupsOfTheirOwn() {
        val video = ContentType.VIDEO
        val read = listOf(row("b1", type = ContentType.BOOK), row("b2", type = ContentType.BOOK, number = 2.0))
        val rows = read + row("v1", type = video) + row("v2", type = video, number = 2.0)
        val groups = seriesDownloads(rows).associate { g -> g.key to g.rows.map { it.itemId } }
        assertEquals(mapOf("s/A" to listOf("b1", "b2"), "play:s/A" to listOf("v1", "v2")), groups)
        assertEquals(listOf("s/A"), seriesDownloads(read + row("v1", type = video), open = "s/A").map { it.key })
        assertEquals(setOf("s/A", "play:s/A"), seriesDownloads(read + row("v1", type = video), open = "play:s/A").map { it.key }.toSet())
    }

    @Test fun aComicRowWithoutAnEntryIsAGroupOfItsOwn() {
        val g = seriesDownloads(listOf(row("solo", series = null, thumb = "t.png")))
        val s = g.single()
        assertEquals("solo", s.seriesId)
        assertEquals("Title solo", s.title)
        assertEquals(listOf("solo"), s.rows.map { it.itemId })
    }

    @Test fun coverIsTheFirstRowsThumbnail() {
        val g = seriesDownloads(listOf(row("a2", number = 2.0, thumb = "two.png"), row("a1", number = 1.0, thumb = "one.png")))
        assertEquals("one.png", g.single().cover)
    }

    @Test fun countsAndBytesFollowTheRowStatuses() {
        val g = seriesDownloads(
            listOf(
                row("1", DownloadStatus.DONE, number = 1.0, size = 100),
                row("2", DownloadStatus.DONE, number = 2.0, size = 50),
                row("3", DownloadStatus.QUEUED, number = 3.0, size = 999),
                row("4", DownloadStatus.RUNNING, number = 4.0),
                row("5", DownloadStatus.PAUSED, number = 5.0),
                row("6", DownloadStatus.FAILED, number = 6.0),
                row("7", DownloadStatus.MISSING, number = 7.0),
            ),
        ).single()
        assertEquals(2, g.done)
        assertEquals(3, g.active)
        assertEquals(2, g.failed)
        assertEquals(150L, g.bytes)
        assertEquals(2f / 7f, g.fraction!!, 0.0001f)
    }

    @Test fun fractionIsNullWhenNothingIsActive() {
        val g = seriesDownloads(listOf(row("1", DownloadStatus.DONE), row("2", DownloadStatus.FAILED, number = 2.0))).single()
        assertNull(g.fraction)
    }

    @Test fun groupsWithActiveRowsComeFirstThenNewestFirst() {
        val g = seriesDownloads(
            listOf(
                row("old", series = "Old", created = 10),
                row("new", series = "New", created = 30),
                row("busy", DownloadStatus.QUEUED, series = "Busy", created = 5),
                row("mid", series = "Mid", created = 20),
                row("mid2", series = "Mid", created = 25, number = 2.0),
            ),
        )
        assertEquals(listOf("Busy", "New", "Mid", "Old"), g.map { it.seriesId })
    }

    @Test fun rowsRunSectionNullsFirstThenNumberNullsLastThenCreation() {
        val g = seriesDownloads(
            listOf(
                row("s2n1", section = 2, number = 1.0),
                row("s1nNull", section = 1, number = null, created = 1),
                row("s1n2", section = 1, number = 2.0),
                row("noSec", section = null, number = 9.0),
                row("s1n1late", section = 1, number = 1.0, created = 7),
                row("s1n1early", section = 1, number = 1.0, created = 3),
            ),
        ).single()
        assertEquals(listOf("noSec", "s1n1early", "s1n1late", "s1n2", "s1nNull", "s2n1"), g.rows.map { it.itemId })
    }
}
