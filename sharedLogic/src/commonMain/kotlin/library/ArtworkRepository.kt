package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The images the user keeps on the device for works and items (docs/library.md): custom covers, pinned thumbnails and stored
 * thumbnail variants. Device only: none of them is in backups or sync.
 */
public interface ArtworkRepository {
    /** The image the user chose for work [refId] on [source], or null to show the source's own. */
    public fun customCover(source: String, refId: String): Flow<ByteArray?>

    /** Every custom cover, by source and work id, for lists that show many works. */
    public fun customCovers(): Flow<Map<Pair<String, String>, ByteArray>>

    /** Makes [image] the cover of work [refId] on [source]; throws [CoverRejected] for a file that is no image or is too large. */
    public suspend fun setCustomCover(source: String, refId: String, image: ByteArray)

    /** Goes back to the source's poster for work [refId] on [source]. */
    public suspend fun resetCustomCover(source: String, refId: String)

    /** The pin row (variant id and image) for item [itemId] on [source], or null. */
    public fun pinnedThumbnailRow(source: String, itemId: String): Flow<PinnedThumbnail?>

    /** The image the user pinned for item [itemId] on [source], or null to show the source's own. */
    public fun pinnedThumbnail(source: String, itemId: String): Flow<ByteArray?>

    /** Pins [image] (the variant [variantId], or the source's own when null) for item [itemId] on [source]. */
    public suspend fun setPinnedThumbnail(source: String, itemId: String, variantId: String?, image: ByteArray)

    /** Drops the pin for item [itemId] on [source], back to the source's own image. */
    public suspend fun clearPinnedThumbnail(source: String, itemId: String)

    /** The variants kept on disk for item [itemId] on [source], by variant id. */
    public fun storedThumbnails(source: String, itemId: String): Flow<Map<String, ByteArray>>

    /** Keeps [images] (variant id to its bytes) for item [itemId] on [source], preserving previously stored variants so losing ones survive after the source drops them. */
    public suspend fun storeThumbnailVariants(source: String, itemId: String, images: Map<String, ByteArray>)
}

/** [ArtworkRepository] over the Room custom cover, pinned thumbnail and stored thumbnail tables of [library]. */
// why: takes Library for its clock, which is not an artwork row
internal class RoomArtworkRepository(private val library: Library) : ArtworkRepository {
    private val db get() = library.db

    override fun customCover(source: String, refId: String): Flow<ByteArray?> = db.customCovers().observe(source, refId).map { it?.image }

    override fun customCovers(): Flow<Map<Pair<String, String>, ByteArray>> = db.customCovers().observeAll().map { l -> l.associate { (it.source to it.refId) to it.image } }

    override suspend fun setCustomCover(source: String, refId: String, image: ByteArray) {
        if (image.size > CUSTOM_COVER_MAX_BYTES) throw CoverRejected(CoverRejected.Reason.TOO_LARGE)
        if (!looksLikeImage(image)) throw CoverRejected(CoverRejected.Reason.NOT_AN_IMAGE)
        db.customCovers().upsert(CustomCover(source, refId, image, library.clock()))
    }

    override suspend fun resetCustomCover(source: String, refId: String): Unit = db.customCovers().delete(source, refId)

    override fun pinnedThumbnailRow(source: String, itemId: String): Flow<PinnedThumbnail?> = db.pinnedThumbnails().observe(source, itemId)

    override fun pinnedThumbnail(source: String, itemId: String): Flow<ByteArray?> = pinnedThumbnailRow(source, itemId).map { it?.image }

    override suspend fun setPinnedThumbnail(source: String, itemId: String, variantId: String?, image: ByteArray) {
        db.pinnedThumbnails().upsert(PinnedThumbnail(source, itemId, variantId, image, library.clock()))
    }

    override suspend fun clearPinnedThumbnail(source: String, itemId: String) {
        db.pinnedThumbnails().delete(source, itemId)
    }

    override fun storedThumbnails(source: String, itemId: String): Flow<Map<String, ByteArray>> = db.storedThumbnails().observe(source, itemId).map { l -> l.associate { it.variantId to it.image } }

    override suspend fun storeThumbnailVariants(source: String, itemId: String, images: Map<String, ByteArray>) {
        val now = library.clock()
        if (images.isNotEmpty()) db.storedThumbnails().upsertAll(images.map { (id, bytes) -> StoredThumbnail(source, itemId, id, bytes, now) })
    }
}
