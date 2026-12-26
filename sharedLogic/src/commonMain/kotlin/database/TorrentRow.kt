package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * A torrent the person added (docs/torrents.md), by its info hash: the [magnet] link that finds it, the `.torrent` [file] it came as, if any, and the list of its [files] as JSON once known. [frame] is
 * the hash of the frame of its video that became its cover, null until one did.
 */
// why: not a data class, so nothing of it is printed into a log or a crash report (ADR 0028)
@Entity(tableName = "torrents")
public class TorrentRow(
    @PrimaryKey public val id: String,
    public val magnet: String?,
    public val file: ByteArray?,
    public val name: String?,
    public val files: String?,
    public val addedAtMillis: Long,
    public val frame: String? = null,
)

/** A [TorrentRow] without its `.torrent` file, which can be megabytes long. */
public data class TorrentListed(public val id: String, public val magnet: String?, public val name: String?, public val files: String?, public val addedAtMillis: Long) {
    override fun toString(): String = "TorrentListed"
}

@Dao
public interface TorrentDao {
    @Query("SELECT id, magnet, name, files, addedAtMillis FROM torrents ORDER BY addedAtMillis DESC, id")
    public fun observeAll(): Flow<List<TorrentListed>>

    @Query("SELECT COUNT(*) FROM torrents")
    public fun count(): Flow<Int>

    @Query("SELECT id, magnet, name, files, addedAtMillis FROM torrents WHERE id = :id")
    public fun observe(id: String): Flow<TorrentListed?>

    @Query("SELECT * FROM torrents WHERE id = :id")
    public suspend fun get(id: String): TorrentRow?

    /** Adds [row] unless its torrent is there already. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun add(row: TorrentRow)

    @Query("UPDATE torrents SET files = :files WHERE id = :id")
    public suspend fun setFiles(id: String, files: String)

    /** Whether the torrent is here and neither had a frame as its cover nor has another cover; [source] is the one of its covers. */
    @Query("SELECT EXISTS(SELECT 1 FROM torrents WHERE id = :id AND frame IS NULL) AND NOT EXISTS(SELECT 1 FROM custom_covers WHERE source = :source AND refId = :id)")
    public suspend fun wantsFrame(id: String, source: String): Boolean

    @Query("SELECT frame FROM torrents WHERE id = :id")
    public suspend fun frame(id: String): String?

    @Query("UPDATE torrents SET frame = :frame WHERE id = :id")
    public suspend fun setFrame(id: String, frame: String)

    @Query("DELETE FROM torrents WHERE id = :id")
    public suspend fun delete(id: String)
}
