package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

class SectionPageTest {
    private fun entry(id: String, publishedAtMillis: Long?, thumbnail: String?) = Item(id, ContentType.PODCAST, id, "u", publishedAtMillis = publishedAtMillis, thumbnail = thumbnail)

    @Test fun aPageKnowsItsEntriesDatesAndPictures() {
        val items = listOf(entry("a", 1, "x"), entry("b", null, "x"), entry("c", 3, null), entry("d", 4, "y"))
        val page = SectionPage(SectionWalk(testGraph().seriesRepository, "test", EntryRef("sr", "Show", "s1"), items))

        assertEquals(mapOf("a" to 1L, "b" to null, "c" to 3L, "d" to 4L), page.publishedAt)
        assertEquals(setOf("x", "y"), page.thumbnails)
    }
}
