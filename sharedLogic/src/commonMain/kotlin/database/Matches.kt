package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * One copy of a video or an entry a media link's followed members have on several sources (ADR 0006 and docs/library.md): its group ([groupKey]), its media
 * link and whether it is the copy shown ([preferred]); [preferredSource]/[preferredItemId] name the shown copy. An item in two media links has
 * a row in each. Derived from the feed on each device.
 */
@Entity(
    tableName = "feed_matches",
    primaryKeys = ["linkId", "source", "itemId"],
    foreignKeys = [
        ForeignKey(FeedItem::class, ["source", "itemId"], ["source", "itemId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(MediaLink::class, ["id"], ["linkId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("source", "itemId"), Index("groupKey")],
)
public data class FeedMatch(
    val source: String,
    val itemId: String,
    val linkId: Long,
    val groupKey: String,
    val preferred: Boolean,
    val preferredSource: String,
    val preferredItemId: String,
)

/** A matched feed item with its group. */
public data class MatchedItem(@Embedded val item: FeedItem, val groupKey: String, val preferred: Boolean, val preferredSource: String)

@Dao
public interface MatchDao {
    @Query("SELECT f.*, m.groupKey, m.preferred, m.preferredSource FROM feed_matches m JOIN feed_items f ON f.source = m.source AND f.itemId = m.itemId")
    public fun observe(): Flow<List<MatchedItem>>

    @Query(
        "SELECT f.*, m.groupKey, m.preferred, m.preferredSource FROM feed_matches m JOIN feed_items f ON f.source = m.source AND f.itemId = m.itemId " +
            "WHERE m.linkId = :linkId",
    )
    public fun observeFor(linkId: Long): Flow<List<MatchedItem>>

    @Query("SELECT * FROM feed_matches")
    public suspend fun list(): List<FeedMatch>

    /** Every match row of the group or groups [source]'s [itemId] belongs to, its own rows included. */
    @Query(
        "SELECT DISTINCT o.* FROM feed_matches m JOIN feed_matches o ON o.groupKey = m.groupKey " +
            "WHERE m.source = :source AND m.itemId = :itemId",
    )
    public suspend fun groupOf(source: String, itemId: String): List<FeedMatch>

    @Query(
        "SELECT DISTINCT f.* FROM feed_matches m JOIN feed_matches o ON o.groupKey = m.groupKey JOIN feed_items f ON f.source = o.source AND f.itemId = o.itemId " +
            "WHERE m.source = :source AND m.itemId = :itemId AND NOT (o.source = :source AND o.itemId = :itemId)",
    )
    public suspend fun copiesOf(source: String, itemId: String): List<FeedItem>

    @Insert public suspend fun insertAll(rows: List<FeedMatch>)

    @Query("DELETE FROM feed_matches WHERE linkId = :linkId")
    public suspend fun deleteFor(linkId: Long)

    @Query("DELETE FROM feed_matches")
    public suspend fun deleteAll()
}
