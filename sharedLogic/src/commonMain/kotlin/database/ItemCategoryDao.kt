package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface ItemCategoryDao {
    @Query("SELECT category FROM item_categories WHERE source = :source AND itemId = :itemId")
    public suspend fun get(source: String, itemId: String): String?

    @Query("SELECT * FROM item_categories")
    public fun observe(): Flow<List<ItemCategory>>

    @Upsert public suspend fun put(entry: ItemCategory)

    @Upsert public suspend fun putAll(entries: List<ItemCategory>)

    /** Non-blank categories, most items first; a tie goes to the one stored first. */
    @Query("SELECT category FROM item_categories WHERE category != '' GROUP BY category ORDER BY COUNT(*) DESC, MIN(rowid)")
    public fun observeMostUsed(): Flow<List<String>>

    @Query(
        "SELECT DISTINCT f.source, f.creatorId, c.category FROM feed_items f " +
            "JOIN item_categories c ON c.source = f.source AND c.itemId = f.itemId WHERE c.category != ''",
    )
    public fun observeByCreator(): Flow<List<CreatorCategory>>

    @Query(
        "SELECT DISTINCT f.source, f.creatorId, c.category FROM feed_items f " +
            "JOIN item_categories c ON c.source = f.source AND c.itemId = f.itemId WHERE c.category != ''",
    )
    public suspend fun listByCreator(): List<CreatorCategory>
}

public data class CreatorCategory(val source: String, val creatorId: String, val category: String)
