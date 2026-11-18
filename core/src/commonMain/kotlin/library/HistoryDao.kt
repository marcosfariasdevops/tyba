package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY lastWatchedAtMillis DESC") public fun observe(): Flow<List<HistoryEntry>>
    @Query("SELECT * FROM history ORDER BY lastWatchedAtMillis DESC") public suspend fun list(): List<HistoryEntry>
    @Query("SELECT * FROM history WHERE source = :source AND itemId = :itemId") public suspend fun get(source: String, itemId: String): HistoryEntry?
    @Upsert public suspend fun upsert(entry: HistoryEntry)
    @Insert(onConflict = OnConflictStrategy.REPLACE) public suspend fun insertAll(entries: List<HistoryEntry>)
    @Query("DELETE FROM history WHERE source = :source AND itemId = :itemId") public suspend fun delete(source: String, itemId: String)
    @Query("DELETE FROM history") public suspend fun deleteAll()
}
