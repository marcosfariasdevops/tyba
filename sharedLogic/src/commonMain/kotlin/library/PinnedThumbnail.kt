package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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

    @Upsert public suspend fun upsert(row: PinnedThumbnail)

    @Query("DELETE FROM pinned_thumbnails WHERE source = :source AND itemId = :itemId")
    public suspend fun delete(source: String, itemId: String)
}

/** The pin row (variant id and image) for item [itemId] on [source], or null. */
public fun Library.pinnedThumbnailRow(source: String, itemId: String): Flow<PinnedThumbnail?> = db.pinnedThumbnails().observe(source, itemId)

/** The image the user pinned for item [itemId] on [source], or null to show the source's own. */
public fun Library.pinnedThumbnail(source: String, itemId: String): Flow<ByteArray?> = pinnedThumbnailRow(source, itemId).map { it?.image }

/** Pins [image] (the variant [variantId], or the source's own when null) for item [itemId] on [source]. */
public suspend fun Library.setPinnedThumbnail(source: String, itemId: String, variantId: String?, image: ByteArray) {
    db.pinnedThumbnails().upsert(PinnedThumbnail(source, itemId, variantId, image, clock()))
}

/** Drops the pin for item [itemId] on [source], back to the source's own image. */
public suspend fun Library.clearPinnedThumbnail(source: String, itemId: String) {
    db.pinnedThumbnails().delete(source, itemId)
}
