package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import kotlinx.coroutines.flow.Flow

/** How far the download of an item is, and why it failed. */
public data class DownloadState(val source: String, val itemId: String, val status: DownloadStatus, val error: String?)

/** What a download that is running or queued is, with what the content gate asks of it. */
public data class ActiveDownload(val source: String, val itemId: String, val status: DownloadStatus, val kind: DownloadKind, val creatorId: String?, val contentRating: ContentRating?)

@Dao
public interface DownloadDao {
    @Query("SELECT source, itemId, status, error FROM downloads")
    public fun observeStates(): Flow<List<DownloadState>>

    @Query("SELECT source, itemId, status, kind, creatorId, contentRating FROM downloads WHERE status IN ('RUNNING', 'QUEUED')")
    public fun observeActive(): Flow<List<ActiveDownload>>

    @Query("SELECT * FROM downloads WHERE status = 'RUNNING' ORDER BY createdAtMillis DESC")
    public fun observeRunning(): Flow<List<DownloadEntry>>

    @Query("SELECT * FROM downloads WHERE source = :source AND itemId = :itemId")
    public fun observeOne(source: String, itemId: String): Flow<DownloadEntry?>

    /** Bytes of the archive files that count against the cap (see [isEvictable]). */
    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM downloads WHERE kind = 'ARCHIVE' AND pinned = 0 AND status = 'DONE'")
    public suspend fun archiveUsedBytes(): Long

    @Query("SELECT * FROM downloads ORDER BY createdAtMillis DESC")
    public fun observe(): Flow<List<DownloadEntry>>

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM downloads WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<DownloadEntry>

    @Query("SELECT * FROM downloads ORDER BY createdAtMillis")
    public suspend fun list(): List<DownloadEntry>

    @Query("SELECT * FROM downloads WHERE status = 'QUEUED' AND retryAtMillis <= :now ORDER BY createdAtMillis")
    public suspend fun runnable(now: Long): List<DownloadEntry>

    @Query("SELECT source || '/' || itemId FROM downloads")
    public suspend fun keys(): List<String>

    /** The items of [source] whose download is not finished. */
    @Query("SELECT itemId FROM downloads WHERE source = :source AND status NOT IN ('DONE', 'MISSING')")
    public suspend fun unfinished(source: String): List<String>

    @Query("SELECT * FROM downloads WHERE source = :source AND itemId = :itemId")
    public suspend fun get(source: String, itemId: String): DownloadEntry?

    /** Adds the [entries] whose key is new; a stored one stays as it is. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertAll(entries: List<DownloadEntry>)

    @Upsert public suspend fun upsert(entry: DownloadEntry)

    @Query("UPDATE downloads SET downloadedBytes = :done, totalBytes = :total WHERE source = :source AND itemId = :itemId AND status = 'RUNNING'")
    public suspend fun setProgress(source: String, itemId: String, done: Long, total: Long?)

    @Query("UPDATE downloads SET pagesDone = :done, pageCount = :count WHERE source = :source AND itemId = :itemId AND status = 'RUNNING'")
    public suspend fun setPages(source: String, itemId: String, done: Int, count: Int?)

    /** Marks a QUEUED row RUNNING; returns the rows changed (0 when it is no longer QUEUED, e.g. paused meanwhile). */
    @Query("UPDATE downloads SET status = 'RUNNING' WHERE source = :source AND itemId = :itemId AND status = 'QUEUED'")
    public suspend fun markRunning(source: String, itemId: String): Int

    @Query("UPDATE downloads SET status = 'PAUSED' WHERE source = :source AND itemId = :itemId AND status IN ('QUEUED', 'RUNNING')")
    public suspend fun pause(source: String, itemId: String): Int

