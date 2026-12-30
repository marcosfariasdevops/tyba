package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.Flow

/**
 * One SQL-grouped part of a pending Inbox group ([isSeries] 1 for a series work, 0 for a followed publisher): its entries of one [source],
 * [contentRating], [type] and follow ([subSource], [subCreatorId]). An entry is in exactly one part, so the counts of a group's parts add up.
 * [videoSeries] says that they are videos or lives of a series, whose family is not the one of standalone videos.
 * Read per entry, a part is one entry, with its title and creator in [entryTitle] and [entryCreator]; else both are null. [streamTimes] are the event
 * times of a live part's streams, joined by commas, for the read that tells which of them run ([InboxDao.pendingGroupParts]); null in any other.
 */
public data class InboxGroupRow(
    val isSeries: Int,
    val groupSource: String,
    val groupKeyId: String,
    val source: String,
    val contentRating: ContentRating?,
    val type: ContentType,
    val subSource: String,
    val subCreatorId: String,
    val title: String,
    val pendingCount: Int,
    val newestAtMillis: Long,
    val oldestPendingAtMillis: Long,
    val entryTitle: String? = null,
    val entryCreator: String? = null,
    val videoSeries: Boolean = false,
    val streamTimes: String? = null,
)

/**
 * One pending copy of an entry, of a follow the Inbox shows, for the reads that narrow the Inbox: [part] is the copy as a part of its group, with
 * one entry. [copyRank] is 0 for a copy of the preferred source, which goes first among the copies of [entryKey]. [shown] is what the Shorts, lives
 * and members-only switches leave, and [category] the item's own one, null when it is not known.
 */
public data class InboxCopyRow(
    val entryKey: String,
    val itemId: String,
    val copyRank: Int,
    val shown: Boolean,
    val category: String?,
    @Embedded val part: InboxGroupRow,
)

// why: an undo on one device can meet an acknowledgement of another copy from a second one; the undo wins for the whole entry, in every read
// and in the settling, or the entry would come back only when the prune deletes the acknowledged copy
private const val NOT_UNDONE: String =
    "NOT EXISTS (SELECT 1 FROM inbox_events u " +
        "JOIN follow_states fu ON fu.source = u.subSource AND fu.creatorId = u.subCreatorId AND fu.generation = u.generation " +
        "WHERE u.entryKey = e.entryKey AND u.ackAtMillis IS NULL AND u.ackOrigin = 'UNDONE')"

// why: a pending row whose entry key has an acknowledged row in a current generation is settled, not pending, unless a copy was undone
private const val ACKNOWLEDGED_TWIN: String =
    "EXISTS (SELECT 1 FROM inbox_events a " +
        "JOIN follow_states fa ON fa.source = a.subSource AND fa.creatorId = a.subCreatorId AND fa.generation = a.generation " +
        "WHERE a.entryKey = e.entryKey AND a.ackAtMillis IS NOT NULL) AND " + NOT_UNDONE
private const val PENDING_ROW: String = "e.ackAtMillis IS NULL AND NOT (" + ACKNOWLEDGED_TWIN + ")"

// why: a publication dated more than a day after it was first seen is misdated, so its discovery dates it (InboxEvent.eventAtMillis)
private const val EVENT_AT: String =
    "(CASE WHEN e.publishedAtMillis IS NOT NULL AND e.publishedAtMillis <= e.firstSeenAtMillis + 86400000 THEN e.publishedAtMillis ELSE e.firstSeenAtMillis END)"

// why: the event does not store whether an item is a short or members-only, so the feed row says it, and
// the feed's prune keeps that row while the event is pending (FeedDao.deleteFetchedBefore); an item without one shows
private const val SHOWN_KIND: String =
    "(:showLives OR e.type != 'LIVE') " +
        "AND (:showShorts OR NOT EXISTS (SELECT 1 FROM feed_items s WHERE s.source = e.source AND s.itemId = e.itemId AND s.short = 1)) " +
        "AND (:showMembersOnly OR NOT EXISTS (SELECT 1 FROM feed_items m WHERE m.source = e.source AND m.itemId = e.itemId AND m.membersOnly = 1))"

