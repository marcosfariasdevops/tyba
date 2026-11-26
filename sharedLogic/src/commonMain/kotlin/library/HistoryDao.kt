package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY lastWatchedAtMillis DESC")
    public fun observe(): Flow<List<HistoryEntry>>

    @Query("SELECT * FROM history ORDER BY lastWatchedAtMillis DESC")
    public suspend fun list(): List<HistoryEntry>

    @Query("SELECT * FROM history WHERE source = :source AND itemId = :itemId")
    public suspend fun get(source: String, itemId: String): HistoryEntry?

    @Query("SELECT * FROM history WHERE source = :source AND itemId IN (:itemIds)")
    public fun observeOf(source: String, itemIds: List<String>): Flow<List<HistoryEntry>>

    @Upsert public suspend fun upsert(entry: HistoryEntry)

    // why: the newest row of each device names it, so a removed device keeps its last known name
    @Query(
        "SELECT deviceId, deviceName, MAX(atMillis) AS atMillis FROM (SELECT deviceId, deviceName, lastWatchedAtMillis AS atMillis FROM history " +
            "UNION ALL SELECT deviceId, deviceName, endedAtMillis AS atMillis FROM watch_sessions) GROUP BY deviceId",
    )
    public fun observeDevices(): Flow<List<SeenDevice>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAll(entries: List<HistoryEntry>)

    // why: the episode column holds EntryRef as JSON; keep '$.seriesId' in step with its field name
    @Query("SELECT * FROM history WHERE source = :source AND json_extract(episode, '$.seriesId') = :seriesId ORDER BY lastWatchedAtMillis DESC LIMIT 1")
    public fun observeLastOfSeries(source: String, seriesId: String): Flow<HistoryEntry?>

    @Query("SELECT * FROM history WHERE source = :source AND json_extract(episode, '$.seriesId') = :seriesId")
    public fun observeOfSeries(source: String, seriesId: String): Flow<List<HistoryEntry>>

    @Query("DELETE FROM history WHERE source = :source AND itemId = :itemId")
    public suspend fun delete(source: String, itemId: String)

    @Query("DELETE FROM history")
    public suspend fun deleteAll()

    @Query("SELECT DISTINCT source FROM history")
    public suspend fun sources(): List<String>

    @Query("DELETE FROM history WHERE source = :source AND lastWatchedAtMillis < :before")
    public suspend fun deleteOlderThan(source: String, before: Long): Int

    @Query("DELETE FROM history WHERE source = :source")
    public suspend fun deleteForSource(source: String)
}
