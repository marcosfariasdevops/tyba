package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * An image of one thumbnail variant the user chose to keep on the device (docs/library.md), keyed by the item and the variant. Device
 * only: not in backups or sync. A single pin per item lives in [PinnedThumbnail]; this keeps every variant an item offered.
 */
@Entity(tableName = "stored_thumbnails", primaryKeys = ["source", "itemId", "variantId"])
public class StoredThumbnail(
    public val source: String,
    public val itemId: String,
    public val variantId: String,
    public val image: ByteArray,
    public val updatedAtMillis: Long,
)

@Dao
public interface StoredThumbnailDao {
    @Query("SELECT * FROM stored_thumbnails WHERE source = :source AND itemId = :itemId")
    public fun observe(source: String, itemId: String): Flow<List<StoredThumbnail>>

    @Upsert public suspend fun upsertAll(rows: List<StoredThumbnail>)

    @Query("DELETE FROM stored_thumbnails WHERE source = :source AND itemId = :itemId")
    public suspend fun delete(source: String, itemId: String)
}

/** Whether every variant's image is kept on disk once an item's variants are viewed (docs/library.md); device only. */
public val SaveThumbnailVariantsPref: Pref<Boolean> = boolPref("device.thumbnails.saveVariants", PrefScope.DEVICE, false)

/** The variants kept on disk for item [itemId] on [source], by variant id. */
public fun Library.storedThumbnails(source: String, itemId: String): Flow<Map<String, ByteArray>> = db.storedThumbnails().observe(source, itemId).map { l -> l.associate { it.variantId to it.image } }

/** Keeps [images] (variant id to its bytes) for item [itemId] on [source], preserving previously stored variants so losing ones survive after the source drops them. */
public suspend fun Library.storeThumbnailVariants(source: String, itemId: String, images: Map<String, ByteArray>) {
    val now = clock()
    if (images.isNotEmpty()) db.storedThumbnails().upsertAll(images.map { (id, bytes) -> StoredThumbnail(source, itemId, id, bytes, now) })
}