// why: "Show in Inbox" filters reads only, so a hidden follow's rows stay as they are; a follow without a subscription row counts as shown
private const val SHOWN_ROW: String =
    "NOT EXISTS (SELECT 1 FROM subscriptions s WHERE s.source = e.subSource AND s.creatorId = e.subCreatorId AND s.showInInbox = 0)"

// why: an entry key starts with the source of the preferred copy (inboxBaseKey), so 0 is a row of that source
private const val COPY_RANK: String = "(CASE WHEN instr(e.entryKey, e.source || ':') = 1 THEN 0 ELSE 1 END)"
private const val OTHER_RANK: String = "(CASE WHEN instr(o.entryKey, o.source || ':') = 1 THEN 0 ELSE 1 END)"

private const val BETTER_COPY: String =
    "SELECT 1 FROM inbox_events o " +
        "JOIN follow_states fo ON fo.source = o.subSource AND fo.creatorId = o.subCreatorId AND fo.generation = o.generation " +
        "WHERE o.entryKey = e.entryKey AND o.ackAtMillis IS NULL " +
        "AND NOT EXISTS (SELECT 1 FROM subscriptions os WHERE os.source = o.subSource AND os.creatorId = o.subCreatorId AND os.showInInbox = 0) " +
        "AND ($OTHER_RANK < $COPY_RANK OR ($OTHER_RANK = $COPY_RANK " +
        "AND (o.source < e.source OR (o.source = e.source AND o.itemId < e.itemId))))"

// why: one pending row per entry key among the shown follows, the preferred source's, then the lowest source and item id, so every list
// and count is deterministic and an entry stays while any follow that holds it is shown
private const val ONE_PER_ENTRY: String = "NOT EXISTS (" + BETTER_COPY + ")"

/** The rows the Inbox lists and counts: one pending row per logical entry, of a follow the Inbox shows. */
internal const val PENDING_ENTRY: String = SHOWN_ROW + " AND " + PENDING_ROW + " AND " + ONE_PER_ENTRY

