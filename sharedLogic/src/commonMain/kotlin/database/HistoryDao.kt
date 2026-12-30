package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.RESUME_MIN_LENGTH_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.RESUME_MIN_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.SeenDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.FILM_PREFIX
import kotlinx.coroutines.flow.Flow

/** What a card's [io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemStatus] reads of a history row. */
public data class HistoryStatusRow(val source: String, val itemId: String, val type: ContentType, val positionMillis: Long, val durationMillis: Long?, val finished: Boolean)

/** A channel's newest watch time. */
public data class ChannelWatch(val source: String, val creatorId: String, val lastWatchedAtMillis: Long)

/** When a downloaded item was last watched. */
public data class DownloadWatch(val source: String, val itemId: String, val lastWatchedAtMillis: Long)

/** How many history entries of [type], in a series or not ([series]), were last opened at or after a time, for Automatic (docs/library.md). */
public data class HistoryTypeCount(val type: ContentType, val series: Boolean, val items: Int)

/** The [entry] of one saved work opened last, at [openedAtMillis], from any source of the work, which is saved as [workSeriesId] of [workSource]. */
public data class LastOpened(@Embedded val entry: HistoryEntry, val openedAtMillis: Long, val workSource: String, val workSeriesId: String)

/** What history holds of one entry of a work, for counting. */
public data class HistoryMark(val source: String, val itemId: String, @ColumnInfo("episode") val entry: EntryRef, val title: String, val finished: Boolean)

/** A comic chapter that was read or begun; [page] is the one last seen, 0-based. */
public data class ReadChapter(val source: String, val itemId: String, @ColumnInfo("episode") val entry: EntryRef, val title: String, val url: String, @ColumnInfo("positionMillis") val page: Long, val finished: Boolean)

/** An age rating that history holds for an entry of a saved work. */
public data class WorkRating(val source: String, val seriesId: String, val contentRating: ContentRating?)

@Dao
public interface HistoryDao {
    @Query("SELECT source, itemId, type, positionMillis, durationMillis, finished FROM history")
    public fun observeStatus(): Flow<List<HistoryStatusRow>>

    /** Each content type's count of history entries last opened at or after [since], series apart, for Automatic (docs/library.md). */
    @Query("SELECT f.type AS type, $SERIES_ROW AS series, COUNT(*) AS items FROM history f WHERE f.lastWatchedAtMillis >= :since GROUP BY f.type, series")
    public fun observeTypeCountsSince(since: Long): Flow<List<HistoryTypeCount>>

    /** A cheap signal on every history write, so readers that filter by a time re-read it with the current clock. */
    @Query("SELECT COUNT(*) FROM history")
    public fun observeCount(): Flow<Int>

    @Query("SELECT source, creatorId, MAX(lastWatchedAtMillis) AS lastWatchedAtMillis FROM history WHERE creatorId IS NOT NULL GROUP BY source, creatorId")
    public fun observeChannelWatches(): Flow<List<ChannelWatch>>

    /** As [observeChannelWatches], by the series an entry is of. */
    @Query("SELECT source, json_extract(episode, '$.seriesId') AS creatorId, MAX(lastWatchedAtMillis) AS lastWatchedAtMillis FROM history WHERE episode IS NOT NULL GROUP BY 1, 2")
    public fun observeSeriesWatches(): Flow<List<ChannelWatch>>

    @Query("SELECT h.source, h.itemId, h.lastWatchedAtMillis FROM history h JOIN downloads d ON d.source = h.source AND d.itemId = h.itemId")
    public suspend fun downloadWatches(): List<DownloadWatch>

    @Query("SELECT * FROM history ORDER BY lastWatchedAtMillis DESC")
    public fun observe(): Flow<List<HistoryEntry>>

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM history WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<HistoryEntry>

    @Query("SELECT * FROM history WHERE source = :source AND itemId IN (:itemIds)")
    public suspend fun among(source: String, itemIds: List<String>): List<HistoryEntry>

    @Query("SELECT * FROM history ORDER BY lastWatchedAtMillis DESC")
    public suspend fun list(): List<HistoryEntry>

    @Query("SELECT * FROM history WHERE source = :source AND itemId = :itemId")
    public suspend fun get(source: String, itemId: String): HistoryEntry?

    @Query("SELECT * FROM history WHERE source = :source AND itemId IN (:itemIds)")
    public fun observeOf(source: String, itemIds: List<String>): Flow<List<HistoryEntry>>

    @Upsert public suspend fun upsert(entry: HistoryEntry)

