package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

public const val HISTORY_PAUSED: String = "history.paused"
public const val RESUME_MIN_MILLIS: Long = 10_000
public const val FINISHED_FRACTION: Double = 0.95

public fun isFinished(positionMillis: Long, durationMillis: Long?): Boolean =
    durationMillis != null && durationMillis > 0 && positionMillis >= durationMillis * FINISHED_FRACTION

public fun resumePositionOf(entry: HistoryEntry?): Long =
    if (entry == null || entry.finished || entry.positionMillis <= RESUME_MIN_MILLIS) 0 else entry.positionMillis

public fun Library.historyPaused(): Flow<Boolean> = db.settings().observe(HISTORY_PAUSED).map { it == "true" }

public suspend fun Library.setHistoryPaused(paused: Boolean) {
    if (paused) db.settings().put(Setting(HISTORY_PAUSED, "true")) else db.settings().delete(HISTORY_PAUSED)
}

/** Upserts the row for [item]; no-op while history is paused. Live: the row is kept (it shows in History) but position stays 0 and finished false. */
public suspend fun Library.recordProgress(item: PlayItem, positionMillis: Long, durationMillis: Long?, live: Boolean) {
    if (db.settings().get(HISTORY_PAUSED) == "true") return
    val pos = if (live) 0 else positionMillis
    db.history().upsert(
        HistoryEntry(
            item.source, item.itemId, item.type, item.title, item.url, item.creatorId, item.creatorName, item.thumbnail,
            pos, durationMillis, clock(), !live && isFinished(pos, durationMillis),
        ),
    )
}

public suspend fun Library.resumePosition(item: PlayItem): Long =
    if (item.type == ContentType.LIVE) 0 else resumePositionOf(db.history().get(item.source, item.itemId))

// shortcut: search filters in memory over the whole table; move to SQL LIKE if history grows past a few thousand rows
/** Newest first; [query] matches the title case-insensitively (blank = all). */
public fun Library.history(query: String = ""): Flow<List<HistoryEntry>> =
    db.history().observe().map { all -> if (query.isBlank()) all else all.filter { it.title.contains(query.trim(), ignoreCase = true) } }

public sealed interface HistoryDay {
    public data object Today : HistoryDay
    public data object Yesterday : HistoryDay
    public data class On(val date: LocalDate) : HistoryDay
}

public fun groupByDay(entries: List<HistoryEntry>, today: LocalDate, zone: ZoneId): List<Pair<HistoryDay, List<HistoryEntry>>> =
    entries.groupBy { e ->
        val d = Instant.ofEpochMilli(e.lastWatchedAtMillis).atZone(zone).toLocalDate()
        when (d) {
            today -> HistoryDay.Today
            today.minusDays(1) -> HistoryDay.Yesterday
            else -> HistoryDay.On(d)
        }
    }.toList()

/** "source/itemId" -> entry, for the feed's watched marks. */
public fun Library.watched(): Flow<Map<String, HistoryEntry>> =
    db.history().observe().map { all -> all.associateBy { "${it.source}/${it.itemId}" } }

public suspend fun Library.removeFromHistory(source: String, itemId: String): Unit = db.history().delete(source, itemId)

public suspend fun Library.clearHistory(): Unit = db.history().deleteAll()