/** Inbox events: the persistent pending publications and their acknowledgements (docs/library.md). */
@Dao
public interface InboxDao {
    // why: an event already recorded keeps its first-seen time and acknowledgement state
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertIgnore(events: List<InboxEvent>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAll(events: List<InboxEvent>)

    @Upsert public suspend fun upsertAll(events: List<InboxEvent>)

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM inbox_events WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<InboxEvent>

    @Query("SELECT * FROM inbox_events WHERE source = :source AND itemId IN (:itemIds)")
    public suspend fun among(source: String, itemIds: List<String>): List<InboxEvent>

    /** The pending events of [source]'s [itemIds] in the current generation of a follow the Inbox hides. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE e.source = :source AND e.itemId IN (:itemIds) AND e.ackAtMillis IS NULL AND NOT ($SHOWN_ROW)",
    )
    public suspend fun pendingOfHidden(source: String, itemIds: List<String>): List<InboxEvent>

    /** The feed rows that another follow delivered last of the items whose pending event the follow [subSource], [subCreatorId] has. */
    @Query(
        "SELECT i.* FROM inbox_events e JOIN feed_items i ON i.source = e.source AND i.itemId = e.itemId " +
            "WHERE e.ackAtMillis IS NULL AND e.subSource = :subSource AND e.subCreatorId = :subCreatorId AND i.creatorId != e.subCreatorId",
    )
    public suspend fun pendingDeliveredByOthers(subSource: String, subCreatorId: String): List<FeedItem>

    @Query("SELECT * FROM inbox_events ORDER BY firstSeenAtMillis DESC, source, itemId")
    public suspend fun list(): List<InboxEvent>

    /** Pending events of [generation] under one follow, none while the Inbox hides it; older generations are ignored. */
    @Query(
        "SELECT e.* FROM inbox_events e WHERE e.subSource = :subSource AND e.subCreatorId = :subCreatorId " +
            "AND e.generation = :generation AND $PENDING_ENTRY ORDER BY e.firstSeenAtMillis DESC, e.source, e.itemId",
    )
    public suspend fun pending(subSource: String, subCreatorId: String, generation: Int): List<InboxEvent>

    /**
     * Acknowledges every copy of the logical entries [entryKeys], replacing an earlier acknowledgement of another origin. A row that
     * already has [origin] stays as it is, so the progress writes of one playback do not log it for sync each time.
     */
    @Query("UPDATE inbox_events SET ackAtMillis = :atMillis, ackOrigin = :origin WHERE entryKey IN (:entryKeys) AND (ackAtMillis IS NULL OR ackOrigin IS NOT :origin)")
    public suspend fun markAck(entryKeys: List<String>, atMillis: Long, origin: InboxAckOrigin)

    @Query(
        "SELECT COUNT(DISTINCT e.entryKey) FROM inbox_events e " +
            "JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ENTRY",
    )
    public suspend fun count(): Int

    /** The current-generation events of [source]'s [itemIds], pending or acknowledged. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE e.source = :source AND e.itemId IN (:itemIds)",
    )
    public suspend fun currentEventsByItemIds(source: String, itemIds: List<String>): List<InboxEvent>

    /** The current-generation events with any of [entryKeys], pending or acknowledged. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE e.entryKey IN (:entryKeys)",
    )
    public suspend fun currentEventsByEntryKeys(entryKeys: List<String>): List<InboxEvent>

    /** The entry keys of the event rows with these exact keys. */
    @Query("SELECT DISTINCT entryKey FROM inbox_events WHERE source = :source AND itemId IN (:itemIds)")
    public suspend fun entryKeysOf(source: String, itemIds: List<String>): List<String>

    /** Moves every row under one of [oldKeys] to [entryKey], so the copies of one logical entry share a key. */
    @Query("UPDATE inbox_events SET entryKey = :entryKey WHERE entryKey IN (:oldKeys)")
    public suspend fun rekey(oldKeys: List<String>, entryKey: String)

    // why: the episode column holds EntryRef as JSON; keep '$.seriesId' in step with its field name

    /** The events of the entries of [source]'s series [seriesId], pending or acknowledged. */
    @Query("SELECT * FROM inbox_events WHERE source = :source AND json_extract(episode, '$.seriesId') = :seriesId")
    public suspend fun ofSeries(source: String, seriesId: String): List<InboxEvent>

    /** Moves one row to [entryKey]. */
    @Query("UPDATE inbox_events SET entryKey = :entryKey WHERE source = :source AND itemId = :itemId")
    public suspend fun setEntryKey(source: String, itemId: String, entryKey: String)

    /** Deletes the pending events of one follow. */
    @Query("DELETE FROM inbox_events WHERE subSource = :subSource AND subCreatorId = :subCreatorId AND ackAtMillis IS NULL")
    public suspend fun deletePending(subSource: String, subCreatorId: String)

    /** Deletes the pending events of these items, whichever follow they came from. */
    @Query("DELETE FROM inbox_events WHERE source = :source AND itemId IN (:itemIds) AND ackAtMillis IS NULL")
    public suspend fun deletePendingItems(source: String, itemIds: List<String>)

    /**
     * The parts of the pending groups with counts and event-time ranges, computed in SQL; only current follow generations count. A part has
     * one source and rating, so the content gate decides on whole parts and no read goes through every event. With [perEntry] each part is
     * one entry with its title and creator, for the hidden words, which cannot be matched in the database.
     */
    @Query(
        "SELECT " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN 1 ELSE 0 END AS isSeries, " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN e.source ELSE e.subSource END AS groupSource, " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN json_extract(e.episode, '$.seriesId') ELSE e.subCreatorId END AS groupKeyId, " +
            "e.source AS source, e.contentRating AS contentRating, e.type AS type, e.subSource AS subSource, e.subCreatorId AS subCreatorId, " +
            "COALESCE(MAX(CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN json_extract(e.episode, '$.seriesTitle') ELSE e.creatorName END), '') AS title, " +
            "COUNT(DISTINCT e.entryKey) AS pendingCount, " +
            "MAX($EVENT_AT) AS newestAtMillis, " +
            "MIN($EVENT_AT) AS oldestPendingAtMillis, " +
            "MAX(CASE WHEN :perEntry THEN e.title END) AS entryTitle, " +
            "MAX(CASE WHEN :perEntry THEN e.creatorName END) AS entryCreator, " +
            "GROUP_CONCAT(CASE WHEN e.type = 'LIVE' THEN $EVENT_AT END) AS streamTimes, " +
            "$SERIES_EVENT AS videoSeries " +
            "FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ENTRY AND $SHOWN_KIND GROUP BY isSeries, groupSource, groupKeyId, e.source, e.contentRating, e.type, e.subSource, e.subCreatorId, videoSeries, " +
            "CASE WHEN :perEntry THEN e.itemId ELSE '' END",
    )
    public suspend fun pendingGroupParts(showShorts: Boolean, showLives: Boolean, showMembersOnly: Boolean, perEntry: Boolean): List<InboxGroupRow>

    /**
     * Every pending copy of the follows the Inbox shows, without its display fields. A filter keeps or drops each copy before one of them stands for
     * the entry, so an entry is not lost when the filter leaves out the copy the unfiltered list shows.
     */
    @Query(
        "SELECT e.entryKey AS entryKey, e.itemId AS itemId, $COPY_RANK AS copyRank, ($SHOWN_KIND) AS shown, c.category AS category, " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN 1 ELSE 0 END AS isSeries, " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN e.source ELSE e.subSource END AS groupSource, " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN json_extract(e.episode, '$.seriesId') ELSE e.subCreatorId END AS groupKeyId, " +
            "e.source AS source, e.contentRating AS contentRating, e.type AS type, e.subSource AS subSource, e.subCreatorId AS subCreatorId, " +
            "COALESCE(CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN json_extract(e.episode, '$.seriesTitle') ELSE e.creatorName END, '') AS title, " +
            "1 AS pendingCount, $EVENT_AT AS newestAtMillis, $EVENT_AT AS oldestPendingAtMillis, " +
            "e.title AS entryTitle, e.creatorName AS entryCreator, $SERIES_EVENT AS videoSeries " +
            "FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "LEFT JOIN item_categories c ON c.source = e.source AND c.itemId = e.itemId " +
            "WHERE $SHOWN_ROW AND $PENDING_ROW",
    )
    public suspend fun pendingCopies(showShorts: Boolean, showLives: Boolean, showMembersOnly: Boolean): List<InboxCopyRow>

    /** Pending events of one series work, in reading order. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ENTRY AND $SHOWN_KIND AND e.source = :source AND json_extract(e.episode, '$.seriesId') = :seriesId " +
            "ORDER BY COALESCE(json_extract(e.episode, '$.section'), 0) ASC, COALESCE(json_extract(e.episode, '$.number'), 0) ASC, " +
            "e.firstSeenAtMillis ASC, e.source ASC, e.itemId ASC",
    )
    public fun observeSeriesEntries(source: String, seriesId: String, showShorts: Boolean, showLives: Boolean, showMembersOnly: Boolean): Flow<List<InboxEvent>>

    /** Pending events of one followed publisher without an entry, newest event first. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ENTRY AND $SHOWN_KIND AND e.subSource = :subSource AND e.subCreatorId = :subCreatorId " +
            "AND json_extract(e.episode, '$.seriesId') IS NULL " +
            "ORDER BY $EVENT_AT DESC, e.firstSeenAtMillis DESC, e.source ASC, e.itemId ASC",
    )
    public fun observePublisherEntries(subSource: String, subCreatorId: String, showShorts: Boolean, showLives: Boolean, showMembersOnly: Boolean): Flow<List<InboxEvent>>

    /**
     * The pending entries the Inbox lists of the follows whose `feedKey`s are [members], dated at or after [sinceMillis], for the Feed's highlights. A copy on
     * one of [excludedSources] stands for no entry, so the entry keeps its next copy, as in the Inbox under the same picks.
     */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $SHOWN_ROW AND $PENDING_ROW AND NOT EXISTS ($BETTER_COPY AND o.subSource NOT IN (:excludedSources)) AND $SHOWN_KIND " +
            "AND (e.subSource || char(31) || e.subCreatorId) IN (:members) AND $EVENT_AT >= :sinceMillis",
    )
    public fun observePendingSince(members: List<String>, excludedSources: List<String>, sinceMillis: Long, showShorts: Boolean, showLives: Boolean, showMembersOnly: Boolean): Flow<List<InboxEvent>>

