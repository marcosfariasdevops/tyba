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
    @Query("SELECT * FROM feed_items WHERE source = :source AND creatorId = :creatorId ORDER BY publishedAtMillis IS NULL, publishedAtMillis DESC, fetchedAtMillis DESC LIMIT :limit")
    public suspend fun recent(source: String, creatorId: String, limit: Int): List<FeedItem>
    @Query(
        "SELECT f.* FROM feed_items f LEFT JOIN item_categories c ON c.source = f.source AND c.itemId = f.itemId " +
            "WHERE f.source = :source AND c.itemId IS NULL AND COALESCE(f.publishedAtMillis, f.fetchedAtMillis) >= :since " +
            "ORDER BY COALESCE(f.publishedAtMillis, f.fetchedAtMillis) DESC LIMIT :limit",
    )
    public suspend fun uncategorized(source: String, since: Long, limit: Int): List<FeedItem>
    @Query("DELETE FROM feed_items WHERE fetchedAtMillis < :before") public suspend fun deleteFetchedBefore(before: Long)
    @Upsert public suspend fun upsertAll(items: List<FeedItem>)
}
