package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus

public const val HISTORY_PAUSED: String = "history.paused"
internal const val RESUME_MIN_MILLIS: Long = 10_000
internal const val FINISHED_FRACTION: Double = 0.95

// why: a resume point in the closing credits or a few seconds into a song is never where the user wants to be; past these an item starts over
internal const val RESUME_MIN_LENGTH_MILLIS: Long = 5 * 60_000
internal const val RESUME_MAX_FRACTION: Double = 0.9

public fun resumePositionOf(entry: HistoryEntry?): Long = entry?.progress?.resumeMillis ?: 0

public val HistoryPausedPref: Pref<Boolean> = boolPref(HISTORY_PAUSED, PrefScope.SYNCED, false)

/** Where an item's parts stand: [index] (1-based, as in "Part 3 of 12") of [count], kind "parts"/"entries". */
public data class PartRef(val id: String, val index: Int, val count: Int, val kind: String)

public sealed interface HistoryDay {
    public data object Today : HistoryDay
    public data object Yesterday : HistoryDay
    public data class On(val date: LocalDate) : HistoryDay
}

public fun <T> groupByDay(entries: List<T>, today: LocalDate, zone: TimeZone, millis: (T) -> Long): List<Pair<HistoryDay, List<T>>> = entries.groupBy { e ->
    val d = localDateOf(millis(e), zone)
    when (d) {
        today -> HistoryDay.Today
        today.minus(1, DateTimeUnit.DAY) -> HistoryDay.Yesterday
        else -> HistoryDay.On(d)
    }
}.toList()

/** One row of History (#252): one entry, or a run of chapters of one comic read one after another. */
public sealed interface HistoryRow {
    /** The newest entry: what the row opens and whose progress it shows. */
    public val latest: HistoryEntry

    public data class Single(val entry: HistoryEntry) : HistoryRow {
        override val latest: HistoryEntry get() = entry
    }

    /** Two or more comic chapters of one series on one source, adjacent in time, newest first. */
    public data class Run(val entries: List<HistoryEntry>) : HistoryRow {
        override val latest: HistoryEntry get() = entries.first()
    }
}

/** [rows] (newest first, one day) with each stretch of adjacent comic rows of the same source and series made one [HistoryRow.Run]; everything else stays a [HistoryRow.Single], in order. */
public fun collapseRuns(rows: List<HistoryEntry>): List<HistoryRow> {
    val out = mutableListOf<HistoryRow>()
    var run = emptyList<HistoryEntry>()
    fun flush() {
        when (run.size) {
            0 -> {}
            1 -> out += HistoryRow.Single(run.first())
            else -> out += HistoryRow.Run(run)
        }
        run = emptyList()
    }
    for (e in rows) {
        val ref = e.entry
        if (!e.type.readable || ref == null) {
            flush()
            out += HistoryRow.Single(e)
            continue
        }
        val prev = run.lastOrNull()
        if (prev != null && (prev.source != e.source || prev.entry?.seriesId != ref.seriesId)) flush()
        run += e
    }
    flush()
    return out
}
