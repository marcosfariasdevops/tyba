package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface ItemCategoryDao {
    @Query("SELECT category FROM item_categories WHERE source = :source AND itemId = :itemId") public suspend fun get(source: String, itemId: String): String?
    @Query("SELECT * FROM item_categories") public fun observe(): Flow<List<ItemCategory>>
    @Upsert public suspend fun put(entry: ItemCategory)
    @Query(
        "SELECT DISTINCT f.source, f.creatorId, c.category FROM feed_items f " +
            "JOIN item_categories c ON c.source = f.source AND c.itemId = f.itemId WHERE c.category != ''",
    )
    public fun observeByCreator(): Flow<List<CreatorCategory>>
}

/** One category among a channel's cached items. */
public data class CreatorCategory(val source: String, val creatorId: String, val category: String)
