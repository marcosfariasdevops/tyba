package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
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
)

// why: a pending row whose entry key has an acknowledged row in a current generation is settled, not pending
private const val PENDING_ROW: String =
    "e.ackAtMillis IS NULL AND NOT EXISTS (SELECT 1 FROM inbox_events a " +
        "JOIN follow_states fa ON fa.source = a.subSource AND fa.creatorId = a.subCreatorId AND fa.generation = a.generation " +
        "WHERE a.entryKey = e.entryKey AND a.ackAtMillis IS NOT NULL)"

// why: "Show in Inbox" filters reads only, so a hidden follow's rows stay as they are; a follow without a subscription row counts as shown
private const val SHOWN_ROW: String =
    "NOT EXISTS (SELECT 1 FROM subscriptions s WHERE s.source = e.subSource AND s.creatorId = e.subCreatorId AND s.showInInbox = 0)"

// why: an entry key starts with the source of the preferred copy (inboxBaseKey), so 0 is a row of that source
private const val COPY_RANK: String = "(CASE WHEN instr(e.entryKey, e.source || ':') = 1 THEN 0 ELSE 1 END)"
private const val OTHER_RANK: String = "(CASE WHEN instr(o.entryKey, o.source || ':') = 1 THEN 0 ELSE 1 END)"

// why: one pending row per entry key among the shown follows, the preferred source's, then the lowest source and item id, so every list
// and count is deterministic and an entry stays while any follow that holds it is shown
private const val ONE_PER_ENTRY: String =
    "NOT EXISTS (SELECT 1 FROM inbox_events o " +
        "JOIN follow_states fo ON fo.source = o.subSource AND fo.creatorId = o.subCreatorId AND fo.generation = o.generation " +
        "WHERE o.entryKey = e.entryKey AND o.ackAtMillis IS NULL " +
        "AND NOT EXISTS (SELECT 1 FROM subscriptions os WHERE os.source = o.subSource AND os.creatorId = o.subCreatorId AND os.showInInbox = 0) " +
        "AND ($OTHER_RANK < $COPY_RANK OR ($OTHER_RANK = $COPY_RANK " +
        "AND (o.source < e.source OR (o.source = e.source AND o.itemId < e.itemId)))))"

/** The rows the Inbox lists and counts: one pending row per logical entry, of a follow the Inbox shows. */
private const val PENDING_ENTRY: String = SHOWN_ROW + " AND " + PENDING_ROW + " AND " + ONE_PER_ENTRY

