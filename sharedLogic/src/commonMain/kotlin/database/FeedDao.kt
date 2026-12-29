package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FREQUENCY_OF_GAP
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FUTURE_TOLERANCE
import kotlinx.coroutines.flow.Flow

// why: source and id settle ties, so a bigger limit only appends and never reorders what is on screen. NULL sorts smallest, so in a DESC
// order undated items already come last; an `IS NULL` term would only keep the feed index from serving the order
internal const val NEWEST_FIRST = " ORDER BY f.publishedAtMillis DESC, f.fetchedAtMillis DESC, f.source, f.itemId LIMIT :limit"

// why: a misdated publication after the tolerance is ordered and cut off by when it was first seen; undated rows always use that time
internal const val RECENT_TIME = "CASE WHEN f.publishedAtMillis IS NOT NULL AND f.publishedAtMillis <= :recentNowMillis + $FUTURE_TOLERANCE " +
    "THEN f.publishedAtMillis ELSE f.firstSeenAtMillis END"

internal const val RECENT_FIRST = " ORDER BY $RECENT_TIME DESC, f.source, f.itemId LIMIT :limit"

private const val DATED = "f.publishedAtMillis BETWEEN :recentSinceMillis AND :recentNowMillis + $FUTURE_TOLERANCE"
private const val UNDATED = "(f.publishedAtMillis IS NULL OR f.publishedAtMillis > :recentNowMillis + $FUTURE_TOLERANCE)"

// why: an undated or future-dated row needs a discovery time after its follow's complete baseline
private const val DISCOVERED = "EXISTS (SELECT 1 FROM follow_states fs WHERE fs.source = f.source AND fs.creatorId = f.creatorId AND fs.baselineComplete = 1 AND f.firstSeenAtMillis > fs.baselineAtMillis)"

/** The window as one condition on the row `f`, for a better copy, which is looked up by its key. */
internal const val RECENT_CLAUSE = " AND (($DATED) OR (f.firstSeenAtMillis >= :recentSinceMillis AND $UNDATED AND $DISCOVERED))"

/** How [FeedDao] matches a subscription against the `members` keys of a group: source and creator id joined by char 31. */
internal fun SubKey.feedKey(): String = "$source${Char(31)}$creatorId"

private const val SERIES_TITLE = "COALESCE(json_extract(f.episode, '$.seriesTitle'), '')"

// why: a GLOB with a class per letter is slow over every row (#2129), and a text of ASCII alone, as many characters as bytes, is matched the same by
// instr over its lower case, for a word of ASCII alone (`w.value`, else null). A text with a NUL has more bytes than characters too, so GLOB reads it
// why: not octet_length, which the SQLite that Room verifies queries with at build time does not have
private const val TITLE_HAS = "CASE WHEN w.value IS NOT NULL AND length(CAST(f.title AS BLOB)) = length(f.title) THEN instr(lower(f.title), w.value) > 0 ELSE f.title GLOB w.key END"
private const val CREATOR_HAS = "CASE WHEN w.value IS NOT NULL AND length(CAST(f.creatorName AS BLOB)) = length(f.creatorName) THEN instr(lower(f.creatorName), w.value) > 0 ELSE f.creatorName GLOB w.key END"
private const val SERIES_HAS = "CASE WHEN w.value IS NOT NULL AND length(CAST($SERIES_TITLE AS BLOB)) = length($SERIES_TITLE) THEN instr(lower($SERIES_TITLE), w.value) > 0 ELSE $SERIES_TITLE GLOB w.key END"

// why: a word is looked for in each text by itself, as TextSearch does in Kotlin. A text after a NUL is not searched, as when the three were joined
private const val WORD_FOUND = "($TITLE_HAS) OR (($CREATOR_HAS) AND instr(f.title, char(0)) = 0) " +
    "OR (($SERIES_HAS) AND instr(f.title, char(0)) = 0 AND instr(f.creatorName, char(0)) = 0)"

// why: a flag per set, because an empty set means "any" and not "none"; a group's members come computed in Kotlin (rule, adds and bans,
// docs/library.md), already with their linked subscriptions (docs/library.md)

// why: the members of the groups come as one JSON array each, since a list binds one variable per member and use, and SQLite takes 32,766 of them

