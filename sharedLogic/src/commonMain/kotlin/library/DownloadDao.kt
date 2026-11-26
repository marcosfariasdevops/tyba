package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAtMillis DESC")
    public fun observe(): Flow<List<DownloadEntry>>

    @Query("SELECT * FROM downloads ORDER BY createdAtMillis")
    public suspend fun list(): List<DownloadEntry>

    @Query("SELECT * FROM downloads WHERE status = 'QUEUED' AND retryAtMillis <= :now ORDER BY createdAtMillis")
    public suspend fun runnable(now: Long): List<DownloadEntry>

    @Query("SELECT source || '/' || itemId FROM downloads")
    public suspend fun keys(): List<String>

    @Query("SELECT * FROM downloads WHERE source = :source AND itemId = :itemId")
    public suspend fun get(source: String, itemId: String): DownloadEntry?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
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

    @Query("UPDATE downloads SET pinned = :pinned WHERE source = :source AND itemId = :itemId")
    public suspend fun setPinned(source: String, itemId: String, pinned: Boolean)

    @Query("DELETE FROM downloads WHERE source = :source AND itemId = :itemId")
    public suspend fun delete(source: String, itemId: String)

    @Query("DELETE FROM downloads")
    public suspend fun deleteAll()
}
