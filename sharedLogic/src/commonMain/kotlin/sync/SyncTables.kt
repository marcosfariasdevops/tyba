package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * The latest change of one synced row (ADR 0028): its primary key as a JSON array, the hybrid timestamp and device that wrote it,
 * and its content as a JSON object ([row]; null for a tombstone). [seq] numbers entries on this device, so a peer can ask for what came after.
 */
@Entity(tableName = "sync_log", primaryKeys = ["tbl", "pk"], indices = [Index("seq", unique = true)])
public data class SyncLogEntry(
    val tbl: String,
    val pk: String,
    val ts: Long,
    val device: String,
    val deleted: Boolean,
    val seq: Long,
    val row: String?,
)

/** One row, present once sync is on: this device's id, the hybrid clock, and whether rows from a peer are being applied (the triggers stay quiet then). */
@Entity(tableName = "sync_state")
public data class SyncState(
    @PrimaryKey val id: Int = 0,
    val device: String,
    val clock: Long = 0,
    val applying: Boolean = false,
    // why: the highest seq ever given on this device; it never goes back, so a pruned entry's number is not reused
    @ColumnInfo(defaultValue = "0") val lastSeq: Long = 0,
)

/** A member of the sync group; synced, so every member learns of a new one. [certificate]: base64 DER, its key is the device's identity. */
@Entity(tableName = "sync_devices")
public data class SyncDevice(
    @PrimaryKey val id: String,
    val name: String,
    val certificate: String,
    val addedAtMillis: Long,
)

/** What this device knows about reaching another member; never synced. [cursor]: the last `seq` received from it. */
@Entity(tableName = "sync_peers")
public data class SyncPeer(
    @PrimaryKey val deviceId: String,
    val address: String? = null,
    val cursor: Long = 0,
    val lastSeenAtMillis: Long? = null,
    val lastAddress: String? = null,
    /** The peer's database version at the last hello, so the device list can say which one to update. */
    val dbVersion: Int? = null,
)

@Dao
public interface SyncDao {
    @Query("SELECT * FROM sync_state WHERE id = 0")
    public suspend fun state(): SyncState?

    @Upsert public suspend fun putState(s: SyncState)

    @Query("SELECT COALESCE(MAX(seq), 0) FROM sync_log")
    public fun observeLastSeq(): Flow<Long>

    @Query("SELECT COALESCE(MAX(seq), 0) FROM sync_log")
    public suspend fun lastSeq(): Long

    @Query("SELECT * FROM sync_log WHERE seq > :after AND device != :skipDevice ORDER BY seq LIMIT :limit")
    public suspend fun after(after: Long, skipDevice: String, limit: Int): List<SyncLogEntry>

    @Query("SELECT * FROM sync_log WHERE seq > :after AND device != :skipDevice AND tbl IN (:tables) ORDER BY seq LIMIT :limit")
    public suspend fun afterIn(after: Long, skipDevice: String, tables: List<String>, limit: Int): List<SyncLogEntry>

    @Query("SELECT COUNT(*) FROM sync_log WHERE seq > :after AND device != :skipDevice AND tbl IN (:tables)")
    public suspend fun countAfter(after: Long, skipDevice: String, tables: List<String>): Long

    @Query("SELECT COUNT(*) FROM sync_log")
    public fun observeSize(): Flow<Long>

    @Query("SELECT * FROM sync_log WHERE tbl = :tbl AND pk = :pk")
    public suspend fun entry(tbl: String, pk: String): SyncLogEntry?

    @Query("DELETE FROM sync_log WHERE deleted = 1 AND ts < :before")
    public suspend fun dropTombstones(before: Long)

    @Query("SELECT * FROM sync_devices ORDER BY addedAtMillis, id")
    public fun observeDevices(): Flow<List<SyncDevice>>

    @Query("SELECT * FROM sync_devices ORDER BY addedAtMillis, id")
    public suspend fun devices(): List<SyncDevice>

    @Query("SELECT * FROM sync_devices WHERE id = :id")
    public suspend fun device(id: String): SyncDevice?

    @Upsert public suspend fun putDevice(d: SyncDevice)

    @Query("DELETE FROM sync_devices WHERE id = :id")
    public suspend fun deleteDevice(id: String)

    @Query("SELECT * FROM sync_peers")
    public fun observePeers(): Flow<List<SyncPeer>>

    @Query("SELECT * FROM sync_peers WHERE deviceId = :id")
    public suspend fun peer(id: String): SyncPeer?

    @Upsert public suspend fun putPeer(p: SyncPeer)

    /** Moves a peer's cursor forward to [cursor] (never back) in one statement. */
    @Query("UPDATE sync_peers SET cursor = MAX(cursor, :cursor), lastSeenAtMillis = :at WHERE deviceId = :id")
    public suspend fun advanceCursor(id: String, cursor: Long, at: Long)

    @Query("DELETE FROM sync_peers WHERE deviceId = :id")
    public suspend fun deletePeer(id: String)
}