/** Inbox events: the persistent pending publications and their acknowledgements (docs/library.md). */
@Dao
public interface InboxDao {
    // why: an event already recorded keeps its first-seen time and acknowledgement state
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertIgnore(events: List<InboxEvent>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAll(events: List<InboxEvent>)

    @Upsert public suspend fun upsertAll(events: List<InboxEvent>)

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

    /** Deletes the pending events of one follow. */
    @Query("DELETE FROM inbox_events WHERE subSource = :subSource AND subCreatorId = :subCreatorId AND ackAtMillis IS NULL")
    public suspend fun deletePending(subSource: String, subCreatorId: String)

    /**
     * The parts of the pending groups with counts and event-time ranges, computed in SQL; only current follow generations count. A part has
     * one source and rating, so the content gate decides on whole parts and no read goes through every event.
     */
    @Query(
        "SELECT " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN 1 ELSE 0 END AS isSeries, " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN e.source ELSE e.subSource END AS groupSource, " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN json_extract(e.episode, '$.seriesId') ELSE e.subCreatorId END AS groupKeyId, " +
            "e.source AS source, e.contentRating AS contentRating, e.type AS type, e.subSource AS subSource, e.subCreatorId AS subCreatorId, " +
            "COALESCE(MAX(CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN json_extract(e.episode, '$.seriesTitle') ELSE e.creatorName END), '') AS title, " +
            "COUNT(DISTINCT e.entryKey) AS pendingCount, " +
            "MAX(CASE WHEN e.publishedAtMillis IS NOT NULL AND e.publishedAtMillis <= e.firstSeenAtMillis + 86400000 THEN e.publishedAtMillis ELSE e.firstSeenAtMillis END) AS newestAtMillis, " +
            "MIN(CASE WHEN e.publishedAtMillis IS NOT NULL AND e.publishedAtMillis <= e.firstSeenAtMillis + 86400000 THEN e.publishedAtMillis ELSE e.firstSeenAtMillis END) AS oldestPendingAtMillis " +
            "FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ENTRY GROUP BY isSeries, groupSource, groupKeyId, e.source, e.contentRating, e.type, e.subSource, e.subCreatorId",
    )
    public fun observePendingGroups(): Flow<List<InboxGroupRow>>

    /** Pending events of one series work, in reading order. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ENTRY AND e.source = :source AND json_extract(e.episode, '$.seriesId') = :seriesId " +
            "ORDER BY COALESCE(json_extract(e.episode, '$.section'), 0) ASC, COALESCE(json_extract(e.episode, '$.number'), 0) ASC, " +
            "e.firstSeenAtMillis ASC, e.source ASC, e.itemId ASC",
    )
    public fun observeSeriesEntries(source: String, seriesId: String): Flow<List<InboxEvent>>

    /** Pending events of one followed publisher without an entry, newest event first. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ENTRY AND e.subSource = :subSource AND e.subCreatorId = :subCreatorId " +
            "AND json_extract(e.episode, '$.seriesId') IS NULL " +
            "ORDER BY (CASE WHEN e.publishedAtMillis IS NOT NULL AND e.publishedAtMillis <= e.firstSeenAtMillis + 86400000 THEN e.publishedAtMillis ELSE e.firstSeenAtMillis END) DESC, " +
            "e.firstSeenAtMillis DESC, e.source ASC, e.itemId ASC",
    )
    public fun observePublisherEntries(subSource: String, subCreatorId: String): Flow<List<InboxEvent>>

    /** The pending events of [entryKeys] in their follows' current generations, those of follows the Inbox hides included, so a copy never outlives its entry. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ROW AND e.entryKey IN (:entryKeys)",
    )
    public suspend fun pendingByEntryKeys(entryKeys: List<String>): List<InboxEvent>

    /** The pending entries the Inbox lists under one series work, optionally only those older than [olderThanMillis]. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ENTRY AND e.source = :source AND json_extract(e.episode, '$.seriesId') = :seriesId " +
            "AND (:olderThanMillis IS NULL OR (CASE WHEN e.publishedAtMillis IS NOT NULL AND e.publishedAtMillis <= e.firstSeenAtMillis + 86400000 " +
            "THEN e.publishedAtMillis ELSE e.firstSeenAtMillis END) < :olderThanMillis)",
    )
    public suspend fun pendingOfSeries(source: String, seriesId: String, olderThanMillis: Long?): List<InboxEvent>

    /** The pending entries the Inbox lists under one publisher, optionally only those older than [olderThanMillis]. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE $PENDING_ENTRY AND e.subSource = :subSource AND e.subCreatorId = :subCreatorId " +
            "AND json_extract(e.episode, '$.seriesId') IS NULL " +
            "AND (:olderThanMillis IS NULL OR (CASE WHEN e.publishedAtMillis IS NOT NULL AND e.publishedAtMillis <= e.firstSeenAtMillis + 86400000 " +
            "THEN e.publishedAtMillis ELSE e.firstSeenAtMillis END) < :olderThanMillis)",
    )
    public suspend fun pendingOfPublisher(subSource: String, subCreatorId: String, olderThanMillis: Long?): List<InboxEvent>

    /** Gives the pending rows with a history row of the same item its time and [origin], except the ones marked [undone]. */
    @Query(
        "UPDATE inbox_events SET ackOrigin = :origin, " +
            "ackAtMillis = (SELECT h.lastWatchedAtMillis FROM history h WHERE h.source = inbox_events.source AND h.itemId = inbox_events.itemId) " +
            "WHERE ackAtMillis IS NULL AND ackOrigin IS NOT :undone " +
            "AND EXISTS (SELECT 1 FROM history h WHERE h.source = inbox_events.source AND h.itemId = inbox_events.itemId)",
    )
    public suspend fun settleWatched(origin: InboxAckOrigin, undone: InboxAckOrigin)

    /** The pending rows whose entry key has an acknowledged row in a current generation. */
    @Query(
        "SELECT e.* FROM inbox_events e WHERE e.ackAtMillis IS NULL AND EXISTS (SELECT 1 FROM inbox_events a " +
            "JOIN follow_states fa ON fa.source = a.subSource AND fa.creatorId = a.subCreatorId AND fa.generation = a.generation " +
            "WHERE a.entryKey = e.entryKey AND a.ackAtMillis IS NOT NULL)",
    )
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