    /** The pending events of [entryKeys] in their follows' current generations, those of follows the Inbox hides included, so a copy never outlives its entry. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ROW AND e.entryKey IN (:entryKeys)",
    )
    public suspend fun pendingByEntryKeys(entryKeys: List<String>): List<InboxEvent>

    /** The pending entries the Inbox lists under one series work, optionally only those older than [olderThanMillis]. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ENTRY AND $SHOWN_KIND AND e.source = :source AND json_extract(e.episode, '$.seriesId') = :seriesId " +
            "AND (:olderThanMillis IS NULL OR $EVENT_AT < :olderThanMillis)",
    )
    public suspend fun pendingOfSeries(
        source: String,
        seriesId: String,
        olderThanMillis: Long?,
        showShorts: Boolean,
        showLives: Boolean,
        showMembersOnly: Boolean,
    ): List<InboxEvent>

    /** The pending entries the Inbox lists under one publisher, optionally only those older than [olderThanMillis]. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ENTRY AND $SHOWN_KIND AND e.subSource = :subSource AND e.subCreatorId = :subCreatorId " +
            "AND json_extract(e.episode, '$.seriesId') IS NULL " +
            "AND (:olderThanMillis IS NULL OR $EVENT_AT < :olderThanMillis)",
    )
    public suspend fun pendingOfPublisher(
        subSource: String,
        subCreatorId: String,
        olderThanMillis: Long?,
        showShorts: Boolean,
        showLives: Boolean,
        showMembersOnly: Boolean,
    ): List<InboxEvent>

    /** Gives the pending rows with a history row of the same item its time and [origin], except the ones marked [undone]. */
    @Query(
        "UPDATE inbox_events SET ackOrigin = :origin, " +
            "ackAtMillis = (SELECT h.lastWatchedAtMillis FROM history h WHERE h.source = inbox_events.source AND h.itemId = inbox_events.itemId) " +
            "WHERE ackAtMillis IS NULL AND ackOrigin IS NOT :undone " +
            "AND EXISTS (SELECT 1 FROM history h WHERE h.source = inbox_events.source AND h.itemId = inbox_events.itemId)",
    )
    public suspend fun settleWatched(origin: InboxAckOrigin, undone: InboxAckOrigin)