/** What the user picked: the group and channel, media, sources, frequencies and words the row `f` must fit. */
private const val FEED_PICKS =
    "(:noGroup OR ((:allChannels OR (f.source IN (:memberSources) AND f.creatorId IN (SELECT value FROM json_each(:memberCreators)) " +
        "AND (f.source || char(31) || f.creatorId) IN (SELECT value FROM json_each(:members)))) " +
        "AND (:anyGroupSource OR f.source IN (:groupSources)) AND (:anyGroupType OR f.type IN (:groupTypes)))) " +
        // why: a group of some types only leaves out what it would keep in, so its members are listed once per type
        "AND (:anyExcludedGroup OR ((f.source || char(31) || f.creatorId) NOT IN (SELECT value FROM json_each(:excludedGroupMembers)) " +
        "AND (f.source || char(31) || f.creatorId || char(31) || f.type) NOT IN (SELECT value FROM json_each(:excludedGroupMembers)))) " +
        // why: Series is a media pick of its own, so a video or live is matched by it or by its type, never by both
        "AND (:anyType OR CASE WHEN $SERIES_ROW THEN :series ELSE f.type IN (:types) END) " +
        "AND (:anyExcludedType OR NOT CASE WHEN $SERIES_ROW THEN :excludedSeries ELSE f.type IN (:excludedTypes) END) " +
        "AND (:anySource OR f.source IN (:sources)) " +
        "AND (:anyExcludedSource OR f.source NOT IN (:excludedSources)) " +
        "AND (:anyFrequency OR (SELECT $FREQUENCY_OF_GAP FROM subscriptions s WHERE s.source = f.source AND s.creatorId = f.creatorId) IN (:frequencies)) " +
        "AND (:anyExcludedFrequency OR COALESCE((SELECT $FREQUENCY_OF_GAP FROM subscriptions s WHERE s.source = f.source AND s.creatorId = f.creatorId), '') NOT IN (:excludedFrequencies)) " +
        "AND (:anyText OR NOT EXISTS (SELECT 1 FROM json_each(:text) w WHERE NOT ($WORD_FOUND)))"

/** What the switches of Distractions and Hide finished leave of the rows `f`. */
private const val FEED_RULES = " AND (:showShorts OR f.short = 0) AND (:showLives OR f.type != 'LIVE') AND (:showMembersOnly OR f.membersOnly = 0) " +
    "AND (:showWatched OR NOT EXISTS (SELECT 1 FROM history h WHERE h.source = f.source AND h.itemId = f.itemId AND h.finished = 1))"

private const val CHANNEL_CATEGORY =
    " AND (:anyCategory OR EXISTS (SELECT 1 FROM subscriptions s WHERE s.source = f.source AND s.creatorId = f.creatorId AND s.category IN (:categories)))" +
        " AND (:anyExcludedCategory OR NOT EXISTS (SELECT 1 FROM subscriptions s WHERE s.source = f.source AND s.creatorId = f.creatorId AND s.category IN (:excludedCategories)))"

private const val ITEM_CATEGORY =
    " AND (:anyCategory OR EXISTS (SELECT 1 FROM item_categories c WHERE c.source = f.source AND c.itemId = f.itemId AND c.category IN (:categories)))" +
        " AND (:anyExcludedCategory OR NOT EXISTS (SELECT 1 FROM item_categories c WHERE c.source = f.source AND c.itemId = f.itemId AND c.category IN (:excludedCategories)))"

private const val FEED_ROWS = "SELECT f.* FROM feed_items f WHERE "

/** Whether the copy `o` of a matched item goes before its copy `m`. */
private const val BETTER_COPY = "(o.preferred > m.preferred OR (o.preferred = m.preferred AND (o.source < m.source OR (o.source = m.source AND o.itemId < m.itemId))))"

// why: one copy per matched video or entry (ADR 0006 and docs/library.md): a copy steps aside only for a better one that the picks keep too, or the
// entry would be missing from the list; the shown copy is better than the others, which go by source and item id, as in the Inbox. The rules are not
// asked again: an entry whose best copy they hide stays hidden. The Recent window is, or a copy from before it would take a newer one along. The
// better copy takes the name `f` inside, so the same picks and window read it
private const val SHOWN_COPY = " AND NOT EXISTS (SELECT 1 FROM feed_matches m JOIN feed_matches o ON o.groupKey = m.groupKey WHERE m.source = f.source AND m.itemId = f.itemId " +
    "AND $BETTER_COPY " +
    "AND EXISTS (SELECT 1 FROM feed_items f WHERE f.source = o.source AND f.itemId = o.itemId AND "

