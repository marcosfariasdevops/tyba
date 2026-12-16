package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface UpdatesDao {
    // why: an item already listed keeps its round and its read mark
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertIgnore(entries: List<UpdateEntry>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAll(entries: List<UpdateEntry>)

    @Upsert public suspend fun upsertAll(entries: List<UpdateEntry>)

    @Query("DELETE FROM updates")
    public suspend fun deleteAll()

    @Query("SELECT * FROM updates ORDER BY roundAtMillis DESC, publishedAtMillis DESC, itemId")
    public fun observe(): Flow<List<UpdateEntry>>

    @Query("SELECT * FROM updates ORDER BY roundAtMillis DESC, publishedAtMillis DESC, itemId")
    public suspend fun list(): List<UpdateEntry>

    @Query("SELECT COUNT(*) FROM updates WHERE readAtMillis IS NULL")
    public fun observeUnread(): Flow<Int>

    @Query("UPDATE updates SET readAtMillis = :at WHERE source = :source AND itemId = :itemId AND readAtMillis IS NULL")
    public suspend fun markRead(source: String, itemId: String, at: Long)

    @Query("UPDATE updates SET readAtMillis = :at WHERE readAtMillis IS NULL")
    public suspend fun markAllRead(at: Long)

    @Query("DELETE FROM updates WHERE roundAtMillis < :cutoff")
    public suspend fun deleteBefore(cutoff: Long)
}
