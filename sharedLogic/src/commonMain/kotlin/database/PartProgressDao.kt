package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface PartProgressDao {
    @Upsert public suspend fun upsert(row: PartProgress)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAll(rows: List<PartProgress>)

    @Query("SELECT * FROM part_progress WHERE source = :source AND itemId = :itemId AND partId = :partId")
    public suspend fun get(source: String, itemId: String, partId: String): PartProgress?

    @Query("SELECT * FROM part_progress WHERE source = :source AND itemId = :itemId")
    public suspend fun forItem(source: String, itemId: String): List<PartProgress>

    @Query("SELECT * FROM part_progress WHERE source = :source AND itemId = :itemId")
    public fun observeForItem(source: String, itemId: String): Flow<List<PartProgress>>

    @Query("SELECT EXISTS(SELECT 1 FROM part_progress WHERE source = :source)")
    public suspend fun anyOfSource(source: String): Boolean

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM part_progress WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<PartProgress>

    @Query("SELECT * FROM part_progress WHERE source = :source AND itemId IN (:itemIds)")
    public suspend fun among(source: String, itemIds: List<String>): List<PartProgress>

    @Query("SELECT * FROM part_progress")
    public suspend fun list(): List<PartProgress>

    @Query("DELETE FROM part_progress WHERE source = :source AND itemId = :itemId")
    public suspend fun deleteForItem(source: String, itemId: String)

    @Query("DELETE FROM part_progress WHERE source = :source AND itemId IN (SELECT itemId FROM history WHERE source = :source AND lastWatchedAtMillis < :before)")
    public suspend fun deleteOfHistoryOlderThan(source: String, before: Long)

    @Query("DELETE FROM part_progress")
    public suspend fun deleteAll()

    @Query("DELETE FROM part_progress WHERE source = :source")
    public suspend fun deleteForSource(source: String)
}