/** The follows of the rows `f` that Upcoming shows, of the sources left in it. */
private const val UPCOMING_PICKS = "(:anySource OR f.source IN (:sources)) AND f.source NOT IN (:excludedSources) " +
    "AND EXISTS (SELECT 1 FROM subscriptions s WHERE s.source = f.source AND s.creatorId = f.creatorId AND s.showInUpcoming = 1)"

internal const val FEED_WHERE = FEED_ROWS + FEED_PICKS + FEED_RULES + SHOWN_COPY + FEED_PICKS + "))"
private const val FEED_BY_CHANNEL_CATEGORY = FEED_ROWS + FEED_PICKS + CHANNEL_CATEGORY + FEED_RULES + SHOWN_COPY + FEED_PICKS + CHANNEL_CATEGORY + "))"
private const val FEED_BY_ITEM_CATEGORY = FEED_ROWS + FEED_PICKS + ITEM_CATEGORY + FEED_RULES + SHOWN_COPY + FEED_PICKS + ITEM_CATEGORY + "))"

// why: RECENT_TIME is an expression, so no index gives its order and one read would sort the whole window (#1995). Read apart, the dated rows and the
// discovered ones each come in the order of an index and stop at the limit, and only those are put together, by their row ids, so that the wide rows are
// sorted once. A `+` keeps the index of its column out, since SQLite has no statistics here to choose by
private const val RECENT_IDS = "SELECT * FROM (SELECT f.rowid AS id FROM feed_items f WHERE "
private const val RECENT_DATED = RECENT_IDS + FEED_PICKS + " AND " + DATED
private const val DATED_FIRST = " ORDER BY f.publishedAtMillis DESC, f.source, f.itemId LIMIT :limit)"

// why: the discovered rows are found by their missing date and then sorted, or read back from the last one seen: the first way reads every old one of them,
// the second every dated row seen since. The way with fewer rows to read is taken, or the second once 5,000 rows lack a usable date, where the counts,
// which read the indexes alone, stop. A limit of 0 skips the other way
private const val FEW_UNDATED = "(SELECT COUNT(*) FROM (SELECT 1 FROM feed_items f WHERE $UNDATED LIMIT 5001)) <= " +
    "(SELECT COUNT(*) FROM (SELECT 1 FROM feed_items f WHERE f.firstSeenAtMillis >= :recentSinceMillis LIMIT 5000))"
private const val RECENT_FEW = RECENT_IDS + FEED_PICKS + " AND +f.firstSeenAtMillis >= :recentSinceMillis AND " + UNDATED + " AND " + DISCOVERED
private const val FEW_FIRST = " ORDER BY +f.firstSeenAtMillis DESC, f.source, f.itemId LIMIT CASE WHEN $FEW_UNDATED THEN :limit ELSE 0 END)"
private const val RECENT_MANY = RECENT_IDS + FEED_PICKS + " AND f.firstSeenAtMillis >= :recentSinceMillis " +
    "AND (+f.publishedAtMillis IS NULL OR +f.publishedAtMillis > :recentNowMillis + $FUTURE_TOLERANCE) AND " + DISCOVERED
private const val MANY_FIRST = " ORDER BY f.firstSeenAtMillis DESC, f.source, f.itemId LIMIT CASE WHEN $FEW_UNDATED THEN 0 ELSE :limit END)"

private const val RECENT_RULES = FEED_RULES + SHOWN_COPY + FEED_PICKS + RECENT_CLAUSE + "))"
private const val RECENT_CHANNEL_RULES = CHANNEL_CATEGORY + FEED_RULES + SHOWN_COPY + FEED_PICKS + RECENT_CLAUSE + CHANNEL_CATEGORY + "))"
private const val RECENT_ITEM_RULES = ITEM_CATEGORY + FEED_RULES + SHOWN_COPY + FEED_PICKS + RECENT_CLAUSE + ITEM_CATEGORY + "))"

private const val RECENT_ROWS = ") p CROSS JOIN feed_items f ON f.rowid = p.id"

internal const val RECENT_WHERE = "SELECT f.* FROM (" + RECENT_DATED + RECENT_RULES + DATED_FIRST +
    " UNION ALL " + RECENT_FEW + RECENT_RULES + FEW_FIRST + " UNION ALL " + RECENT_MANY + RECENT_RULES + MANY_FIRST + RECENT_ROWS
