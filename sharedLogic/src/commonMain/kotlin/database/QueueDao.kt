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

    @Query("SELECT source, itemId FROM queue")
    public suspend fun keys(): List<ItemKey>

    @Query("SELECT MAX(position) FROM queue")
    public suspend fun maxPosition(): Int?

    @Query("SELECT EXISTS(SELECT 1 FROM queue WHERE current)")
    public suspend fun hasCurrent(): Boolean

    /** The position that ends the page of [limit] items that starts at the position [first]; null when no item is left. */
    @Query("SELECT MAX(position) FROM (SELECT position FROM queue WHERE position >= :first ORDER BY position LIMIT :limit)")
    public suspend fun pageEnd(first: Long, limit: Int): Long?

    /** The items at the positions [first]..[last], in order, for a reader that takes the queue a page at a time. */
    @Query("SELECT * FROM queue WHERE position BETWEEN :first AND :last ORDER BY position, id")
    public suspend fun page(first: Long, last: Long): List<QueueEntry>

    @Insert public suspend fun insert(entry: QueueEntry): Long

    @Update public suspend fun update(entries: List<QueueEntry>)

    @Query("DELETE FROM queue WHERE id = :id")
    public suspend fun delete(id: Long)

    @Query("UPDATE queue SET current = COALESCE(id = :id, 0)")
    public suspend fun setCurrent(id: Long?)

    @Query("DELETE FROM queue")
    public suspend fun deleteAll()
}