    /** Marks a RUNNING media row DONE with its file; returns the rows changed (0 when a pause or delete got in first, so the artifact is the caller's to discard). */
    @Query(
        "UPDATE downloads SET status = 'DONE', path = :path, sizeBytes = :sizeBytes, downloadedBytes = :sizeBytes, completedAtMillis = :completedAtMillis, " +
            "detailJson = :detailJson, subtitlesJson = :subtitlesJson, error = NULL WHERE source = :source AND itemId = :itemId AND status = 'RUNNING'",
    )
    public suspend fun completeIfRunning(
        source: String,
        itemId: String,
        path: String,
        sizeBytes: Long,
        completedAtMillis: Long,
        detailJson: String?,
        subtitlesJson: String?,
    ): Int

    /** Marks a RUNNING chapter row DONE with its folder; returns the rows changed (0 when it is no longer RUNNING). */
    @Query(
        "UPDATE downloads SET status = 'DONE', path = :path, sizeBytes = :sizeBytes, downloadedBytes = :sizeBytes, totalBytes = :sizeBytes, " +
            "pagesDone = :pageCount, pageCount = :pageCount, completedAtMillis = :completedAtMillis, error = NULL " +
            "WHERE source = :source AND itemId = :itemId AND status = 'RUNNING'",
    )
    public suspend fun completeChapterIfRunning(source: String, itemId: String, path: String, sizeBytes: Long, pageCount: Int, completedAtMillis: Long): Int

    /** Marks a RUNNING audiobook row DONE with its folder of [chapterCount] chapters and its detail; returns the rows changed (0 when it is no longer RUNNING). */
    @Query(
        "UPDATE downloads SET status = 'DONE', path = :path, sizeBytes = :sizeBytes, downloadedBytes = :sizeBytes, totalBytes = :sizeBytes, " +
            "pagesDone = :chapterCount, pageCount = :chapterCount, completedAtMillis = :completedAtMillis, detailJson = :detailJson, error = NULL " +
            "WHERE source = :source AND itemId = :itemId AND status = 'RUNNING'",
    )
    public suspend fun completeAudiobookIfRunning(source: String, itemId: String, path: String, sizeBytes: Long, chapterCount: Int, completedAtMillis: Long, detailJson: String?): Int

    /** Puts a RUNNING row back to QUEUED for a retry at [retryAtMillis]; returns the rows changed (0 when it is no longer RUNNING). */
    @Query("UPDATE downloads SET status = 'QUEUED', attempts = :attempts, retryAtMillis = :retryAtMillis WHERE source = :source AND itemId = :itemId AND status = 'RUNNING'")
    public suspend fun requeueIfRunning(source: String, itemId: String, attempts: Int, retryAtMillis: Long): Int

    /** Marks a RUNNING row FAILED with [error]; returns the rows changed (0 when it is no longer RUNNING). */
    @Query("UPDATE downloads SET status = 'FAILED', attempts = :attempts, error = :error WHERE source = :source AND itemId = :itemId AND status = 'RUNNING'")
    public suspend fun failIfRunning(source: String, itemId: String, attempts: Int, error: String?): Int

    @Query("UPDATE downloads SET pinned = :pinned WHERE source = :source AND itemId = :itemId")
    public suspend fun setPinned(source: String, itemId: String, pinned: Boolean)

    /** Rewrites a finished row's stored path after the data dir moved. */
    @Query("UPDATE downloads SET path = :path WHERE source = :source AND itemId = :itemId")
    public suspend fun setPath(source: String, itemId: String, path: String)

    /** Rewrites a finished row's sidecar subtitle paths after the data dir moved. */
    @Query("UPDATE downloads SET subtitlesJson = :subtitlesJson WHERE source = :source AND itemId = :itemId")
    public suspend fun setSubtitlesJson(source: String, itemId: String, subtitlesJson: String?)

    @Query("DELETE FROM downloads WHERE source = :source AND itemId = :itemId")
    public suspend fun delete(source: String, itemId: String)

    @Query("DELETE FROM downloads")
    public suspend fun deleteAll()
}
