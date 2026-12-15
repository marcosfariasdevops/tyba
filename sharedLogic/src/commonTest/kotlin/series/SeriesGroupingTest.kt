package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SeriesGrouping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupSizeRange
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A work's own grouping (ADR 0019). */
class SeriesGroupingTest {
    @Test fun noRowMeansTheGlobalSetting() = runTest {
        testGraph().seriesRepository.grouping("rss", "s").test { assertNull(awaitItem()) }
    }

    @Test fun aSetGroupingIsObserved() = runTest {
        val lib = testGraph(now = 7)
        lib.seriesRepository.grouping("rss", "s").test {
            assertNull(awaitItem())
            lib.seriesRepository.setGrouping("rss", "s", 15, true)
            assertEquals(SeriesGrouping("rss", "s", 15, true, 7), awaitItem())
        }
    }

    @Test fun setAgainUpdatesAndStamps() = runTest {
        var now = 1L
        val lib = testGraph(clock = { now })
        lib.seriesRepository.setGrouping("rss", "s", 15, true)
        now = 9
        lib.seriesRepository.setGrouping("rss", "s", 20, false)
        assertEquals(listOf(SeriesGrouping("rss", "s", 20, false, 9)), lib.db.seriesGrouping().listAll())
    }

    @Test fun anOutOfRangeSizeIsCoerced() = runTest {
        val lib = testGraph()
        lib.seriesRepository.setGrouping("rss", "a", 1, false)
        lib.seriesRepository.setGrouping("rss", "b", 500, false)
        assertEquals(mapOf("a" to GroupSizeRange.first, "b" to GroupSizeRange.last), lib.db.seriesGrouping().listAll().associate { it.seriesId to it.blockSize })
    }

    @Test fun clearingGoesBackToNull() = runTest {
        val lib = testGraph()
        lib.seriesRepository.setGrouping("rss", "s", 15, false)
        lib.seriesRepository.grouping("rss", "s").test {
            assertEquals(15, awaitItem()?.blockSize)
            lib.seriesRepository.clearGrouping("rss", "s")
            assertNull(awaitItem())
        }
    }
}
