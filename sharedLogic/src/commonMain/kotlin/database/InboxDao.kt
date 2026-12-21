package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert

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

    @Query("DELETE FROM inbox_events")
    public suspend fun deleteAll()
}