    // why: the newest row of each device names it, so a removed device keeps its last known name
    @Query(
        "SELECT deviceId, deviceName, MAX(atMillis) AS atMillis FROM (SELECT deviceId, deviceName, lastWatchedAtMillis AS atMillis FROM history " +
            "UNION ALL SELECT deviceId, deviceName, endedAtMillis AS atMillis FROM watch_sessions) GROUP BY deviceId",
    )
    public fun observeDevices(): Flow<List<SeenDevice>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAll(entries: List<HistoryEntry>)

    // why: the episode column holds EntryRef as JSON; keep '$.seriesId' in step with its field name

    @Query("SELECT * FROM history WHERE source = :source AND json_extract(episode, '$.seriesId') = :seriesId ORDER BY lastWatchedAtMillis DESC LIMIT 1")
    public fun observeLastOfSeries(source: String, seriesId: String): Flow<HistoryEntry?>

    /** The entry opened last of the work that the series is a source of, on any of its sources. */
    @Query("SELECT h.* FROM $WORK_SERIES w CROSS JOIN history h ON h.source = w.source AND json_extract(h.episode, '$.seriesId') = w.seriesId ORDER BY h.lastWatchedAtMillis DESC LIMIT 1")
    public fun observeLastOfWork(source: String, seriesId: String): Flow<HistoryEntry?>

    /** The history of the work that the series is a source of, on all of its sources. */
    @Query("SELECT h.* FROM $WORK_SERIES w CROSS JOIN history h ON h.source = w.source AND json_extract(h.episode, '$.seriesId') = w.seriesId")
    public fun observeOfWork(source: String, seriesId: String): Flow<List<HistoryEntry>>

    /** The newest address the entries of a work were opened by; null when none has one. */
    @Query("SELECT url FROM history WHERE source = :source AND json_extract(episode, '$.seriesId') = :seriesId AND url != '' ORDER BY lastWatchedAtMillis DESC LIMIT 1")
    public fun observeAddressOfSeries(source: String, seriesId: String): Flow<String?>

    // why: SQLite fills h.* from the row that holds the only MAX; the CROSS JOIN reads history once and finds each saved work by its key
    // why: the episode column holds EntryRef as JSON; keep '$.seriesId' in step with its field name

    /** The entry opened last of each saved work that was started and is not completed (docs/library.md). */
    @Query(
        "SELECT h.*, MAX(h.lastWatchedAtMillis) AS openedAtMillis, t.source AS workSource, t.seriesId AS workSeriesId FROM history h LEFT JOIN work_sources w ON w.source = h.source AND w.seriesId = json_extract(h.episode, '$.seriesId') " +
            "CROSS JOIN tracked t ON t.source = COALESCE(w.homeSource, h.source) AND t.seriesId = COALESCE(w.homeSeriesId, json_extract(h.episode, '$.seriesId')) " +
            "WHERE h.episode IS NOT NULL AND t.status IN ('CURRENT', 'REPEATING', 'PAUSED', 'DROPPED') GROUP BY t.source, t.seriesId",
    )
    public fun observeLastOpened(): Flow<List<LastOpened>>

    // why: the episode column holds EntryRef as JSON; keep '$.seriesId' in step with its field name
    // why: a song heard once is an unfinished row too, so what surely has no place to resume is left out here; continueItems applies the exact rule

    /** The unfinished music, podcasts and audiobooks that belong to no saved work and may have a place to resume, the last opened first (docs/library.md). */
    @Query(
        "SELECT * FROM history WHERE finished = 0 AND type IN ('MUSIC', 'PODCAST', 'AUDIOBOOK') AND (partIndex > 1 OR (partCount > 1 AND positionMillis > 0) OR " +
            "(positionMillis > $RESUME_MIN_MILLIS AND (durationMillis IS NULL OR durationMillis <= 0 OR durationMillis >= $RESUME_MIN_LENGTH_MILLIS))) AND (episode IS NULL OR NOT EXISTS (" +
            "SELECT 1 FROM tracked t WHERE " +
            "t.source = COALESCE((SELECT w.homeSource FROM work_sources w WHERE w.source = history.source AND w.seriesId = json_extract(history.episode, '$.seriesId')), history.source) AND " +
            "t.seriesId = COALESCE((SELECT w.homeSeriesId FROM work_sources w WHERE w.source = history.source AND w.seriesId = json_extract(history.episode, '$.seriesId')), json_extract(history.episode, '$.seriesId')))) ORDER BY lastWatchedAtMillis DESC",
    )
    public fun observeUnsavedListening(): Flow<List<HistoryEntry>>

    // why: the CROSS JOIN reads history once and finds each saved work by its key; keep '$.seriesId' in step with EntryRef's field name

