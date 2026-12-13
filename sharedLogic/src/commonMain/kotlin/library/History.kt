package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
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

/** Upserts the row for [item] and its other copies (docs/library.md); no-op while history is paused or off for the source. Live: the row is kept (it shows in History) but position stays 0 and finished false. */
public suspend fun Library.recordProgress(item: PlayItem, positionMillis: Long, durationMillis: Long?, live: Boolean) {
    val pos = if (live) 0 else positionMillis
    writeProgress(item, pos, durationMillis, !live && Progress.reached(item.type, pos, durationMillis))
}

/**
 * Records that [pageIndex] (0-based) of the [pageCount] pages of the comic chapter [item] was seen: the row's position and duration hold the
 * page and the count ([HistoryEntry.pageIndex]), and the chapter is finished once its last page has been seen. Same rules as [recordProgress].
 */
public suspend fun Library.recordPageProgress(item: PlayItem, pageIndex: Int, pageCount: Int) {
    val last = pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    writeProgress(item, last.toLong(), pageCount.toLong(), pageCount > 0 && Progress.reached(ContentType.COMIC, last.toLong(), pageCount.toLong()))
}

/** The page to open [item] on: the last one seen, or 0 for a chapter never opened or already finished. */
public suspend fun Library.resumePage(item: PlayItem): Int = db.history().get(item.source, item.itemId)?.progress?.resumePage ?: 0

/**
 * Records that the book entry [item] is open at text offset [offset] of its [length] (docs/reader.md): the row's position and duration hold
 * them ([HistoryEntry.textOffset]). [atEnd]: the end of the text is on screen, which finishes the entry. Same rules as [recordProgress].
 */
public suspend fun Library.recordBookProgress(item: PlayItem, offset: Int, length: Int, atEnd: Boolean) {
    val at = offset.coerceIn(0, (length - 1).coerceAtLeast(0)).toLong()
    writeProgress(item, at, length.toLong(), atEnd || (length > 0 && Progress.reached(ContentType.BOOK, at, length.toLong())))
}

/** The offset to open [item] at: the last one recorded, or 0 for an entry never opened or already finished. */
public suspend fun Library.resumeOffset(item: PlayItem): Int = db.history().get(item.source, item.itemId)?.progress?.resumeOffset ?: 0

private suspend fun Library.writeProgress(item: PlayItem, positionMillis: Long, durationMillis: Long?, finished: Boolean) {
    if (!recordsHistory(item.source)) return
    val (id, name) = thisDevice()
    val entry = HistoryEntry(
        item.source, item.itemId, item.type, item.title, item.url, item.creatorId, item.creatorName, item.thumbnail,
        positionMillis, durationMillis, clock(), finished, deviceId = id, deviceName = name, entry = item.entry, thumbnails = item.thumbnails, contentRating = item.contentRating,
    )
    val wasFinished = item.entry != null && db.history().get(item.source, item.itemId)?.finished == true
    db.history().upsert(entry)
    shareWithCopies(entry)
    trackAfterHistory(item, entry.finished && !wasFinished)
}

/** Where an item's parts stand: [index] (1-based, as in "Part 3 of 12") of [count], kind "parts"/"entries". */
public data class PartRef(val id: String, val index: Int, val count: Int, val kind: String)

/** No-op while history is paused or off for the source. Upserts the part's row and the item's history row (partId/index/count/kind set;
 *  finished = this is the last part and it is finished, so feeds show the whole item watched only at the end). */
public suspend fun Library.recordPartProgress(item: PlayItem, part: PartRef, positionMillis: Long, durationMillis: Long?) {
    if (!recordsHistory(item.source)) return
    val done = Progress.reached(item.type, positionMillis, durationMillis)
    val now = clock()
    val (id, name) = thisDevice()
    val wasFinished = item.entry != null && db.history().get(item.source, item.itemId)?.finished == true
    db.partProgress().upsert(PartProgress(item.source, item.itemId, part.id, positionMillis, durationMillis, done, now))
    db.history().upsert(
        HistoryEntry(
            item.source, item.itemId, item.type, item.title, item.url, item.creatorId, item.creatorName, item.thumbnail,
            positionMillis, durationMillis, now, done && part.index == part.count,
            part.id, part.index, part.count, part.kind, id, name, item.entry, thumbnails = item.thumbnails, contentRating = item.contentRating,
        ),
    )
    trackAfterHistory(item, done && part.index == part.count && !wasFinished)
}

/** partId -> progress for one item. */
public suspend fun Library.partProgress(source: String, itemId: String): Map<String, PartProgress> = db.partProgress().forItem(source, itemId).associateBy { it.partId }