private const val RECENT_BY_CHANNEL_CATEGORY = "SELECT f.* FROM (" + RECENT_DATED + RECENT_CHANNEL_RULES + DATED_FIRST +
    " UNION ALL " + RECENT_FEW + RECENT_CHANNEL_RULES + FEW_FIRST + " UNION ALL " + RECENT_MANY + RECENT_CHANNEL_RULES + MANY_FIRST + RECENT_ROWS
private const val RECENT_BY_ITEM_CATEGORY = "SELECT f.* FROM (" + RECENT_DATED + RECENT_ITEM_RULES + DATED_FIRST +
    " UNION ALL " + RECENT_FEW + RECENT_ITEM_RULES + FEW_FIRST + " UNION ALL " + RECENT_MANY + RECENT_ITEM_RULES + MANY_FIRST + RECENT_ROWS

/**
 * How many items of [type] one subscription holds in the feed, and the time of the newest, for the Automatic feed type (docs/library.md);
 * [series] of them belong to a series ([io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.isSeriesMedia]), all of them when the subscription follows one.
 */
public data class SubscriptionTypeCount(val source: String, val creatorId: String, val type: ContentType, val items: Int, val newestMillis: Long, val series: Int = 0)

// why: the counts come off the covering index alone; only a channel's videos and lives are looked up row by row, for the entries among them
internal const val TYPE_COUNTS = "SELECT f.source, f.creatorId, f.type, COUNT(*) AS items, MAX(COALESCE(f.publishedAtMillis, f.fetchedAtMillis)) AS newestMillis, " +
    "CASE WHEN f.type NOT IN ('VIDEO', 'LIVE') THEN 0 " +
    "WHEN EXISTS (SELECT 1 FROM subscriptions s WHERE s.source = f.source AND s.creatorId = f.creatorId AND s.kind = 'SERIES') THEN COUNT(*) " +
    "ELSE (SELECT COUNT(*) FROM feed_items e WHERE e.source = f.source AND e.creatorId = f.creatorId AND e.type = f.type " +
    "AND (e.episode IS NOT NULL OR e.kind = 'SERIES')) END AS series " +
    "FROM feed_items f GROUP BY f.source, f.creatorId, f.type"

/** One subscription's newest upload time in the feed, watched or not. */
public data class SubscriptionNewestUpload(val source: String, val creatorId: String, val newestMillis: Long)

/** A feed item that came out, with whether its history row says it was [opened] and [finished]. */
public data class ReleasedItem(@Embedded val item: FeedItem, val opened: Boolean, val finished: Boolean)

/** One of the age ratings the feed items of a follow have. */
public data class FeedRating(val source: String, val creatorId: String, val contentRating: ContentRating?)

/** One known upload's publish time, for the upload cadence. */
public data class PublishedAt(val source: String, val creatorId: String, val publishedAtMillis: Long)

/** A follow (source and creator id) with at least one feed row on this device. */
public data class FeedSubscription(val source: String, val creatorId: String)

/** One feed row that is an entry of a series, without its display fields. */
public data class FeedEntry(val source: String, val itemId: String, @ColumnInfo(name = "episode") val entry: EntryRef?)

/** How many feed items of [type] a subscription holds, and the time of its newest one, for the subscription's family and upload gap. */
public data class TypeCount(val type: ContentType, val items: Int, val newestMillis: Long)

@Dao
public interface FeedDao {
    @Query("SELECT * FROM feed_items ORDER BY publishedAtMillis DESC, fetchedAtMillis DESC")
    public fun observe(): Flow<List<FeedItem>>

    /**
     * The newest [limit] items that pass the group, the filter's types and sources, and [text] (the words as `TextSearch.globs` gives them,
     * each found in the title, channel or series title); [members], [memberCreators] and [excludedGroupMembers] are JSON arrays too. See `FeedReads` for the arguments.
     */
    @Query(FEED_WHERE + NEWEST_FIRST)
    public fun observeFiltered(
        noGroup: Boolean,
        allChannels: Boolean,
        members: String,
        memberSources: List<String>,
        memberCreators: String,
        anyGroupSource: Boolean,
        groupSources: List<String>,
        anyGroupType: Boolean,
        groupTypes: List<String>,
        anyExcludedGroup: Boolean,
        excludedGroupMembers: String,
        anyType: Boolean,
        types: List<String>,
        series: Boolean,
        anyExcludedType: Boolean,
        excludedTypes: List<String>,
        excludedSeries: Boolean,
        anySource: Boolean,
        sources: List<String>,
        anyExcludedSource: Boolean,
        excludedSources: List<String>,
        showShorts: Boolean,
        showLives: Boolean,
        showMembersOnly: Boolean,
        showWatched: Boolean,
        anyFrequency: Boolean,
        frequencies: List<String>,
        anyExcludedFrequency: Boolean,
        excludedFrequencies: List<String>,
        anyText: Boolean,
        text: String,
        limit: Int,
    ): Flow<List<FeedItem>>

