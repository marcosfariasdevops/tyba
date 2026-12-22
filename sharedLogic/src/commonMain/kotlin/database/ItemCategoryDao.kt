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

    /** Non-blank categories of the feed's standalone items of [types], or of its series items when [series], most items first; a tie goes to the one stored first. */
    @Query(
        "SELECT c.category FROM item_categories c JOIN feed_items f ON f.source = c.source AND f.itemId = c.itemId " +
            "WHERE c.category != '' AND CASE WHEN $SERIES_ROW THEN :series ELSE f.type IN (:types) END GROUP BY c.category ORDER BY COUNT(*) DESC, MIN(c.rowid)",
    )
    public fun observeMostUsedOfTypes(types: List<String>, series: Boolean): Flow<List<String>>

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
