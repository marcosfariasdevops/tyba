package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import kotlin.math.abs

/** A read mark or page from an imported backup (docs/backup.md), waiting for the work's chapter list to name its item. [chapterUrl] is [chapterPath] of the chapter's link; [number] null when unknown; [page] 0-based, 0 when none. */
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
    @Query("SELECT * FROM pending_progress")
    public suspend fun list(): List<PendingProgress>

    @Query("SELECT * FROM pending_progress WHERE source = :source AND seriesId = :seriesId")
    public suspend fun forWork(source: String, seriesId: String): List<PendingProgress>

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

/** Each of [pending] with the item of [items] it names: by chapter link first, then by number when exactly one item not yet matched has it. */
internal fun matchPending(pending: List<PendingProgress>, items: List<Item>): List<Pair<PendingProgress, Item>> {
    val taken = mutableSetOf<Item>()
    val out = mutableListOf<Pair<PendingProgress, Item>>()
    val rest = mutableListOf<PendingProgress>()
    for (p in pending) {
        val hit = items.firstOrNull { it !in taken && chapterPath(it.url) == p.chapterUrl }
        if (hit == null) {
            rest += p
        } else {
            taken += hit
            out += p to hit
        }
    }
    for (p in rest) {
        val n = p.number ?: continue
        val same = items.filter { it !in taken && it.entry?.number?.let { m -> abs(m - n) < 1e-6 } == true }
        val hit = same.singleOrNull() ?: continue
        taken += hit
        out += p to hit
    }
    return out
}
