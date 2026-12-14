package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.withCachedSeriesRating
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class CachedSeriesRatingTest {
    private fun item(id: String, rating: ContentRating? = null) = Item(id, ContentType.COMIC, id, "https://example.org/$id", contentRating = rating)

    private val page = Page(listOf(item("unrated"), item("rated", ContentRating.SAFE)))

    @Test fun aCachedUnratedEntryTakesTheSeriesRating() {
        val rated = page.withCachedSeriesRating(ContentRating.SUGGESTIVE, ContentRating.SUGGESTIVE)
        assertEquals(mapOf("unrated" to ContentRating.SUGGESTIVE, "rated" to ContentRating.SAFE), rated.items.associate { it.id to it.contentRating })
    }

    @Test fun aCachedEntryWhoseInheritedRatingIsAboveTheLimitIsDropped() {
        assertEquals(listOf("rated"), page.withCachedSeriesRating(ContentRating.EROTICA, ContentRating.SUGGESTIVE).items.map { it.id })
    }

    @Test fun withoutASeriesRatingTheCachedPageIsUnchanged() {
        assertSame(page, page.withCachedSeriesRating(null, ContentRating.SAFE))
    }
}