    /** The pending rows whose entry key has an acknowledged row in a current generation, those of an entry with an undone copy left out: the rows the reads count as settled. */
    @Query("SELECT e.* FROM inbox_events e WHERE e.ackAtMillis IS NULL AND $ACKNOWLEDGED_TWIN")
    public suspend fun pendingWithAcknowledgedTwin(): List<InboxEvent>

    /**
     * The pending events, except the ones marked [undone], that an acknowledged event of the same match group may settle, or one of the
     * same entry number in the same media link (another release of a matched entry has no match row). Both are only candidates: the
     * caller compares them by their copies. Every subquery follows an index or runs once, so the cost does not grow with the pending rows
     * times the acknowledged ones.
     */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE e.ackAtMillis IS NULL AND e.ackOrigin IS NOT :undone AND (" +
            "EXISTS (SELECT 1 FROM feed_matches m JOIN feed_matches o ON o.groupKey = m.groupKey " +
            "JOIN inbox_events a ON a.source = o.source AND a.itemId = o.itemId " +
            "JOIN follow_states fa ON fa.source = a.subSource AND fa.creatorId = a.subCreatorId AND fa.generation = a.generation " +
            "WHERE m.source = e.source AND m.itemId = e.itemId AND a.ackAtMillis IS NOT NULL) " +
            "OR EXISTS (SELECT 1 FROM media_link_members m WHERE m.source = e.source AND m.refId = e.creatorId " +
            "AND m.linkId || ':' || json_extract(e.episode, '$.number') IN (" +
            "SELECT o.linkId || ':' || json_extract(a.episode, '$.number') FROM inbox_events a " +
            "JOIN follow_states fa ON fa.source = a.subSource AND fa.creatorId = a.subCreatorId AND fa.generation = a.generation " +
            "JOIN media_link_members o ON o.source = a.source AND o.refId IN (a.creatorId, json_extract(a.episode, '$.seriesId')) " +
            "WHERE a.ackAtMillis IS NOT NULL AND json_extract(a.episode, '$.number') IS NOT NULL)))",
    )
    public suspend fun pendingWithAcknowledgedCandidate(undone: InboxAckOrigin): List<InboxEvent>

