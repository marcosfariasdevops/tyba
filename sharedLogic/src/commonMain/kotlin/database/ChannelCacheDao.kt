package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
public interface ChannelCacheDao {
    @Query("SELECT * FROM channel_cache WHERE source = :source AND creatorId = :creatorId AND `key` = :key")
    public suspend fun get(source: String, creatorId: String, key: String): ChannelCacheEntry?

    @Upsert public suspend fun put(entry: ChannelCacheEntry)

    @Query("DELETE FROM channel_cache WHERE source = :source AND creatorId = :creatorId")
    public suspend fun deleteChannel(source: String, creatorId: String)

    @Query("DELETE FROM channel_cache WHERE source = :source AND creatorId = :creatorId AND `key` LIKE 'season:%'")
    public suspend fun deleteSections(source: String, creatorId: String)

    @Query("DELETE FROM channel_cache")
    public suspend fun deleteAll()

    @Query("DELETE FROM channel_cache WHERE fetchedAtMillis < :before")
    public suspend fun deleteFetchedBefore(before: Long)
}