    /**
     * Like [observeFiltered] for the Recent view: [RECENT_CLAUSE] keeps rows published or first seen in the window, with
     * discovery times only after their follow's complete baseline. Rows are ordered by recency time ([RECENT_TIME]), then source
     * and id. [FeedItem] stays the table row and has no `discovered` flag, so a caller tells a discovery time from a publication
     * time when `publishedAtMillis` is null or after `recentNowMillis` plus one day.
     */
    @Query(RECENT_WHERE + RECENT_FIRST)
    public fun observeFilteredRecent(
        noGroup: Boolean,
        allChannels: Boolean,
        members: String,
        memberSources: List<String>,
        memberCreators: String,
        anyGroupSource: Boolean,
        groupSources: List<String>,
        anyGroupType: Boolean,
        groupTypes: List<String>,
        anyExcludedGroup: Boolean,
        excludedGroupMembers: String,
        anyType: Boolean,
        types: List<String>,
        series: Boolean,
        anyExcludedType: Boolean,
        excludedTypes: List<String>,
        excludedSeries: Boolean,
        anySource: Boolean,
        sources: List<String>,
        anyExcludedSource: Boolean,
        excludedSources: List<String>,
        showShorts: Boolean,
        showLives: Boolean,
        showMembersOnly: Boolean,
        showWatched: Boolean,
        anyFrequency: Boolean,
        frequencies: List<String>,
        anyExcludedFrequency: Boolean,
        excludedFrequencies: List<String>,
        anyText: Boolean,
        text: String,
        recentSinceMillis: Long,
        recentNowMillis: Long,
        limit: Int,
    ): Flow<List<FeedItem>>

    /** Like [observeFiltered], keeping items whose subscription's category is one of [categories] and dropping ones in [excludedCategories]. */
    @Query(FEED_BY_CHANNEL_CATEGORY + NEWEST_FIRST)
    public fun observeFilteredByChannelCategory(
        noGroup: Boolean,
        allChannels: Boolean,
        members: String,
        memberSources: List<String>,
        memberCreators: String,
        anyGroupSource: Boolean,
        groupSources: List<String>,
        anyGroupType: Boolean,
        groupTypes: List<String>,
        anyExcludedGroup: Boolean,
        excludedGroupMembers: String,
        anyType: Boolean,
        types: List<String>,
        series: Boolean,
        anyExcludedType: Boolean,
        excludedTypes: List<String>,
        excludedSeries: Boolean,
        anySource: Boolean,
        sources: List<String>,
        anyExcludedSource: Boolean,
        excludedSources: List<String>,
        showShorts: Boolean,
        showLives: Boolean,
        showMembersOnly: Boolean,
        showWatched: Boolean,
        anyFrequency: Boolean,
        frequencies: List<String>,
        anyExcludedFrequency: Boolean,
        excludedFrequencies: List<String>,
        anyText: Boolean,
        text: String,
        anyCategory: Boolean,
        categories: List<String>,
        anyExcludedCategory: Boolean,
        excludedCategories: List<String>,
        limit: Int,
    ): Flow<List<FeedItem>>

    /** Like [observeFilteredRecent], keeping items whose subscription's category is one of [categories] and dropping ones in [excludedCategories]. */
    @Query(RECENT_BY_CHANNEL_CATEGORY + RECENT_FIRST)
    public fun observeFilteredByChannelCategoryRecent(
        noGroup: Boolean,
        allChannels: Boolean,
        members: String,
        memberSources: List<String>,
        memberCreators: String,
        anyGroupSource: Boolean,
        groupSources: List<String>,
        anyGroupType: Boolean,
        groupTypes: List<String>,
        anyExcludedGroup: Boolean,
        excludedGroupMembers: String,
        anyType: Boolean,
        types: List<String>,
        series: Boolean,
        anyExcludedType: Boolean,
        excludedTypes: List<String>,
        excludedSeries: Boolean,
        anySource: Boolean,
        sources: List<String>,
        anyExcludedSource: Boolean,
        excludedSources: List<String>,
        showShorts: Boolean,
        showLives: Boolean,
        showMembersOnly: Boolean,
        showWatched: Boolean,
        anyFrequency: Boolean,
        frequencies: List<String>,
        anyExcludedFrequency: Boolean,
        excludedFrequencies: List<String>,
        anyText: Boolean,
        text: String,
        anyCategory: Boolean,
        categories: List<String>,
        anyExcludedCategory: Boolean,
        excludedCategories: List<String>,
        recentSinceMillis: Long,
        recentNowMillis: Long,
        limit: Int,
    ): Flow<List<FeedItem>>

