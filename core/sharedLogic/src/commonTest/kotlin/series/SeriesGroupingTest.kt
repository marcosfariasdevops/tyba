package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import androidx.room.execSQL
import androidx.room.useWriterConnection
import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SeriesGrouping
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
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

    /** The size of the work "s" and the names of its own volumes. */
    private suspend fun TestGraph.groups(): Pair<Int?, List<String>> = seriesRepository.grouping("rss", "s").first()?.blockSize to seriesRepository.customVolumes("rss", "s").first().map { it.title }

    @Test fun replacingTheOwnVolumesStoresTheSizeAndLeavesOtherWorksAlone() = runTest {
        val lib = testGraph()
        lib.seriesRepository.addCustomVolume("rss", "s", "Mine", 1.0, 5.0)
        lib.seriesRepository.addCustomVolume("rss", "t", "Other", 1.0, 5.0)
        lib.seriesRepository.replaceCustomVolumes("rss", "s", 20, true)
        assertEquals(20 to emptyList(), lib.groups())
        assertEquals(true, lib.seriesRepository.grouping("rss", "s").first()?.overSource)
        assertEquals(1, lib.seriesRepository.customVolumes("rss", "t").first().size)
    }

    @Test fun replacingTheOwnVolumesWithoutASizeGoesBackToTheSource() = runTest {
        val lib = testGraph()
        lib.seriesRepository.setGrouping("rss", "s", 15, true)
        lib.seriesRepository.addCustomVolume("rss", "s", "Mine", 1.0, 5.0)
        lib.seriesRepository.replaceCustomVolumes("rss", "s", null, false)
        assertEquals(null to emptyList(), lib.groups())
    }

    @Test fun theOwnVolumesStayUnlessTheirReplacementIsStoredWithThem() = runTest {
        val lib = testGraph()
        lib.seriesRepository.addCustomVolume("rss", "s", "Mine", 1.0, 5.0)
        for ((event, table) in listOf("INSERT" to "series_grouping", "DELETE" to "custom_volumes")) {
            lib.db.useWriterConnection { it.execSQL("CREATE TRIGGER stop BEFORE $event ON $table BEGIN SELECT RAISE(ABORT, 'stopped'); END") }
            assertFails { lib.seriesRepository.replaceCustomVolumes("rss", "s", 20, false) }
            assertEquals(null to listOf("Mine"), lib.groups(), "stopped at the $event on $table")
            lib.db.useWriterConnection { it.execSQL("DROP TRIGGER stop") }
        }
    }
}
