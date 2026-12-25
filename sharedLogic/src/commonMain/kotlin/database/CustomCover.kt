package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * An image the user chose to stand for a work instead of the source's poster (docs/library.md), keyed like a subscription: [source] and the
 * work's id there. A torrent, which has no poster, can get a frame of its video here (docs/torrents.md). Device only: not in backups or sync.
 */
@Entity(tableName = "custom_covers", primaryKeys = ["source", "refId"])
public class CustomCover(
    public val source: String,
    public val refId: String,
    public val image: ByteArray,
    public val updatedAtMillis: Long,
)

@Dao
public interface CustomCoverDao {
    @Query("SELECT * FROM custom_covers WHERE source = :source AND refId = :refId")
    public fun observe(source: String, refId: String): Flow<CustomCover?>

    @Query("SELECT * FROM custom_covers")
    public fun observeAll(): Flow<List<CustomCover>>

    @Upsert public suspend fun upsert(cover: CustomCover)

    @Query("DELETE FROM custom_covers WHERE source = :source AND refId = :refId")
    public suspend fun delete(source: String, refId: String)
}