    /** Like [observeFiltered], keeping items whose own category is one of [categories] and dropping ones in [excludedCategories]. */
    @Query(FEED_BY_ITEM_CATEGORY + NEWEST_FIRST)
    public fun observeFilteredByItemCategory(
        noGroup: Boolean,
        allChannels: Boolean,
        members: String,
        memberSources: List<String>,
        memberCreators: String,
        anyGroupSource: Boolean,
        groupSources: List<String>,
        anyGroupType: Boolean,
        groupTypes: List<String>,
        anyExcludedGroup: Boolean,
        excludedGroupMembers: String,
        anyType: Boolean,
        types: List<String>,
        series: Boolean,
        anyExcludedType: Boolean,
        excludedTypes: List<String>,
        excludedSeries: Boolean,
        anySource: Boolean,
        sources: List<String>,
        anyExcludedSource: Boolean,
        excludedSources: List<String>,
        showShorts: Boolean,
        showLives: Boolean,
        showMembersOnly: Boolean,
        showWatched: Boolean,
        anyFrequency: Boolean,
        frequencies: List<String>,
        anyExcludedFrequency: Boolean,
        excludedFrequencies: List<String>,
        anyText: Boolean,
        text: String,
        anyCategory: Boolean,
        categories: List<String>,
        anyExcludedCategory: Boolean,
        excludedCategories: List<String>,
        limit: Int,
    ): Flow<List<FeedItem>>

    /** Like [observeFilteredRecent], keeping items whose own category is one of [categories] and dropping ones in [excludedCategories]. */
    @Query(RECENT_BY_ITEM_CATEGORY + RECENT_FIRST)
    public fun observeFilteredByItemCategoryRecent(
        noGroup: Boolean,
        allChannels: Boolean,
        members: String,
        memberSources: List<String>,
        memberCreators: String,
        anyGroupSource: Boolean,
        groupSources: List<String>,
        anyGroupType: Boolean,
        groupTypes: List<String>,
        anyExcludedGroup: Boolean,
        excludedGroupMembers: String,
        anyType: Boolean,
        types: List<String>,
        series: Boolean,
        anyExcludedType: Boolean,
        excludedTypes: List<String>,
        excludedSeries: Boolean,
        anySource: Boolean,
        sources: List<String>,
        anyExcludedSource: Boolean,
        excludedSources: List<String>,
        showShorts: Boolean,
        showLives: Boolean,
        showMembersOnly: Boolean,
        showWatched: Boolean,
        anyFrequency: Boolean,
        frequencies: List<String>,
        anyExcludedFrequency: Boolean,
        excludedFrequencies: List<String>,
        anyText: Boolean,
        text: String,
        anyCategory: Boolean,
        categories: List<String>,
        anyExcludedCategory: Boolean,
        excludedCategories: List<String>,
        recentSinceMillis: Long,
        recentNowMillis: Long,
        limit: Int,
    ): Flow<List<FeedItem>>

    /** Items of subscriptions with always-archive on, published after it was turned on, lives left out. */
    @Query(
        "SELECT f.* FROM feed_items f JOIN subscriptions s ON s.source = f.source AND s.creatorId = f.creatorId " +
            "WHERE s.alwaysArchiveSinceMillis IS NOT NULL AND f.publishedAtMillis > s.alwaysArchiveSinceMillis AND f.type != 'LIVE'",
    )
    public fun observeAlwaysArchive(): Flow<List<FeedItem>>

    @Query("SELECT * FROM feed_items WHERE source = :source AND creatorId = :creatorId ORDER BY publishedAtMillis DESC, fetchedAtMillis DESC")
    public fun observeByCreator(source: String, creatorId: String): Flow<List<FeedItem>>

    @Query("SELECT * FROM feed_items WHERE source = :source AND creatorId = :creatorId ORDER BY publishedAtMillis DESC, fetchedAtMillis DESC LIMIT :limit")
    public suspend fun recent(source: String, creatorId: String, limit: Int): List<FeedItem>

