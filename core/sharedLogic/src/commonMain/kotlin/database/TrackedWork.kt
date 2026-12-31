package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.Flow

/** Which list a tracked work is in (docs/library.md); one to one with AniList's statuses. */
public enum class TrackStatus { CURRENT, PLANNED, COMPLETED, PAUSED, DROPPED, REPEATING }

/**
 * A series (or comic) in the user's tracking lists (docs/library.md), keyed like its subscription. [score] is 0-100, null when not rated.
 * [progress]: finished entries in history. [total] and [ongoing] are cached from the series. [startedOn] and [finishedOn] are ISO dates.
 * [tags]: the user's own tags (docs/backup.md), one per line ([tagList]).
 */
@Entity(tableName = "tracked", primaryKeys = ["source", "seriesId"])
public data class TrackedWork(
    val source: String,
    val seriesId: String,
    val type: ContentType,
    val title: String,
    val url: String = "",
    val poster: String? = null,
    val status: TrackStatus = TrackStatus.PLANNED,
    val score: Int? = null,
    val progress: Int = 0,
    val total: Int? = null,
    val ongoing: Boolean? = null,
    val repeats: Int = 0,
    val startedOn: String? = null,
    val finishedOn: String? = null,
    val notes: String = "",
    val addedAtMillis: Long,
    val updatedAtMillis: Long,
    @ColumnInfo(defaultValue = "") val tags: String = "",
)

/** [TrackedWork.tags] as a list. */
public val TrackedWork.tagList: List<String> get() = tags.split('\n').filter { it.isNotBlank() }

// why: a source joined to a work keeps the row it had, for when it is taken out again (ADR 0030)
private const val HOMES_ONLY = "NOT EXISTS (SELECT 1 FROM work_sources w WHERE w.source = t.source AND w.seriesId = t.seriesId AND NOT (w.homeSource = w.source AND w.homeSeriesId = w.seriesId))"

@Dao
public interface TrackedDao {
    /** The saved works, last updated first, each once ([HOMES_ONLY]). */
    @Query("SELECT t.* FROM tracked t WHERE $HOMES_ONLY ORDER BY t.updatedAtMillis DESC")
    public fun observe(): Flow<List<TrackedWork>>

    /** [observe], read once and in no order. */
    @Query("SELECT t.* FROM tracked t WHERE $HOMES_ONLY")
    public suspend fun works(): List<TrackedWork>

    /** The row of the work that the series is a source of. */
    @Query("SELECT * FROM tracked WHERE source = $HOME_SOURCE AND seriesId = $HOME_SERIES")
    public fun observeWork(source: String, seriesId: String): Flow<TrackedWork?>

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM tracked WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<TrackedWork>

    @Query("SELECT * FROM tracked WHERE source = :source AND seriesId IN (:seriesIds)")
    public suspend fun among(source: String, seriesIds: List<String>): List<TrackedWork>

    @Query("SELECT * FROM tracked")
    public suspend fun list(): List<TrackedWork>

    @Query("SELECT * FROM tracked WHERE source = :source AND seriesId = :seriesId")
    public fun observeOne(source: String, seriesId: String): Flow<TrackedWork?>

    @Query("SELECT * FROM tracked WHERE source = :source AND seriesId = :seriesId")
    public suspend fun get(source: String, seriesId: String): TrackedWork?

    @Query("SELECT EXISTS(SELECT 1 FROM tracked WHERE source = :source AND seriesId = :seriesId)")
    public suspend fun has(source: String, seriesId: String): Boolean

    @Upsert public suspend fun upsert(row: TrackedWork)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAll(rows: List<TrackedWork>)

    @Query("DELETE FROM tracked WHERE source = :source AND seriesId = :seriesId")
    public suspend fun delete(source: String, seriesId: String)

    @Query("DELETE FROM tracked")
    public suspend fun deleteAll()

    // why: the episode column holds EntryRef as JSON; keep '$.seriesId' in step with its field name. Imported reads count before they are applied (docs/backup.md)
    @Query("SELECT (SELECT COUNT(*) FROM history WHERE source = :source AND finished = 1 AND json_extract(episode, '$.seriesId') = :seriesId) + (SELECT COUNT(*) FROM pending_progress WHERE source = :source AND seriesId = :seriesId AND finished = 1)")
    public suspend fun finishedEntries(source: String, seriesId: String): Int

    /** Finished entries per series of [source], counted like [finishedEntries]; series with none are absent. */
    @Query("SELECT seriesId, SUM(n) AS n FROM (SELECT json_extract(episode, '\$.seriesId') AS seriesId, COUNT(*) AS n FROM history WHERE source = :source AND finished = 1 GROUP BY 1 UNION ALL SELECT seriesId, COUNT(*) AS n FROM pending_progress WHERE source = :source AND finished = 1 GROUP BY seriesId) WHERE seriesId IS NOT NULL GROUP BY seriesId")
    public suspend fun finishedEntriesBySeries(source: String): List<SeriesCount>
}

/** The finished entries [n] of one series, from [TrackedDao.finishedEntriesBySeries]. */
public data class SeriesCount(val seriesId: String, val n: Int)
