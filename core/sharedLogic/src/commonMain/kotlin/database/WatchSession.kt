package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.ItemDevice
import kotlinx.coroutines.flow.Flow

/** One stretch of real playback of an item: from loading it until another item, close or end. [watchedMillis] counts only time the picture moved. */
@Entity(tableName = "watch_sessions", primaryKeys = ["source", "itemId", "startedAtMillis"], indices = [Index("startedAtMillis")])
public data class WatchSession(
    val source: String,
    val itemId: String,
    val type: ContentType,
    val title: String,
    val creatorId: String? = null,
    val creatorName: String? = null,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val watchedMillis: Long,
    /** The device it played on (docs/sync.md): its sync id and its name then; null for sessions from before database 24. */
    val deviceId: String? = null,
    val deviceName: String? = null,
)

@Dao
public interface WatchSessionDao {
    @Upsert public suspend fun upsert(row: WatchSession)

    /** Adds the [rows] whose key is new; a stored one stays as it is. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertAll(rows: List<WatchSession>)

    @Query("SELECT * FROM watch_sessions WHERE startedAtMillis >= :since ORDER BY startedAtMillis")
    public fun observeSince(since: Long): Flow<List<WatchSession>>

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM watch_sessions WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<WatchSession>

    @Query("SELECT * FROM watch_sessions")
    public suspend fun list(): List<WatchSession>

    @Query("SELECT DISTINCT source, itemId, deviceId FROM watch_sessions WHERE deviceId IS NOT NULL")
    public fun observeItemDevices(): Flow<List<ItemDevice>>

    @Query("DELETE FROM watch_sessions WHERE source = :source AND itemId = :itemId")
    public suspend fun deleteForItem(source: String, itemId: String)

    @Query("DELETE FROM watch_sessions")
    public suspend fun deleteAll()

    @Query("DELETE FROM watch_sessions WHERE source = :source")
    public suspend fun deleteForSource(source: String)
}