    @Query(
        "SELECT f.* FROM feed_items f LEFT JOIN item_categories c ON c.source = f.source AND c.itemId = f.itemId " +
            "WHERE f.source = :source AND c.itemId IS NULL AND COALESCE(f.publishedAtMillis, f.fetchedAtMillis) >= :since " +
            "ORDER BY COALESCE(f.publishedAtMillis, f.fetchedAtMillis) DESC LIMIT :limit",
    )
    public suspend fun uncategorized(source: String, since: Long, limit: Int): List<FeedItem>

    @Query("SELECT source, creatorId, publishedAtMillis FROM feed_items WHERE publishedAtMillis IS NOT NULL")
    public suspend fun publishedTimes(): List<PublishedAt>

    @Query("SELECT publishedAtMillis FROM feed_items WHERE source = :source AND creatorId = :creatorId AND publishedAtMillis IS NOT NULL")
    public suspend fun publishedTimesOf(source: String, creatorId: String): List<Long>

    /**
     * The items published from [from] to before [until], newest first, one copy of each ([SHOWN_COPY]'s order) among the follows that Upcoming shows and the sources that
     * [anySource], [sources] and [excludedSources] leave.
     */
    @Query(
        "SELECT f.*, h.itemId IS NOT NULL AS opened, COALESCE(h.finished, 0) AS finished FROM feed_items f LEFT JOIN history h ON h.source = f.source AND h.itemId = f.itemId " +
            "WHERE f.publishedAtMillis >= :from AND f.publishedAtMillis < :until AND " + UPCOMING_PICKS +
            " AND NOT EXISTS (SELECT 1 FROM feed_matches m JOIN feed_matches o ON o.groupKey = m.groupKey WHERE m.source = f.source AND m.itemId = f.itemId AND " + BETTER_COPY +
            " AND EXISTS (SELECT 1 FROM feed_items f WHERE f.source = o.source AND f.itemId = o.itemId AND " + UPCOMING_PICKS + ")) " +
            "ORDER BY f.publishedAtMillis DESC, f.source, f.itemId",
    )
    public fun observeReleased(from: Long, until: Long, anySource: Boolean, sources: List<String>, excludedSources: List<String>): Flow<List<ReleasedItem>>

    /** The items that their source dated after [now]. */
    @Query("SELECT * FROM feed_items WHERE publishedAtMillis > :now")
    public suspend fun announced(now: Long): List<FeedItem>

    @Delete public suspend fun deleteAll(items: List<FeedItem>)

    /** The ratings each follow has items of. */
    @Query("SELECT DISTINCT source, creatorId, contentRating FROM feed_items")
    public suspend fun ratings(): List<FeedRating>

    /** The count per content type of one subscription's feed items with the time of each type's newest item. */
    @Query(
        "SELECT type, COUNT(*) AS items, MAX(COALESCE(publishedAtMillis, fetchedAtMillis)) AS newestMillis " +
            "FROM feed_items WHERE source = :source AND creatorId = :creatorId GROUP BY type",
    )
    public suspend fun typeCountsOf(source: String, creatorId: String): List<TypeCount>

    /** Each subscription's item count per content type with the time of its newest item; subscriptions with no items have no row. */
    @Query(TYPE_COUNTS)
    public suspend fun typeCounts(): List<SubscriptionTypeCount>

    /** The distinct follows that have at least one feed row on this device. */
    @Query("SELECT DISTINCT source, creatorId FROM feed_items")
    public suspend fun subscriptionsWithFeed(): List<FeedSubscription>

    // why: an undated item pruned and fetched again counts as discovered again, which the Recent window bounds
    // why: only the feed row says that a pending Inbox event is a short or members-only, so without it the event would show despite the switch that hides it;
    // an event of an older follow generation shows nowhere, so its row goes
    @Query(
        "DELETE FROM feed_items WHERE fetchedAtMillis < :before AND NOT ((short = 1 OR membersOnly = 1) AND EXISTS (" +
            "SELECT 1 FROM inbox_events e JOIN follow_states fs ON fs.source = e.subSource AND fs.creatorId = e.subCreatorId AND fs.generation = e.generation " +
            "WHERE e.source = feed_items.source AND e.itemId = feed_items.itemId AND e.ackAtMillis IS NULL))",
    )
    public suspend fun deleteFetchedBefore(before: Long)

