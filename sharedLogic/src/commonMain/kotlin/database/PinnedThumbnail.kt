package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * A thumbnail variant the user pinned for an item (docs/library.md), with the image's bytes kept on the device so it survives the source
 * dropping a losing variant. Device only: not in backups or sync.
 */
@Entity(tableName = "pinned_thumbnails", primaryKeys = ["source", "itemId"])
public class PinnedThumbnail(
    public val source: String,
    public val itemId: String,
    /** The variant pinned, or null for the source's own thumbnail. */
    public val variantId: String?,
    public val image: ByteArray,
    public val updatedAtMillis: Long,
)

@Dao
public interface PinnedThumbnailDao {
    @Query("SELECT * FROM pinned_thumbnails WHERE source = :source AND itemId = :itemId")
    public fun observe(source: String, itemId: String): Flow<PinnedThumbnail?>

    @Query("SELECT source, itemId AS id, updatedAtMillis FROM pinned_thumbnails")
    public fun observeAll(): Flow<List<ImageStamp>>

    @Query("SELECT image FROM pinned_thumbnails WHERE source = :source AND itemId = :itemId")
    public suspend fun image(source: String, itemId: String): ByteArray?

    @Query("SELECT updatedAtMillis FROM pinned_thumbnails WHERE source = :source AND itemId = :itemId")
    public suspend fun storedAt(source: String, itemId: String): Long?

    @Upsert public suspend fun upsert(row: PinnedThumbnail)

    @Query("DELETE FROM pinned_thumbnails WHERE source = :source AND itemId = :itemId")
    public suspend fun delete(source: String, itemId: String)
}
