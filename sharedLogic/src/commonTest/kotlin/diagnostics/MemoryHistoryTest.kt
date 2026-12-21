package io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.exists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class MemoryHistoryTest {
    private val file = tempDirectory("memory") / "diagnostics/memory.log"
    private val path = file
    private var now = Instant.parse("2026-11-23T10:00:00Z")
    private fun tick(seconds: Long = 10) {
        now = now + seconds.seconds
    }

    @Test fun samplesAndMarkersOutliveAReopenInOrder() {
        val h = MemoryHistory(path, clock = { now })
        h.mark(APP_START)
        tick()
        h.add(mapOf("rss" to 500_000L, THREADS to 90L))
        tick()
        h.mark("playback   opened\nnow")
        val again = MemoryHistory(path, clock = { now }).entries()
        assertEquals(3, again.size)
        assertEquals(HistoryEntry.Sample(Instant.parse("2026-11-23T10:00:10Z"), mapOf("rss" to 500_000L, THREADS to 90L)), again[1])
        assertEquals("playback opened now", (again[2] as HistoryEntry.Event).text)
    }

    @Test fun keepsOnlyTheNewestEntriesAndTheFileFollows() {
        val h = MemoryHistory(path, keep = 8, clock = { now })
        repeat(30) {
            tick()
            h.add(mapOf("rss" to it.toLong()))
        }
        assertEquals((22..29).map { it.toLong() }, h.entries().map { (it as HistoryEntry.Sample).values.getValue("rss") })
        val lines = file.readText().lines().let { if (it.isNotEmpty() && it.last().isEmpty()) it.dropLast(1) else it }
        assertTrue(lines.size <= 10, "${lines.size} lines on disk")
        assertEquals(h.entries(), MemoryHistory(path, keep = 8).entries())
    }

    @Test fun clearEmptiesTheHistoryAndTheFile() {
        val h = MemoryHistory(path, clock = { now })
        h.add(mapOf("rss" to 1L))
        h.clear()
        assertTrue(h.entries().isEmpty())
        assertTrue(MemoryHistory(path).entries().isEmpty())
    }

    @Test fun aBrokenLineIsSkipped() {
        file.parent!!.mkdirs()
        file.writeText("s 1000 rss=5\ngarbage\ns x rss=1\ne 2000 note\n")
        assertEquals(2, MemoryHistory(path).entries().size)
    }

    @Test fun procStatusGivesResidentPartsPeakSwapAndThreads() {
        val text = "Name:\tjava\nVmHWM:\t 1300000 kB\nVmRSS:\t 1200000 kB\nRssAnon:\t 900000 kB\nRssFile:\t 250000 kB\nRssShmem:\t 50000 kB\nVmSwap:\t 0 kB\nThreads:\t240\n"
        assertEquals(
            mapOf("rss" to 1_200_000L, "anon" to 900_000L, "file" to 250_000L, "shmem" to 50_000L, "peak" to 1_300_000L, "swap" to 0L, THREADS to 240L),
            parseProcStatus(text),
        )
    }

    @Test fun nmtSummaryGivesTheTotalAndTheCategoriesOfAtLeastAMegabyte() {
        val text = """
            Native Memory Tracking:

            Total: reserved=2345678KB, committed=345678KB
                   malloc: 12345KB #23456

            -                 Java Heap (reserved=786432KB, committed=49152KB)
                                        (mmap: reserved=786432KB, committed=49152KB, at peak)

            -                     Class (reserved=1048576KB, committed=8000KB)
            -                    Symbol (reserved=900KB, committed=900KB)
        """.trimIndent()
        assertEquals(mapOf("nmt" to 345_678L, "nmt.java-heap" to 49_152L, "nmt.class" to 8_000L), parseNmtSummary(text))
    }

    @Test fun theReportCoversThisRunWithEachMarkersJumpAndAMinuteTimeline() {
        val h = MemoryHistory(path, clock = { now })
        h.mark(APP_START)
        tick()
        h.add(mapOf("rss" to 2_000_000L))
        h.mark(APP_START)
        tick()
        h.add(mapOf("rss" to 500 * 1024L, "heap" to 60 * 1024L))
        tick()
        h.mark("playback opened")
        tick()
        h.add(mapOf("rss" to 700 * 1024L, "heap" to 64 * 1024L))
        tick()
        h.add(mapOf("rss" to 850 * 1024L, "heap" to 62 * 1024L))
        val report = memoryReport(h.entries(), mapOf("render" to "SOFTWARE_FAST"), now, TimeZone.UTC)
        assertTrue("render: SOFTWARE_FAST" in report, report)
        assertTrue("3 samples" in report, report)
        assertTrue(Regex("""rss\s+850\s+500\s+850\s+10:00:50""").containsMatchIn(report), report)
        assertTrue(Regex("""10:00:30\s+playback opened\s+500 -> 850 \(\+350\)""").containsMatchIn(report), report)
        assertTrue(Regex("""10:00\s+850\s+62""").containsMatchIn(report), report)
        assertTrue("1953" !in report, "the previous run's 2 GB stays out: $report")
    }

    @Test fun aMarkersJumpEndsAtTheNextMarker() {
        val h = MemoryHistory(path, clock = { now })
        h.mark(APP_START)
        tick()
        h.add(mapOf("rss" to 100 * 1024L))
        tick()
        h.mark("screen feed")
        tick()
        h.add(mapOf("rss" to 300 * 1024L))
        tick()
        h.mark("playback opened")
        tick()
        h.add(mapOf("rss" to 900 * 1024L))
        val report = memoryReport(h.entries(), emptyMap(), now, TimeZone.UTC)
        assertTrue(Regex("""screen feed\s+100 -> 300 \(\+200\)""").containsMatchIn(report), report)
        assertTrue(Regex("""playback opened\s+300 -> 900 \(\+600\)""").containsMatchIn(report), report)
    }

    @Test fun theTimelineShowsSwapAndTheResidentPlusSwapped() {
        val h = MemoryHistory(path, clock = { now })
        h.mark(APP_START)
        tick()
        h.add(mapOf("rss" to 600 * 1024L, "swap" to 300 * 1024L))
        val report = memoryReport(h.entries(), emptyMap(), now, TimeZone.UTC)
        assertTrue(Regex("""time\s+rss\s+swap\s+rss\+swap""").containsMatchIn(report), report)
        assertTrue(Regex("""10:00\s+600\s+300\s+900""").containsMatchIn(report), report)
    }

    @Test fun theExportAddsEveryLineOfTheHistory() {
        val h = MemoryHistory(path, clock = { now })
        h.mark(APP_START)
        tick()
        h.add(mapOf("rss" to 1024L))
        val out = memoryExport(h.entries(), emptyMap(), now)
        assertTrue(out.endsWith("e ${Instant.parse("2026-11-23T10:00:00Z").toEpochMilliseconds()} app start\ns ${now.toEpochMilliseconds()} rss=1024\n"), out)
    }

    @Test fun writesGoThroughTheWriterInOrderAndTheEntriesAreKeptMeanwhile() {
        val queued = ArrayDeque<() -> Unit>()
        val h = MemoryHistory(path, clock = { now }, writer = { queued.addLast(it) })
        h.mark(APP_START)
        tick()
        h.add(mapOf("rss" to 1L))
        assertEquals(2, h.entries().size)
        assertTrue(!file.exists(), "nothing is written on the calling thread")
        while (queued.isNotEmpty()) queued.removeFirst()()
        assertEquals(h.entries(), MemoryHistory(path).entries())
        h.clear()
        assertTrue(file.exists(), "clear deletes through the writer too")
        while (queued.isNotEmpty()) queued.removeFirst()()
        assertTrue(!file.exists())
    }
}
