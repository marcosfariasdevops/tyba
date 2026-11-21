package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// why: source and id settle ties, so a bigger limit only appends and never reorders what is on screen
private const val NEWEST_FIRST = " ORDER BY f.publishedAtMillis IS NULL, f.publishedAtMillis DESC, f.fetchedAtMillis DESC, f.source, f.itemId LIMIT :limit"

/** How [FeedDao] matches a subscription against the `matched` keys of a name-match group: source and creator id joined by char 31. */
internal fun SubKey.feedKey(): String = "$source${Char(31)}$creatorId"

// why: a flag per set, because an empty set means "any" and not "none"; a group holds a creator when it holds any of its subscriptions (ADR 0027);
// a name-match group's subscriptions come matched in Kotlin (ADR 0029), already with their linked ones
private const val FEED_WHERE = "SELECT f.* FROM feed_items f WHERE " +
    "(:noGroup OR ((:allChannels OR (f.source || char(31) || f.creatorId) IN (:matched) OR EXISTS (SELECT 1 FROM group_members m WHERE m.groupId = :groupId AND m.source = f.source AND m.creatorId = f.creatorId) " +
    "OR EXISTS (SELECT 1 FROM linked_members y JOIN linked_members x ON x.linkId = y.linkId JOIN group_members m ON m.source = x.source AND m.creatorId = x.creatorId " +
    "WHERE y.source = f.source AND y.creatorId = f.creatorId AND m.groupId = :groupId)) " +
    "AND (:anyGroupSource OR f.source IN (:groupSources)) AND (:anyGroupType OR f.type IN (:groupTypes)))) " +
    "AND (:anyType OR f.type IN (:types)) AND (:anySource OR f.source IN (:sources)) " +
    "AND (:showShorts OR f.short = 0) AND (:showLives OR f.type != 'LIVE') AND (:showMembersOnly OR f.membersOnly = 0) " +
    "AND (:anyFrequency OR (SELECT $FREQUENCY_OF_GAP FROM subscriptions s WHERE s.source = f.source AND s.creatorId = f.creatorId) IN (:frequencies)) " +
    "AND (:showWatched OR NOT EXISTS (SELECT 1 FROM history h WHERE h.source = f.source AND h.itemId = f.itemId AND h.finished = 1)) " +
    "AND (:anyText OR f.title LIKE :text ESCAPE '\\' OR f.creatorName LIKE :text ESCAPE '\\')"

/** One known upload's publish time, for the upload cadence. */
public data class PublishedAt(val source: String, val creatorId: String, val publishedAtMillis: Long)

@Dao
public interface FeedDao {
    @Query("SELECT * FROM feed_items ORDER BY publishedAtMillis IS NULL, publishedAtMillis DESC, fetchedAtMillis DESC")
    public fun observe(): Flow<List<FeedItem>>

    /** The newest [limit] items that pass the group, the filter's types and sources, and [text] (a LIKE pattern on title or channel); see [Library.feed] for the arguments. */
    @Query(FEED_WHERE + NEWEST_FIRST)
    public fun observeFiltered(
        noGroup: Boolean, allChannels: Boolean, matched: List<String>, groupId: Long, anyGroupSource: Boolean, groupSources: List<String>, anyGroupType: Boolean, groupTypes: List<String>,
        anyType: Boolean, types: List<String>, anySource: Boolean, sources: List<String>, showShorts: Boolean, showLives: Boolean, showMembersOnly: Boolean, showWatched: Boolean, anyFrequency: Boolean, frequencies: List<String>, anyText: Boolean, text: String, limit: Int,
    ): Flow<List<FeedItem>>

    /** Like [observeFiltered], keeping only items whose subscription's category is one of [categories]. */
    @Query(FEED_WHERE + " AND EXISTS (SELECT 1 FROM subscriptions s WHERE s.source = f.source AND s.creatorId = f.creatorId AND s.category IN (:categories))" + NEWEST_FIRST)
    public fun observeFilteredByChannelCategory(
        noGroup: Boolean, allChannels: Boolean, matched: List<String>, groupId: Long, anyGroupSource: Boolean, groupSources: List<String>, anyGroupType: Boolean, groupTypes: List<String>,
        anyType: Boolean, types: List<String>, anySource: Boolean, sources: List<String>, showShorts: Boolean, showLives: Boolean, showMembersOnly: Boolean, showWatched: Boolean, anyFrequency: Boolean, frequencies: List<String>, anyText: Boolean, text: String, categories: List<String>, limit: Int,
    ): Flow<List<FeedItem>>

    /** Like [observeFiltered], keeping only items whose own category is one of [categories]. */
    @Query(FEED_WHERE + " AND EXISTS (SELECT 1 FROM item_categories c WHERE c.source = f.source AND c.itemId = f.itemId AND c.category IN (:categories))" + NEWEST_FIRST)
    public fun observeFilteredByItemCategory(
        noGroup: Boolean, allChannels: Boolean, matched: List<String>, groupId: Long, anyGroupSource: Boolean, groupSources: List<String>, anyGroupType: Boolean, groupTypes: List<String>,
        anyType: Boolean, types: List<String>, anySource: Boolean, sources: List<String>, showShorts: Boolean, showLives: Boolean, showMembersOnly: Boolean, showWatched: Boolean, anyFrequency: Boolean, frequencies: List<String>, anyText: Boolean, text: String, categories: List<String>, limit: Int,
    ): Flow<List<FeedItem>>

    /** Items of subscriptions with always-archive on, published after it was turned on, lives left out. */
    @Query(
        "SELECT f.* FROM feed_items f JOIN subscriptions s ON s.source = f.source AND s.creatorId = f.creatorId " +
            "WHERE s.alwaysArchiveSinceMillis IS NOT NULL AND f.publishedAtMillis > s.alwaysArchiveSinceMillis AND f.type != 'LIVE'",
    )
    public fun observeAlwaysArchive(): Flow<List<FeedItem>>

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
    @Query("SELECT source, creatorId, publishedAtMillis FROM feed_items WHERE publishedAtMillis IS NOT NULL") public suspend fun publishedTimes(): List<PublishedAt>
    @Query("SELECT publishedAtMillis FROM feed_items WHERE source = :source AND creatorId = :creatorId AND publishedAtMillis IS NOT NULL")
    public suspend fun publishedTimesOf(source: String, creatorId: String): List<Long>
    @Query("DELETE FROM feed_items WHERE fetchedAtMillis < :before") public suspend fun deleteFetchedBefore(before: Long)
    @Query("SELECT * FROM feed_items WHERE source = :source AND itemId = :itemId") public suspend fun get(source: String, itemId: String): FeedItem?
    @Query("SELECT itemId FROM feed_items WHERE source = :source AND itemId IN (:ids)") public suspend fun known(source: String, ids: List<String>): List<String>
    @Upsert public suspend fun upsertAll(items: List<FeedItem>)
    @Query("SELECT * FROM feed_items") public suspend fun list(): List<FeedItem>
}
