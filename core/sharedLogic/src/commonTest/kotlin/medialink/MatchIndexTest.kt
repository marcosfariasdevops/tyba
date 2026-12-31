package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MatchedItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** [MatchIndex] stability: equal rows compare and hash as one value, changed rows do not. */
class MatchIndexTest {
    private fun item(source: String, id: String) = FeedItem(
        source = source,
        itemId = id,
        creatorId = "creator",
        creatorName = "Creator",
        type = ContentType.VIDEO,
        title = "Title $id",
        url = "https://example.test/$source/$id",
    )

    private fun matched(source: String, id: String, groupKey: String = "g", preferred: Boolean = false, preferredSource: String = "youtube") = MatchedItem(item(source, id), groupKey, preferred, preferredSource)

    @Test fun equalRowsMakeEqualIndices() {
        val rows = listOf(
            matched("youtube", "a", preferred = true, preferredSource = "youtube"),
            matched("peertube", "b"),
        )
        val first = MatchIndex(rows)
        val second = MatchIndex(rows.map { it.copy(item = it.item.copy()) })
        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
        assertEquals(MatchIndex.EMPTY, MatchIndex(emptyList()))
        assertEquals(MatchIndex.EMPTY.hashCode(), MatchIndex(emptyList()).hashCode())
    }

    @Test fun changedRowsMakeDifferentIndices() {
        val rows = listOf(matched("youtube", "a"), matched("peertube", "b"))
        val index = MatchIndex(rows)
        assertNotEquals(index, MatchIndex(listOf(matched("youtube", "a"), matched("peertube", "c"))))
        assertNotEquals(index, MatchIndex(listOf(matched("youtube", "a"), matched("peertube", "b", groupKey = "other"))))
        assertNotEquals(index, MatchIndex(listOf(matched("youtube", "a"), matched("peertube", "b", preferred = true))))
        assertNotEquals(index, MatchIndex(listOf(rows[1], rows[0])))
    }
}
