package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

// shortcut: the cache is never pruned (one row per visited channel tab), add pruning if it grows noticeably
@Dao
public interface ChannelCacheDao {
    @Query("SELECT * FROM channel_cache WHERE source = :source AND creatorId = :creatorId AND `key` = :key") public suspend fun get(source: String, creatorId: String, key: String): ChannelCacheEntry?
    @Upsert public suspend fun put(entry: ChannelCacheEntry)
    @Query("DELETE FROM channel_cache WHERE source = :source AND creatorId = :creatorId") public suspend fun deleteChannel(source: String, creatorId: String)
    @Query("DELETE FROM channel_cache") public suspend fun deleteAll()
}
