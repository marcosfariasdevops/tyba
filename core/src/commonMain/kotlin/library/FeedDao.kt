package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface FeedDao {
    @Query("SELECT * FROM feed_items ORDER BY publishedAtMillis IS NULL, publishedAtMillis DESC, fetchedAtMillis DESC")
    public fun observe(): Flow<List<FeedItem>>
    @Query("SELECT * FROM feed_items WHERE source = :source AND creatorId = :creatorId ORDER BY publishedAtMillis IS NULL, publishedAtMillis DESC, fetchedAtMillis DESC")
    public fun observeByCreator(source: String, creatorId: String): Flow<List<FeedItem>>
    @Query("SELECT * FROM feed_items WHERE source = :source AND creatorId = :creatorId ORDER BY publishedAtMillis IS NULL, publishedAtMillis DESC, fetchedAtMillis DESC LIMIT 1")
    public suspend fun newest(source: String, creatorId: String): FeedItem?
    @Upsert public suspend fun upsertAll(items: List<FeedItem>)
}
