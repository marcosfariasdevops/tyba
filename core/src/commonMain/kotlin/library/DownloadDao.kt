package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAtMillis DESC") public fun observe(): Flow<List<DownloadEntry>>
    @Query("SELECT * FROM downloads ORDER BY createdAtMillis") public suspend fun list(): List<DownloadEntry>
    @Query("SELECT * FROM downloads WHERE source = :source AND itemId = :itemId") public suspend fun get(source: String, itemId: String): DownloadEntry?
    @Insert(onConflict = OnConflictStrategy.IGNORE) public suspend fun insertIgnore(entry: DownloadEntry): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) public suspend fun insertAll(entries: List<DownloadEntry>)
    @Upsert public suspend fun upsert(entry: DownloadEntry)
    @Query("UPDATE downloads SET downloadedBytes = :done, totalBytes = :total WHERE source = :source AND itemId = :itemId")
    public suspend fun setProgress(source: String, itemId: String, done: Long, total: Long?)
    @Query("DELETE FROM downloads WHERE source = :source AND itemId = :itemId") public suspend fun delete(source: String, itemId: String)
    @Query("DELETE FROM downloads") public suspend fun deleteAll()
}
