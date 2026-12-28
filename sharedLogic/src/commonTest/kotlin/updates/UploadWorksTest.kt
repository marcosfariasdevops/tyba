package io.gitlab.marcosfariasdev.tyba.sharedlogic.updates

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun item(
    id: String,
    series: String? = null,
    number: Double? = null,
    source: String = "s",
    published: Long = 0,
    type: ContentType = ContentType.COMIC,
    title: String = id,
) = FeedItem(
    source = source,
    itemId = id,
    creatorId = series ?: "c",
    creatorName = "creator",
    type = type,
    title = title,
    url = "u",
    publishedAtMillis = published,
    entry = series?.let { EntryRef(it, "Work $it", null, 1, number) },
)

/** One notification per work for the new entries of a round (#741). */
class UploadWorksTest {
    @Test fun oneItemIsOneWork() {
        val work = uploadWorks(listOf(item("v"))).single()
        assertNull(work.key)
        assertEquals("v", work.firstUnseen.itemId)
        assertEquals(false, work.grouped)
    }

    @Test fun entriesOfOneWorkBecomeOneWorkAtItsNewestPosition() {
        val a3 = item("a3", "a", 3.0, published = 30)
        val b = item("b")
        val a2 = item("a2", "a", 2.0, published = 20)
        val a1 = item("a1", "a", 1.0, published = 10)
        val works = uploadWorks(listOf(a3, b, a2, a1))
        assertEquals(2, works.size)
        val first = works[0]
        assertEquals(WorkKey("s", "a"), first.key)
        assertEquals(listOf("a3", "a2", "a1"), first.entries.map { it.itemId })
        assertEquals("a1", first.firstUnseen.itemId)
        assertEquals(true, first.grouped)
        assertNull(works[1].key)
    }

    @Test fun differentSourcesAndEntriesWithoutASeriesAreSeparate() {
        val works = uploadWorks(
            listOf(
                item("a", "x", 2.0, source = "s1"),
                item("b", "x", 1.0, source = "s2"),
                item("c"),
                item("d"),
            ),
        )
        assertEquals(4, works.size)
        assertEquals(4, works.map { it.entries.single().itemId }.toSet().size)
    }

    @Test fun theSourcesOfOneWorkAreOneUnderItsHome() {
        val home = WorkKey("s1", "x")
        val work = uploadWorks(listOf(item("a", "x", 2.0, source = "s1"), item("b", "y", 1.0, source = "s2")), mapOf(home to home, WorkKey("s2", "y") to home)).single()
        assertEquals(home, work.key)
        assertEquals(listOf("a", "b"), work.entries.map { it.itemId })
    }

    @Test fun firstUnseenIsTheFirstEntryInReadingOrder() {
        val work = uploadWorks(
            listOf(
                item("s2e1", "x", 1.0, published = 30, type = ContentType.VIDEO).copy(entry = EntryRef("x", "X", "s2", 2, 1.0)),
                item("s1e2", "x", 2.0, published = 20, type = ContentType.VIDEO),
                item("s1e1", "x", 1.0, published = 10, type = ContentType.VIDEO),
            ),
        ).single()
        assertEquals("s1e1", work.firstUnseen.itemId)
    }

    @Test fun rangesJoinContiguousEntryNumbers() {
        assertEquals("1–3", uploadRanges(listOf(1.0, 2.0, 3.0)))
        assertEquals("1–5, 8", uploadRanges(listOf(8.0, 5.0, 4.0, 3.0, 2.0, 1.0)))
        assertEquals("10.5–11", uploadRanges(listOf(10.5, 11.0)))
        assertEquals("2", uploadRanges(listOf(2.0)))
        assertEquals("", uploadRanges(listOf(null)))
    }
}
