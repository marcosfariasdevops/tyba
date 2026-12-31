package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CachedSeriesHeaderTest {
    private val graph = testGraph()

    private suspend fun stored(rating: ContentRating?) = graph.sourceCalls.write(CacheEntry.series("x", "s"), Series("s", "Stored", "u", contentRating = rating))

    private suspend fun drawn() = graph.seriesRepository.cachedInfo("x", "s")?.series?.title

    @Test fun anUnratedStoredHeaderIsNotDrawnInSfwMode() = runTest {
        stored(null)
        assertEquals("Stored", drawn())
        graph.prefs.set(SfwModePref, true)
        assertNull(drawn())
    }

    @Test fun aRatedStoredHeaderIsDrawnInSfwModeToo() = runTest {
        stored(ContentRating.EROTICA)
        graph.prefs.set(SfwModePref, true)
        assertEquals("Stored", drawn())
    }
}