public fun Library.observePartProgress(source: String, itemId: String): Flow<Map<String, PartProgress>> = db.partProgress().observeForItem(source, itemId).map { rows -> rows.associateBy { it.partId } }

/** The part to resume: the history row's partId; if that part is finished, the next id in [partIds]; null when there is no row or the id is gone. */
public suspend fun Library.resumePart(item: PlayItem, partIds: List<String>): String? {
    val id = db.history().get(item.source, item.itemId)?.partId ?: return null
    val i = partIds.indexOf(id)
    if (i < 0) return null
    return if (db.partProgress().get(item.source, item.itemId, id)?.finished == true) partIds.getOrElse(i + 1) { id } else id
}

/** Like resumePositionOf, for one part (the same rules as [Progress.resumeMillis]). */
public suspend fun Library.resumePartPosition(item: PlayItem, partId: String): Long = db.partProgress().get(item.source, item.itemId, partId)?.progress(item.type)?.resumeMillis ?: 0

public suspend fun Library.resumePosition(item: PlayItem): Long = (db.history().get(item.source, item.itemId)?.progress ?: Progress.none(item.type)).resumeMillis

// shortcut: search filters in memory over the whole table; move to SQL LIKE if history grows past a few thousand rows

/** Newest first; [query] matches the title case-insensitively (blank = all); [device] keeps the items it watched (docs/sync.md). */
public fun Library.history(query: String = "", device: DeviceFilter = DeviceFilter.All): Flow<List<HistoryEntry>> {
    val rows = gated(db.history().observe()).map { all -> if (query.isBlank()) all else all.filter { it.title.contains(query.trim(), ignoreCase = true) } }
    if (device == DeviceFilter.All) return rows
    return combine(rows, db.watchSessions().observeItemDevices()) { all, sessions -> filterHistory(all, sessions, device) }
}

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

/** "source/itemId" -> entry, for the feed's watched marks. */
public fun Library.watched(): Flow<Map<String, HistoryEntry>> = db.history().observe().map { all -> all.associateBy { "${it.source}/${it.itemId}" } }.distinctUntilChanged()

/** Marked by hand, so it counts even while history is paused: the item's row and its other copies' read finished, and the resume point goes. */
public suspend fun Library.markWatched(item: PlayItem) {
    val row = db.history().get(item.source, item.itemId)
    val timed = item.type.hasDuration
    // why: a comic's or a book's duration column is its page count or text length (docs/reader.md, docs/reader.md), never a length in seconds, and its position is the last page or the last character
    val duration = row?.durationMillis ?: if (timed) item.durationSeconds?.let { it * 1000 } else null
    val position = if (timed) duration ?: 0 else (duration?.minus(1) ?: 0).coerceAtLeast(0)
    val (id, name) = thisDevice()
    val entry = (row ?: HistoryEntry(item.source, item.itemId, item.type, item.title, item.url, item.creatorId, item.creatorName, item.thumbnail, lastWatchedAtMillis = clock(), entry = item.entry, thumbnails = item.thumbnails, contentRating = item.contentRating))
        .copy(positionMillis = position, durationMillis = duration, lastWatchedAtMillis = clock(), finished = true, deviceId = id, deviceName = name)
    db.history().upsert(entry)
    shareWithCopies(entry)
    trackAfterHistory(item, row?.finished != true)
}

/**
 * Takes the item and its video copies out of history and drops their resume points; an entry copy (ADR 0006) only loses its finished mark
 * and keeps its own position. The watch time stays in Stats.
 */
public suspend fun Library.markUnwatched(source: String, itemId: String) {
    val copies = db.matches().copiesOf(source, itemId)
    for (key in listOf(ItemKey(source, itemId)) + copies.filter { it.entry == null }.map { ItemKey(it.source, it.itemId) }) {
        val series = db.history().get(key.source, key.itemId)?.entry?.seriesId
        db.history().delete(key.source, key.itemId)
        db.partProgress().deleteForItem(key.source, key.itemId)
        if (series != null) recountTracked(key.source, series)
    }
    for (c in copies) {
        val ref = c.entry ?: continue
        val row = db.history().get(c.source, c.itemId)?.takeIf { it.finished } ?: continue
        db.history().upsert(row.copy(finished = false))
        recountTracked(c.source, ref.seriesId)
    }
}

public suspend fun Library.removeFromHistory(source: String, itemId: String) {
    db.history().delete(source, itemId)
    db.partProgress().deleteForItem(source, itemId)
    db.watchSessions().deleteForItem(source, itemId)
}

public suspend fun Library.clearHistory() {
    db.history().deleteAll()
    db.partProgress().deleteAll()
    db.watchSessions().deleteAll()
}
