package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** The cached series of a saved work, as the [json] of its row. */
public data class SavedSeries(val source: String, val seriesId: String, val json: String)

/** The row is the series of a source of a saved work (docs/library.md). */
private const val SAVED_SERIES = "(`key` = 'series' AND (EXISTS (SELECT 1 FROM tracked t WHERE t.source = channel_cache.source AND t.seriesId = channel_cache.creatorId) OR " +
    "EXISTS (SELECT 1 FROM work_sources w JOIN tracked t ON t.source = w.homeSource AND t.seriesId = w.homeSeriesId WHERE w.source = channel_cache.source AND w.seriesId = channel_cache.creatorId)))"

@Dao
public interface ChannelCacheDao {
    @Query("SELECT * FROM channel_cache WHERE source = :source AND creatorId = :creatorId AND `key` = :key")
    public suspend fun get(source: String, creatorId: String, key: String): ChannelCacheEntry?

    @Upsert public suspend fun put(entry: ChannelCacheEntry)

    /** The cached series of every saved work that has one, those of the sources joined to it included. */
    @Query(
        "SELECT c.source, c.creatorId AS seriesId, c.json FROM tracked t JOIN channel_cache c ON c.source = t.source AND c.creatorId = t.seriesId AND c.`key` = 'series' UNION ALL " +
            "SELECT c.source, c.creatorId AS seriesId, c.json FROM work_sources w JOIN tracked t ON t.source = w.homeSource AND t.seriesId = w.homeSeriesId " +
            "JOIN channel_cache c ON c.source = w.source AND c.creatorId = w.seriesId AND c.`key` = 'series'",
    )
    public fun observeSavedSeries(): Flow<List<SavedSeries>>

    // why: nothing refreshes a saved work that is not followed, and its cached series is what the content gate knows its rating by

    /** Drops what is cached of a channel or a series, but not the series of a saved work. */
    @Query("DELETE FROM channel_cache WHERE source = :source AND creatorId = :creatorId AND NOT $SAVED_SERIES")
    public suspend fun deleteChannel(source: String, creatorId: String)

    @Query("DELETE FROM channel_cache WHERE source = :source AND creatorId = :creatorId AND `key` LIKE 'season:%'")
    public suspend fun deleteSections(source: String, creatorId: String)

    @Query("DELETE FROM channel_cache")
    public suspend fun deleteAll()

    /** Drops the rows fetched before [before], but not the series of a saved work. */
    @Query("DELETE FROM channel_cache WHERE fetchedAtMillis < :before AND NOT $SAVED_SERIES")
    public suspend fun deleteFetchedBefore(before: Long)
}
