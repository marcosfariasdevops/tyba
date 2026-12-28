package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * The latest change of one synced row (ADR 0007): its primary key as a JSON array, the hybrid timestamp and device that wrote it,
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

/** A device removed from the group; synced, so every member refuses its [SyncDevice] row until it is paired again. */
@Entity(tableName = "sync_removed")
public data class SyncRemoval(
    @PrimaryKey val id: String,
    val removedAtMillis: Long,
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

    /** Entries past [after] that [skipDevice] did not write; distrusted entries (timestamp 0, ADR 0007) and rows set aside (docs/sync.md) are never sent. */
    @Query("SELECT * FROM sync_log WHERE seq > :after AND device != :skipDevice AND ts > 0 AND tbl NOT LIKE 'aside:%' ORDER BY seq LIMIT :limit")
    public suspend fun after(after: Long, skipDevice: String, limit: Int): List<SyncLogEntry>

    // why: the plus keeps tbl off the (tbl, pk) index, which makes SQLite read and sort every entry of the tables for each page; the walk by seq reads the page

    /** As [after], only of [tables]; distrusted entries (ADR 0007) are never sent. */
    @Query("SELECT * FROM sync_log WHERE seq > :after AND device != :skipDevice AND ts > 0 AND +tbl IN (:tables) ORDER BY seq LIMIT :limit")
    public suspend fun afterIn(after: Long, skipDevice: String, tables: List<String>, limit: Int): List<SyncLogEntry>

    /** How many entries [afterIn] would return without a limit; distrusted entries (ADR 0007) are never sent. */
    @Query("SELECT COUNT(*) FROM sync_log WHERE seq > :after AND device != :skipDevice AND ts > 0 AND +tbl IN (:tables)")
    public suspend fun countAfter(after: Long, skipDevice: String, tables: List<String>): Long

    /** Entries of one [table] past [after], whoever wrote them, read through the key's index: for a table with few entries in a long log. */
    @Query("SELECT * FROM sync_log WHERE tbl = :table AND seq > :after AND ts > 0 ORDER BY seq LIMIT :limit")
    public suspend fun ofTable(after: Long, table: String, limit: Int): List<SyncLogEntry>

    /** How many entries of [tables] are past [after], whoever wrote them, counted through the key's index. */
    @Query("SELECT COUNT(*) FROM sync_log WHERE tbl IN (:tables) AND seq > :after AND ts > 0")
    public suspend fun countOfTables(after: Long, tables: List<String>): Long

    @Query("SELECT COUNT(*) FROM sync_log")
    public fun observeSize(): Flow<Long>

    /** Live entries that await the user's review (timestamp -1, docs/library.md), oldest first. */
    @Query("SELECT * FROM sync_log WHERE deleted = 0 AND ts = -1 ORDER BY seq")
    public fun observeReview(): Flow<List<SyncLogEntry>>

    /** Whether a row of [tbl] with a key from [from] to before [to] is kept here unsent, as distrusted (timestamp 0) or awaiting review (-1). */
    @Query("SELECT EXISTS(SELECT 1 FROM sync_log WHERE tbl = :tbl AND pk >= :from AND pk < :to AND deleted = 0 AND ts <= 0)")
    public suspend fun holdsBack(tbl: String, from: String, to: String): Boolean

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

    @Query("SELECT * FROM sync_removed")
    public fun observeRemovals(): Flow<List<SyncRemoval>>

    @Query("SELECT * FROM sync_removed")
    public suspend fun removals(): List<SyncRemoval>

    @Query("SELECT * FROM sync_removed WHERE id = :id")
    public suspend fun removed(id: String): SyncRemoval?

    /** Records [id] as removed and deletes its device row in one transaction. */
    @Transaction
    public suspend fun removeDevice(id: String, at: Long) {
        putRemoval(SyncRemoval(id, at))
        deleteDevice(id)
    }

    /** Renames a member; does nothing when it is not (or no longer) one, so a rename never brings a removed device back. */
    @Query("UPDATE sync_devices SET name = :name WHERE id = :id")
    public suspend fun renameDevice(id: String, name: String)

    @Upsert public suspend fun putRemoval(r: SyncRemoval)

    @Query("DELETE FROM sync_removed WHERE id = :id")
    public suspend fun deleteRemoval(id: String)

    @Query("SELECT * FROM sync_peers")
    public fun observePeers(): Flow<List<SyncPeer>>

    @Query("SELECT * FROM sync_peers WHERE deviceId = :id")
    public suspend fun peer(id: String): SyncPeer?

    @Upsert public suspend fun putPeer(p: SyncPeer)

    /** Moves a peer's cursor forward to [cursor] (never back) in one statement. */
    @Query("UPDATE sync_peers SET cursor = MAX(cursor, :cursor), lastSeenAtMillis = :at WHERE deviceId = :id")
    public suspend fun advanceCursor(id: String, cursor: Long, at: Long)

    /** Sets the manual address of a peer without touching its other columns. */
    @Query("INSERT INTO sync_peers (deviceId, address, cursor) VALUES (:id, :address, 0) ON CONFLICT(deviceId) DO UPDATE SET address = excluded.address")
    public suspend fun setAddress(id: String, address: String?)

    /** Records where a peer was reached and its database version, without touching its other columns. */
    @Query("INSERT INTO sync_peers (deviceId, lastAddress, dbVersion, cursor) VALUES (:id, :address, :dbVersion, 0) ON CONFLICT(deviceId) DO UPDATE SET lastAddress = COALESCE(excluded.lastAddress, lastAddress), dbVersion = excluded.dbVersion")
    public suspend fun reached(id: String, address: String?, dbVersion: Int)

    /** Records the database version of a known peer. */
    @Query("UPDATE sync_peers SET dbVersion = :dbVersion WHERE deviceId = :id")
    public suspend fun setDbVersion(id: String, dbVersion: Int)

    @Query("DELETE FROM sync_peers WHERE deviceId = :id")
    public suspend fun deletePeer(id: String)
}