    /** How many rows of one subscription were last fetched exactly at [at]. */
    @Query("SELECT COUNT(*) FROM feed_items WHERE source = :source AND creatorId = :creatorId AND fetchedAtMillis = :at")
    public suspend fun countFetchedAt(source: String, creatorId: String, at: Long): Int

    /** Counts the rows of one subscription that were last fetched at [was] as fetched at [now]; the ones that left its upload list before keep their time. */
    @Query("UPDATE feed_items SET fetchedAtMillis = :now WHERE source = :source AND creatorId = :creatorId AND fetchedAtMillis = :was")
    public suspend fun setFetchedAt(source: String, creatorId: String, was: Long, now: Long)

    /** When any row of one subscription was last fetched, null without rows. */
    @Query("SELECT MAX(fetchedAtMillis) FROM feed_items WHERE source = :source AND creatorId = :creatorId")
    public suspend fun newestFetchedAt(source: String, creatorId: String): Long?

    /** The items of one subscription that were last fetched exactly at [at]. */
    @Query("SELECT itemId FROM feed_items WHERE source = :source AND creatorId = :creatorId AND fetchedAtMillis = :at")
    public suspend fun idsFetchedAt(source: String, creatorId: String, at: Long): List<String>

    /** Counts the items [ids] as last fetched at [at]. */
    @Query("UPDATE feed_items SET fetchedAtMillis = :at WHERE source = :source AND itemId IN (:ids)")
    public suspend fun setFetchedAt(source: String, ids: List<String>, at: Long)

    @Query("SELECT * FROM feed_items WHERE source = :source AND itemId = :itemId")
    public suspend fun get(source: String, itemId: String): FeedItem?

    /** The feed rows of one subscription that are entries of a series. */
    @Query("SELECT source, itemId, episode FROM feed_items WHERE source = :source AND creatorId = :creatorId AND episode IS NOT NULL")
    public suspend fun entriesOf(source: String, creatorId: String): List<FeedEntry>

    /** The feed items of one subscription that are entries of a series. */
    @Query("SELECT * FROM feed_items WHERE source = :source AND creatorId = :creatorId AND episode IS NOT NULL")
    public suspend fun entryItemsOf(source: String, creatorId: String): List<FeedItem>

    /** The feed's entries of every source of a work (ADR 0030). */
    @Query("SELECT f.source, f.itemId, f.episode FROM work_sources w CROSS JOIN feed_items f ON f.source = w.source AND f.creatorId = w.seriesId WHERE f.episode IS NOT NULL")
    public fun observeEntriesOfWorks(): Flow<List<FeedEntry>>

    /** Like [entriesOf], only the entries numbered [number]. */
    @Query("SELECT source, itemId, episode FROM feed_items WHERE source = :source AND creatorId = :creatorId AND json_extract(episode, '$.number') = :number")
    public suspend fun entriesOfNumber(source: String, creatorId: String, number: Double): List<FeedEntry>

    @Query("SELECT * FROM feed_items WHERE source = :source AND itemId IN (:ids)")
    public suspend fun rowsIn(source: String, ids: List<String>): List<FeedItem>

    @Query("SELECT itemId FROM feed_items WHERE source = :source AND itemId IN (:ids)")
    public suspend fun known(source: String, ids: List<String>): List<String>

    @Upsert public suspend fun upsertAll(items: List<FeedItem>)

    // why: a cheap query that emits on every feed write, for readers that recompute from the feed
    @Query("SELECT COUNT(*) FROM feed_items")
    public fun observeCount(): Flow<Int>

    // why: [members] are the `feedKey`s of the subscriptions to read; [sources] and [creators] are the same pairs apart, so the
    // (source, creatorId, ...) index narrows the scan by its first two columns and the pair check keeps it exact

    /** Each subscription's newest upload time, seen or not, among [members]; subscriptions with no feed items have no row. */
    @Query(
        "SELECT source, creatorId, MAX(COALESCE(publishedAtMillis, fetchedAtMillis)) AS newestMillis FROM feed_items " +
            "WHERE source IN (:sources) AND creatorId IN (:creators) AND (source || char(31) || creatorId) IN (:members) " +
            "GROUP BY source, creatorId",
    )
    public fun observeNewestUploads(members: List<String>, sources: List<String>, creators: List<String>): Flow<List<SubscriptionNewestUpload>>

    @Query("SELECT * FROM feed_items")
    public suspend fun list(): List<FeedItem>
}
