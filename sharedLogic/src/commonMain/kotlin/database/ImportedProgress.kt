package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** A read mark or page from an imported backup (docs/backup.md), waiting for the work's chapter list to name its item. [chapterUrl] is [chapterPath] of the chapter's link; [number] null when unknown; [page] 0-based, 0 when none, and for a video the position in milliseconds; [section] the season or volume of a mark that a source taken out of a work left (ADR 0030), null when unknown. */
@Entity(tableName = "pending_progress", primaryKeys = ["source", "seriesId", "chapterUrl"])
public data class PendingProgress(
    val source: String,
    val seriesId: String,
    val chapterUrl: String,
    val number: Double?,
    val title: String,
    val finished: Boolean,
    val page: Int,
    val addedAtMillis: Long,
    val section: Int? = null,
)

/** A tracker's own record of a tracked work, kept as the import found it (docs/backup.md) for tracker sync (#182). [status] is the tracker's own code; [startedOn] and [finishedOn] ISO dates. */
@Entity(tableName = "tracker_records", primaryKeys = ["source", "seriesId", "service"])
public data class TrackerRecord(
    val source: String,
    val seriesId: String,
    val service: String,
    val remoteId: String,
    val libraryId: Long?,
    val title: String,
    val url: String,
    val status: Int,
    val score: Double,
    val chaptersRead: Double,
    val totalChapters: Int,
    val startedOn: String?,
    val finishedOn: String?,
    val updatedAtMillis: Long,
)

@Dao
public interface PendingProgressDao {
    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM pending_progress WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<PendingProgress>

    @Query("SELECT * FROM pending_progress")
    public suspend fun list(): List<PendingProgress>

    @Query("SELECT * FROM pending_progress WHERE source = :source AND seriesId = :seriesId")
    public suspend fun forWork(source: String, seriesId: String): List<PendingProgress>

    /** The rows of every source of the home's work. */
    @Query("SELECT p.* FROM work_sources w JOIN pending_progress p ON p.source = w.source AND p.seriesId = w.seriesId WHERE w.homeSource = :homeSource AND w.homeSeriesId = :homeSeriesId")
    public suspend fun ofWork(homeSource: String, homeSeriesId: String): List<PendingProgress>

    /** The rows of every source of the work that the series is a source of. */
    @Query("SELECT p.* FROM $WORK_SERIES w JOIN pending_progress p ON p.source = w.source AND p.seriesId = w.seriesId")
    public suspend fun ofAnySource(source: String, seriesId: String): List<PendingProgress>

    @Query("SELECT EXISTS(SELECT 1 FROM pending_progress WHERE source = :source AND seriesId = :seriesId)")
    public suspend fun hasAny(source: String, seriesId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertIgnore(rows: List<PendingProgress>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAll(rows: List<PendingProgress>)

    @Delete public suspend fun delete(rows: List<PendingProgress>)

    @Query("DELETE FROM pending_progress WHERE source = :source AND seriesId = :seriesId")
    public suspend fun deleteForWork(source: String, seriesId: String)

    @Query("DELETE FROM pending_progress")
    public suspend fun deleteAll()
}

@Dao
public interface TrackerRecordDao {
    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM tracker_records WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<TrackerRecord>

    @Query("SELECT * FROM tracker_records WHERE source = :source AND seriesId IN (:seriesIds)")
    public suspend fun among(source: String, seriesIds: List<String>): List<TrackerRecord>

    @Query("SELECT * FROM tracker_records")
    public suspend fun list(): List<TrackerRecord>

    @Query("SELECT * FROM tracker_records WHERE source = :source AND seriesId = :seriesId")
    public suspend fun forWork(source: String, seriesId: String): List<TrackerRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun upsertAll(rows: List<TrackerRecord>)

    @Query("DELETE FROM tracker_records WHERE source = :source AND seriesId = :seriesId")
    public suspend fun deleteForWork(source: String, seriesId: String)

    @Query("DELETE FROM tracker_records")
    public suspend fun deleteAll()
}
