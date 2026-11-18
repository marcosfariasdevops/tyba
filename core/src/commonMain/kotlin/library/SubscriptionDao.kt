package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE") public fun observe(): Flow<List<Subscription>>
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE") public suspend fun list(): List<Subscription>
    @Query("SELECT * FROM subscriptions WHERE source = :source AND creatorId = :creatorId") public suspend fun get(source: String, creatorId: String): Subscription?
    @Insert(onConflict = OnConflictStrategy.IGNORE) public suspend fun insertIgnore(subs: List<Subscription>): List<Long>
    @Upsert public suspend fun upsert(sub: Subscription)
    @Query("DELETE FROM subscriptions WHERE source = :source AND creatorId = :creatorId") public suspend fun delete(source: String, creatorId: String)
    @Query("UPDATE subscriptions SET lastRefreshMillis = :at, lastError = :error WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setRefreshed(source: String, creatorId: String, at: Long, error: String?)
    @Query("UPDATE subscriptions SET alwaysArchiveSinceMillis = :since WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setAlwaysArchive(source: String, creatorId: String, since: Long?)
    @Query("DELETE FROM subscriptions") public suspend fun deleteAll()
    @Query("UPDATE subscriptions SET category = :category WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setCategory(source: String, creatorId: String, category: String)
}
