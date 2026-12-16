package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
public interface QueueDao {
    @Query("SELECT * FROM queue ORDER BY position, id")
    public fun observe(): Flow<List<QueueEntry>>

    @Query("SELECT * FROM queue ORDER BY position, id")
    public suspend fun list(): List<QueueEntry>

    @Insert public suspend fun insert(entry: QueueEntry): Long

    @Update public suspend fun update(entries: List<QueueEntry>)

    @Query("DELETE FROM queue WHERE id = :id")
    public suspend fun delete(id: Long)

    @Query("UPDATE queue SET current = COALESCE(id = :id, 0)")
    public suspend fun setCurrent(id: Long?)

    @Query("DELETE FROM queue")
    public suspend fun deleteAll()
}
