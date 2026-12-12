package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SeriesRatingTest {
    private val code = """
globalThis.extension = {
  series: () => ({ id: "show", title: "Show", url: "https://example.org/show", contentRating: "erotica" }),
  section: () => ({ items: [
    { id: "unrated", type: "video", title: "Unrated", url: "https://example.org/unrated" },
    { id: "rated", type: "video", title: "Rated", url: "https://example.org/rated", contentRating: "safe" },
    { id: "null-rating", type: "video", title: "Null rating", url: "https://example.org/null", contentRating: null }
  ] })
};"""

    private suspend fun runtime(filter: ContentFilter = ContentFilter()) = ExtensionRuntime.load(
        VerifiedExtension(manifest(minApi = "1.40.0"), code),
        { error("no http") },
        MemoryStore(),
        filter = filter,
    )

    @Test fun entriesWithoutStringRatingsInheritTheSeriesRatingAndExplicitRatingsStay() = runTest {
        runtime().use { r ->
            val series = r.series("show")
            val items = r.section(series.id, "s1", seriesRating = series.contentRating).items
            assertEquals(
                mapOf(
                    "unrated" to ContentRating.EROTICA,
                    "rated" to ContentRating.SAFE,
                    "null-rating" to ContentRating.EROTICA,
                ),
                items.associate { it.id to it.contentRating },
            )
        }
    }

    @Test fun inheritedRatingsAreAppliedBeforeFiltering() = runTest {
        runtime(ContentFilter(maxRating = ContentRating.SUGGESTIVE)).use { r ->
            val series = r.series("show")
            val items = r.section(series.id, "s1", seriesRating = series.contentRating).items
            assertEquals(listOf("rated"), items.map { it.id })
        }
    }

    @Test fun withoutASeriesRatingTheSourceAudienceStillApplies() = runTest {
        runtime(ContentFilter(maxRating = ContentRating.SUGGESTIVE, audience = Audience.ADULT)).use { r ->
            val items = r.section("show", "s1", seriesRating = null).items
            assertEquals(listOf("rated"), items.map { it.id })
        }
        runtime(ContentFilter(maxRating = ContentRating.EROTICA, audience = Audience.ADULT)).use { r ->
            val items = r.section("show", "s1", seriesRating = null).items
            assertNull(items.first { it.id == "unrated" }.contentRating)
        }
    }
}