    /** Every rating history holds for the entries of each saved work. */
    @Query(
        "SELECT DISTINCT t.source, t.seriesId, h.contentRating FROM history h LEFT JOIN work_sources w ON w.source = h.source AND w.seriesId = json_extract(h.episode, '$.seriesId') " +
            "CROSS JOIN tracked t ON t.source = COALESCE(w.homeSource, h.source) AND t.seriesId = COALESCE(w.homeSeriesId, json_extract(h.episode, '$.seriesId')) " +
            "WHERE h.episode IS NOT NULL AND h.contentRating IS NOT NULL",
    )
    public fun observeSavedRatings(): Flow<List<WorkRating>>

    // why: the id of a film's row holds the item's own, which finds the history row by its key

    /** The rows of the films saved in the library (docs/library.md). */
    @Query("SELECT h.* FROM tracked t JOIN history h ON h.source = t.source AND h.itemId = substr(t.seriesId, length('$FILM_PREFIX') + 1) WHERE t.seriesId LIKE '$FILM_PREFIX%'")
    public fun observeSavedFilms(): Flow<List<HistoryEntry>>

    /** The row [deviceId] wrote last: what this device opened most recently, never a row sync brought from another one. */
    @Query("SELECT * FROM history WHERE deviceId = :deviceId ORDER BY lastWatchedAtMillis DESC LIMIT 1")
    public fun observeLatestOf(deviceId: String): Flow<HistoryEntry?>

    @Query("SELECT * FROM history WHERE source = :source AND json_extract(episode, '$.seriesId') = :seriesId")
    public fun observeOfSeries(source: String, seriesId: String): Flow<List<HistoryEntry>>

    // why: the episode column holds EntryRef as JSON; keep '$.seriesId' in step with its field name

    /** What history holds of the entries of every source of the home's work. */
    @Query(
        "SELECT h.source, h.itemId, h.episode, h.title, h.finished FROM work_sources w CROSS JOIN history h ON h.source = w.source AND json_extract(h.episode, '$.seriesId') = w.seriesId " +
            "WHERE w.homeSource = :homeSource AND w.homeSeriesId = :homeSeriesId",
    )
    public suspend fun marksOfWork(homeSource: String, homeSeriesId: String): List<HistoryMark>

    /** The finished entries of every source of the work that the series is a source of. */
    @Query("SELECT h.source, h.itemId, h.episode, h.title, h.finished FROM $WORK_SERIES w CROSS JOIN history h ON h.source = w.source AND h.finished = 1 AND json_extract(h.episode, '$.seriesId') = w.seriesId")
    public suspend fun finishedOfAnySource(source: String, seriesId: String): List<HistoryMark>

    /** The chapters read or begun of every comic. */
    @Query("SELECT source, itemId, episode, title, url, positionMillis, finished FROM history WHERE type = 'COMIC' AND episode IS NOT NULL AND (finished = 1 OR positionMillis > 0)")
    public suspend fun readChapters(): List<ReadChapter>

    /** The finished entries of every source of a work, as [marksOfWork] gives them. */
    @Query(
        "SELECT h.source, h.itemId, h.episode, h.title, h.finished FROM history h CROSS JOIN work_sources w ON w.source = h.source AND w.seriesId = json_extract(h.episode, '$.seriesId') " +
            "WHERE h.finished = 1",
    )
    public fun observeFinishedOfWorks(): Flow<List<HistoryMark>>

    // why: the episode column holds EntryRef as JSON; keep '$.seriesId' and '$.number' in step with its field names

    /** The rows of [source]'s series [seriesId] numbered [number], in any section. */
    @Query("SELECT * FROM history WHERE source = :source AND json_extract(episode, '$.seriesId') = :seriesId AND json_extract(episode, '$.number') = :number")
    public suspend fun ofNumber(source: String, seriesId: String, number: Double): List<HistoryEntry>

    @Query("DELETE FROM history WHERE source = :source AND itemId = :itemId")
    public suspend fun delete(source: String, itemId: String)

    @Query("DELETE FROM history")
    public suspend fun deleteAll()

    @Query("SELECT itemId FROM history WHERE source = :source")
    public suspend fun itemIds(source: String): List<String>

    @Query("SELECT DISTINCT source FROM history")
    public suspend fun sources(): List<String>

    /** The time of the row opened longest ago; null when there is none. */
    @Query("SELECT MIN(lastWatchedAtMillis) FROM history")
    public suspend fun oldest(): Long?

    @Query("DELETE FROM history WHERE source = :source AND lastWatchedAtMillis < :before")
    public suspend fun deleteOlderThan(source: String, before: Long): Int

    @Query("DELETE FROM history WHERE source = :source")
    public suspend fun deleteForSource(source: String)
}
