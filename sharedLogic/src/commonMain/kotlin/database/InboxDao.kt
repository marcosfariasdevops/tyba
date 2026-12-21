package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** One SQL-grouped pending Inbox group: [isSeries] 1 for a series work, 0 for a followed publisher. */
public data class InboxGroupRow(
    val isSeries: Int,
    val groupSource: String,
    val groupKeyId: String,
    val title: String,
    val pendingCount: Int,
    val newestAtMillis: Long,
    val oldestPendingAtMillis: Long,
)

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

    /** Pending events of [generation] under one follow; older generations are ignored. */
    @Query(
        "SELECT * FROM inbox_events WHERE subSource = :subSource AND subCreatorId = :subCreatorId " +
            "AND generation = :generation AND ackAtMillis IS NULL ORDER BY firstSeenAtMillis DESC, source, itemId",
    )
    public suspend fun pending(subSource: String, subCreatorId: String, generation: Int): List<InboxEvent>

    /** Acknowledges every pending copy of the logical entries [entryKeys]. */
    @Query("UPDATE inbox_events SET ackAtMillis = :atMillis, ackOrigin = :origin WHERE entryKey IN (:entryKeys) AND ackAtMillis IS NULL")
    public suspend fun markAck(entryKeys: List<String>, atMillis: Long, origin: InboxAckOrigin)

    @Query("SELECT COUNT(*) FROM inbox_events WHERE ackAtMillis IS NULL")
    public suspend fun count(): Int

    /** The logical-entry keys that already have an event in [generation], pending or acknowledged. */
    @Query("SELECT entryKey FROM inbox_events WHERE entryKey IN (:entryKeys) AND generation = :generation")
    public suspend fun entryKeysInGeneration(entryKeys: List<String>, generation: Int): List<String>

    /** Deletes the pending events of one follow. */
    @Query("DELETE FROM inbox_events WHERE subSource = :subSource AND subCreatorId = :subCreatorId AND ackAtMillis IS NULL")
    public suspend fun deletePending(subSource: String, subCreatorId: String)

    /** The pending groups with counts and event-time ranges, computed in SQL; only current follow generations count. */
    @Query(
        "SELECT " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN 1 ELSE 0 END AS isSeries, " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN e.source ELSE e.subSource END AS groupSource, " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN json_extract(e.episode, '$.seriesId') ELSE e.subCreatorId END AS groupKeyId, " +
            "COALESCE(MAX(CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN json_extract(e.episode, '$.seriesTitle') ELSE e.creatorName END), '') AS title, " +
            "COUNT(*) AS pendingCount, " +
            "MAX(CASE WHEN e.publishedAtMillis IS NOT NULL AND e.publishedAtMillis <= e.firstSeenAtMillis + 86400000 THEN e.publishedAtMillis ELSE e.firstSeenAtMillis END) AS newestAtMillis, " +
            "MIN(CASE WHEN e.publishedAtMillis IS NOT NULL AND e.publishedAtMillis <= e.firstSeenAtMillis + 86400000 THEN e.publishedAtMillis ELSE e.firstSeenAtMillis END) AS oldestPendingAtMillis " +
            "FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE e.ackAtMillis IS NULL GROUP BY isSeries, groupSource, groupKeyId",
    )
    public fun observePendingGroups(): Flow<List<InboxGroupRow>>

    /** Pending events of one series work, in reading order. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE e.ackAtMillis IS NULL AND e.source = :source AND json_extract(e.episode, '$.seriesId') = :seriesId " +
            "ORDER BY COALESCE(json_extract(e.episode, '$.section'), 0) ASC, COALESCE(json_extract(e.episode, '$.number'), 0) ASC, " +
            "e.firstSeenAtMillis ASC, e.source ASC, e.itemId ASC",
    )
    public fun observeSeriesEntries(source: String, seriesId: String): Flow<List<InboxEvent>>

    /** Pending events of one followed publisher without an entry, newest event first. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE e.ackAtMillis IS NULL AND e.subSource = :subSource AND e.subCreatorId = :subCreatorId " +
            "AND json_extract(e.episode, '$.seriesId') IS NULL " +
            "ORDER BY (CASE WHEN e.publishedAtMillis IS NOT NULL AND e.publishedAtMillis <= e.firstSeenAtMillis + 86400000 THEN e.publishedAtMillis ELSE e.firstSeenAtMillis END) DESC, " +
            "e.firstSeenAtMillis DESC, e.source ASC, e.itemId ASC",
    )
    public fun observePublisherEntries(subSource: String, subCreatorId: String): Flow<List<InboxEvent>>

    /** The number of pending groups, computed in SQL. */
    @Query(
        "SELECT COUNT(*) FROM (SELECT 1 FROM inbox_events e " +
            "JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE e.ackAtMillis IS NULL GROUP BY " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN 1 ELSE 0 END, " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN e.source ELSE e.subSource END, " +
            "CASE WHEN json_extract(e.episode, '$.seriesId') IS NOT NULL THEN json_extract(e.episode, '$.seriesId') ELSE e.subCreatorId END)",
    )
    public fun observePendingGroupCount(): Flow<Int>

    /** The pending events of [entryKeys] in their follows' current generations. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE e.ackAtMillis IS NULL AND e.entryKey IN (:entryKeys)",
    )
    public suspend fun pendingByEntryKeys(entryKeys: List<String>): List<InboxEvent>

    /** The pending events of one series work, optionally only those older than [olderThanMillis]. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE e.ackAtMillis IS NULL AND e.source = :source AND json_extract(e.episode, '$.seriesId') = :seriesId " +
            "AND (:olderThanMillis IS NULL OR (CASE WHEN e.publishedAtMillis IS NOT NULL AND e.publishedAtMillis <= e.firstSeenAtMillis + 86400000 " +
            "THEN e.publishedAtMillis ELSE e.firstSeenAtMillis END) < :olderThanMillis)",
    )
    public suspend fun pendingOfSeries(source: String, seriesId: String, olderThanMillis: Long?): List<InboxEvent>

    /** The pending events of one publisher, optionally only those older than [olderThanMillis]. */
    @Query(
        "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation " +
            "WHERE e.ackAtMillis IS NULL AND e.subSource = :subSource AND e.subCreatorId = :subCreatorId " +
            "AND json_extract(e.episode, '$.seriesId') IS NULL " +
            "AND (:olderThanMillis IS NULL OR (CASE WHEN e.publishedAtMillis IS NOT NULL AND e.publishedAtMillis <= e.firstSeenAtMillis + 86400000 " +
            "THEN e.publishedAtMillis ELSE e.firstSeenAtMillis END) < :olderThanMillis)",
    )
    public suspend fun pendingOfPublisher(subSource: String, subCreatorId: String, olderThanMillis: Long?): List<InboxEvent>

    /** Acknowledges exact rows by key. */
    @Query("UPDATE inbox_events SET ackAtMillis = :atMillis, ackOrigin = :origin WHERE source = :source AND itemId IN (:itemIds) AND ackAtMillis IS NULL")
    public suspend fun markAckByIds(source: String, itemIds: List<String>, atMillis: Long, origin: InboxAckOrigin)

    /** Clears the acknowledgement of exact rows by key. */
    @Query("UPDATE inbox_events SET ackAtMillis = NULL, ackOrigin = NULL WHERE source = :source AND itemId IN (:itemIds) AND ackAtMillis IS NOT NULL")
    public suspend fun clearAckByIds(source: String, itemIds: List<String>)

    /** Deletes acknowledged events older than [cutoff]; pending events are never deleted. */
    @Query("DELETE FROM inbox_events WHERE ackAtMillis IS NOT NULL AND ackAtMillis < :cutoff")
    public suspend fun deleteAckedBefore(cutoff: Long): Int

    @Query("DELETE FROM inbox_events")
    public suspend fun deleteAll()
}
