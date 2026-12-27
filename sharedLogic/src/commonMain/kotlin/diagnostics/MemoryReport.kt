package io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics

import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.format.DateTimeFormat
import kotlinx.datetime.format.char
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val clockTime = LocalDateTime.Format {
    hour()
    char(':')
    minute()
    char(':')
    second()
}
private val minuteTime = LocalDateTime.Format {
    hour()
    char(':')
    minute()
}

/** The entries since the last [APP_START] marker: the run that is going on. */
public fun currentSession(entries: List<HistoryEntry>): List<HistoryEntry> {
    val start = entries.indexOfLast { it is HistoryEntry.Event && it.text.startsWith(APP_START) }
    return if (start < 0) entries else entries.subList(start, entries.size)
}

private const val FOOTPRINT = "rss+swap"

private fun withFootprint(v: Map<String, Long>): Map<String, Long> {
    val rss = v["rss"] ?: return v
    val swap = v["swap"] ?: return v
    return v + (FOOTPRINT to rss + swap)
}

private fun mb(kb: Long) = ((kb + 512) / 1024).toString()
private fun shown(key: String, v: Long) = if (key == THREADS) v.toString() else mb(v)

/**
 * A text short enough to paste into an issue: the [environment], the current session's figures (now, min, max), each marker with the
 * resident size before it and the most until the next marker (at most a minute), then one row a minute for the last [timelineMinutes],
 * with swap beside the resident size since a swapped-out page has left the resident figure without being freed.
 */
public fun memoryReport(
    entries: List<HistoryEntry>,
    environment: Map<String, String>,
    now: Instant,
    zone: TimeZone = systemTimeZone(),
    timelineMinutes: Int = 90,
): String = buildString {
    fun t(i: Instant, f: DateTimeFormat<LocalDateTime>) = i.toLocalDateTime(zone).format(f)
    appendLine("tyba memory report")
    appendLine("time: $now")
    environment.forEach { (k, v) -> appendLine("$k: $v") }
    val session = currentSession(entries)
    val samples = session.filterIsInstance<HistoryEntry.Sample>()
    appendLine()
    if (samples.isEmpty()) {
        appendLine("no samples yet")
        return@buildString
    }
    val first = samples.first().time
    val minutes = (samples.last().time - first).inWholeMinutes
    appendLine("session: since ${t(first, clockTime)} ($minutes min, ${samples.size} samples); values in MB, threads as a count")
    val keys = samples.flatMap { it.values.keys }.distinct()
    val width = maxOf(12, keys.maxOf { it.length } + 1)
    appendLine("key".padEnd(width) + "now".padStart(7) + "min".padStart(7) + "max".padStart(7) + "  max at")
    keys.forEach { k ->
        val has = samples.filter { k in it.values }
        val max = has.maxBy { it.values.getValue(k) }
        val current = samples.last().values[k]?.let { shown(k, it) } ?: "-"
        appendLine(k.padEnd(width) + current.padStart(7) + shown(k, has.minOf { it.values.getValue(k) }).padStart(7) + shown(k, max.values.getValue(k)).padStart(7) + "  " + t(max.time, clockTime))
    }
    val events = session.filterIsInstance<HistoryEntry.Event>()
    if (events.isNotEmpty()) {
        appendLine()
        appendLine("markers (rss MB before, most until the next marker, at most 1 min)")
        events.forEach { e ->
            val before = samples.lastOrNull { it.time <= e.time }?.values?.get("rss")
            val minute = e.time + 60.seconds
            val end = events.firstOrNull { it.time > e.time && it.time < minute }?.time ?: minute
            val after = samples.filter { it.time > e.time && it.time <= end }.mapNotNull { it.values["rss"] }.maxOrNull()
            val change = when {
                before != null && after != null -> "${mb(before)} -> ${mb(after)} (${if (after >= before) "+" else "-"}${mb(kotlin.math.abs(after - before))})"
                before != null -> mb(before)
                else -> ""
            }
            appendLine("${t(e.time, clockTime)}  ${e.text.take(60).padEnd(40)}  $change")
        }
    }
    val withTotal = samples.map { s -> s.copy(values = withFootprint(s.values)) }
    val columns = listOf("rss", "swap", FOOTPRINT, "anon", "file", "heap", THREADS, "pss", "native-heap", "graphics", "nmt", "outside-jvm", "private")
        .filter { c -> withTotal.any { c in it.values } }
    val from = samples.last().time - timelineMinutes.minutes
    val rows = withTotal.filter { it.time >= from }.groupBy { t(it.time, minuteTime) }
    appendLine()
    appendLine("timeline (largest $FOOTPRINT in each minute, last $timelineMinutes min)")
    appendLine("time  " + columns.joinToString("") { it.padStart(9) })
    rows.forEach { (minute, group) ->
        val top = group.maxBy { it.values[FOOTPRINT] ?: it.values["rss"] ?: it.values["pss"] ?: 0 }
        appendLine(minute.padEnd(6) + columns.joinToString("") { c -> (top.values[c]?.let { shown(c, it) } ?: "-").padStart(9) })
    }
}

/** Everything kept, for a file: the report, then every entry of the history as written on disk. */
public fun memoryExport(entries: List<HistoryEntry>, environment: Map<String, String>, now: Instant): String = memoryReport(entries, environment, now, timelineMinutes = 24 * 60) + "\nhistory (s: epoch ms, key=KB; e: marker)\n" + entries.joinToString("\n") { lineOf(it) } + "\n"
