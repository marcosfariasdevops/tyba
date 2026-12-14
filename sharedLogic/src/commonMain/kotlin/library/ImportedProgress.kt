package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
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

/**
 * Turns the pending marks of a work that [items] name into history (docs/backup.md) and drops them. A chapter already finished stays as it is, and
 * a part read one keeps its own page.
 */
internal suspend fun Library.applyPendingProgress(source: String, seriesId: String, ref: EntryRef, items: List<Item>) {
    if (!db.pendingProgress().hasAny(source, seriesId)) return
    val matches = matchPending(db.pendingProgress().forWork(source, seriesId), items)
    if (matches.isEmpty()) return
    val (deviceId, deviceName) = thisDevice()
    val written = mutableListOf<HistoryEntry>()
    // why: applying ignores recordsHistory(source), as markWatched does: the user asked for these marks
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            for ((p, item) in matches) {
                val row = db.history().get(source, item.id)
                val comic = item.type.paged
                val base = row ?: HistoryEntry(
                    source, item.id, item.type, item.title, item.url, item.creator?.id, item.creator?.name, item.thumbnail,
                    lastWatchedAtMillis = p.addedAtMillis, entry = item.entry ?: ref, thumbnails = item.thumbnails, contentRating = item.contentRating,
                )
                val next = when {
                    p.finished && row?.finished != true -> {
                        // why: a comic's duration column is its page count (docs/reader.md), never a length in seconds, and its position is the last page
                        val duration = base.durationMillis ?: if (comic) null else item.durationSeconds?.let { it * 1000 }
                        val position = if (comic) (duration?.minus(1) ?: 0).coerceAtLeast(0) else duration ?: 0
                        base.copy(positionMillis = position, durationMillis = duration, finished = true, lastWatchedAtMillis = p.addedAtMillis, deviceId = deviceId, deviceName = deviceName)
                    }

                    !p.finished && p.page > 0 && row == null ->
                        base.copy(positionMillis = p.page.toLong(), durationMillis = null, finished = false, deviceId = deviceId, deviceName = deviceName)

                    else -> null
                }
                if (next != null) {
                    db.history().upsert(next)
                    written += next
                }
            }
            db.pendingProgress().delete(matches.map { it.first })
        }
    }
    written.forEach { shareWithCopies(it) }
    // why: no trackAfterHistory: applying an import must not move the status (docs/backup.md)
    tracking.recountTracked(source, seriesId)
}