    /** The earliest acknowledged row of [entryKey] in its follow's current generation. */
    @Query(
        "SELECT a.* FROM inbox_events a JOIN follow_states fa ON fa.source = a.subSource AND fa.creatorId = a.subCreatorId AND fa.generation = a.generation " +
            "WHERE a.entryKey = :entryKey AND a.ackAtMillis IS NOT NULL ORDER BY a.ackAtMillis ASC, a.source ASC, a.itemId ASC LIMIT 1",
    )
    public suspend fun acknowledgedTwinOf(entryKey: String): InboxEvent?

    /** Gives a still-pending row its acknowledged twin's acknowledgement, before the prune could remove the twin. */
    @Query("UPDATE inbox_events SET ackAtMillis = :atMillis, ackOrigin = :origin WHERE source = :source AND itemId = :itemId AND ackAtMillis IS NULL")
    public suspend fun settleAckById(source: String, itemId: String, atMillis: Long, origin: InboxAckOrigin?)

    /** Acknowledges exact rows by key, replacing an earlier acknowledgement of another origin. */
    @Query(
        "UPDATE inbox_events SET ackAtMillis = :atMillis, ackOrigin = :origin " +
            "WHERE source = :source AND itemId IN (:itemIds) AND (ackAtMillis IS NULL OR ackOrigin IS NOT :origin)",
    )
    public suspend fun markAckByIds(source: String, itemIds: List<String>, atMillis: Long, origin: InboxAckOrigin)

    /** Clears the acknowledgement of exact rows by key while they still hold [atMillis] and [origin], and marks them [undone]. */
    @Query(
        "UPDATE inbox_events SET ackAtMillis = NULL, ackOrigin = :undone " +
            "WHERE source = :source AND itemId IN (:itemIds) AND ackAtMillis = :atMillis AND ackOrigin = :origin",
    )
    public suspend fun clearAckByIds(
        source: String,
        itemIds: List<String>,
        atMillis: Long,
        origin: InboxAckOrigin,
        undone: InboxAckOrigin,
    )

    /** Deletes acknowledged events older than [cutoff]; pending events are never deleted. */
    @Query("DELETE FROM inbox_events WHERE ackAtMillis IS NOT NULL AND ackAtMillis < :cutoff")
    public suspend fun deleteAckedBefore(cutoff: Long): Int

    @Query("DELETE FROM inbox_events")
    public suspend fun deleteAll()
}
