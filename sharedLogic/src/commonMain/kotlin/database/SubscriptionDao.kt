package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import kotlinx.coroutines.flow.Flow

@Dao
public interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE")
    public fun observe(): Flow<List<Subscription>>

    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE")
    public suspend fun list(): List<Subscription>

    // why: keep 'source-limit@' in step with SOURCE_LIMIT_PREFIX in SmartUpdates.kt
    @Query("SELECT * FROM subscriptions WHERE lastError IS NOT NULL AND lastError NOT LIKE 'source-limit@%' ORDER BY name COLLATE NOCASE")
    public fun observeFailed(): Flow<List<Subscription>>

    // why: keep 'source-limit@' in step with SOURCE_LIMIT_PREFIX in SmartUpdates.kt
    @Query("SELECT lastError FROM subscriptions WHERE source = :source AND lastError LIKE 'source-limit@%'")
    public suspend fun sourceLimitErrors(source: String): List<String>

    @Query("SELECT * FROM subscriptions WHERE source = :source AND creatorId = :creatorId")
    public suspend fun get(source: String, creatorId: String): Subscription?

    @Query("SELECT source, creatorId FROM subscriptions")
    public suspend fun keys(): List<SubKey>

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM subscriptions WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<Subscription>

    @Query("SELECT * FROM subscriptions WHERE source = :source AND creatorId IN (:creatorIds)")
    public suspend fun among(source: String, creatorIds: List<String>): List<Subscription>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertIgnore(subs: List<Subscription>): List<Long>

    @Upsert public suspend fun upsert(sub: Subscription)

    @Query("DELETE FROM subscriptions WHERE source = :source AND creatorId = :creatorId")
    public suspend fun delete(source: String, creatorId: String)

    @Query("UPDATE subscriptions SET lastRefreshMillis = :at, lastError = :error WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setRefreshed(source: String, creatorId: String, at: Long, error: String?)

    @Query("UPDATE subscriptions SET alwaysArchiveSinceMillis = :since WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setAlwaysArchive(source: String, creatorId: String, since: Long?)

    @Query("UPDATE subscriptions SET notify = :mode WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setNotify(source: String, creatorId: String, mode: NotifyMode)

    /** The follows whose "Show in Inbox" is off, in a fixed order. */
    @Query("SELECT source, creatorId FROM subscriptions WHERE showInInbox = 0 ORDER BY source, creatorId")
    public fun observeHiddenFromInbox(): Flow<List<FeedSubscription>>

    @Query("UPDATE subscriptions SET showInInbox = :shown WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setShowInInbox(source: String, creatorId: String, shown: Boolean)

    @Query("UPDATE subscriptions SET showInUpcoming = :shown WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setShowInUpcoming(source: String, creatorId: String, shown: Boolean)

    @Query("DELETE FROM subscriptions")
    public suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM subscriptions WHERE source = :source")
    public suspend fun countOf(source: String): Int

    @Query("UPDATE subscriptions SET category = :category WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setCategory(source: String, creatorId: String, category: String)

    @Query("UPDATE subscriptions SET category = NULL")
    public suspend fun clearCategories()

    // why: Room cannot reference RSS_SOURCE or SubscriptionKind.SERIES here; keep 'rss' and 'SERIES' in step with them.
    @Query("SELECT * FROM subscriptions WHERE (avatar IS NULL OR description IS NULL) AND source != 'rss' AND kind != 'SERIES' ORDER BY addedAtMillis DESC")
    public suspend fun missingDetails(): List<Subscription>

    @Query("UPDATE subscriptions SET avatar = :avatar WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setAvatar(source: String, creatorId: String, avatar: String)

    /** [tags]: as [tagsText] writes them. */
    @Query("UPDATE subscriptions SET description = :description, tags = :tags WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setDetails(source: String, creatorId: String, description: String, tags: String)

    /** [tags]: as [tagsText] writes them. */
    @Query("UPDATE subscriptions SET name = :name, avatar = :avatar, url = :url, description = :description, tags = :tags, ongoing = :ongoing WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setSeriesDetails(source: String, creatorId: String, name: String, avatar: String?, url: String?, description: String?, tags: String, ongoing: Boolean?)

    @Query("UPDATE subscriptions SET uploadGapMillis = :gap, family = :family WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setUploadGap(source: String, creatorId: String, gap: Long?, family: String?)

    @Query("UPDATE subscriptions SET lastError = :error WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setError(source: String, creatorId: String, error: String?)

    /** [setError] for several of [source]'s subscriptions; at most a few hundred at once, since each takes a bind variable. */
    @Query("UPDATE subscriptions SET lastError = :error WHERE source = :source AND creatorId IN (:creatorIds) AND lastError IS NOT :error")
    public suspend fun setErrors(source: String, creatorIds: List<String>, error: String)
}
