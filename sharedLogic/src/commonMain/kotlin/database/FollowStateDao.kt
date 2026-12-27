package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Persisted state of each follow: its epoch and first-refresh baseline (docs/library.md). */
@Dao
public interface FollowStateDao {
    @Query("SELECT * FROM follow_states WHERE source = :source AND creatorId = :creatorId")
    public suspend fun get(source: String, creatorId: String): FollowState?

    @Query("SELECT * FROM follow_states ORDER BY source, creatorId")
    public fun observe(): Flow<List<FollowState>>

    @Query("SELECT * FROM follow_states ORDER BY source, creatorId")
    public suspend fun list(): List<FollowState>

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM follow_states WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<FollowState>

    @Upsert public suspend fun upsert(state: FollowState)

    @Upsert public suspend fun upsertAll(states: List<FollowState>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertIgnore(states: List<FollowState>)

    @Query("DELETE FROM follow_states")
    public suspend fun deleteAll()
}
