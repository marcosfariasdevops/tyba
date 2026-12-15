package io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomCover
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomCoverDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PinnedThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PinnedThumbnailDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.StoredThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.StoredThumbnailDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CUSTOM_COVER_MAX_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CoverRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.looksLikeImage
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

    /** Every pinned image by item, for a ViewModel that draws a whole list of items from one query. */
    public fun pinnedThumbnails(): Flow<Map<ItemKey, ByteArray>>

    /** Pins [image] (the variant [variantId], or the source's own when null) for item [itemId] on [source]. */
    public suspend fun setPinnedThumbnail(source: String, itemId: String, variantId: String?, image: ByteArray)

    /** Drops the pin for item [itemId] on [source], back to the source's own image. */
    public suspend fun clearPinnedThumbnail(source: String, itemId: String)

    /** The variants kept on disk for item [itemId] on [source], by variant id. */
    public fun storedThumbnails(source: String, itemId: String): Flow<Map<String, ByteArray>>

    /** Keeps [images] (variant id to its bytes) for item [itemId] on [source], preserving previously stored variants so losing ones survive after the source drops them. */
    public suspend fun storeThumbnailVariants(source: String, itemId: String, images: Map<String, ByteArray>)
}

/** [ArtworkRepository] over the Room custom cover, pinned thumbnail and stored thumbnail tables. */
internal class RoomArtworkRepository(
    private val covers: CustomCoverDao,
    private val pins: PinnedThumbnailDao,
    private val stored: StoredThumbnailDao,
    /** [Clock]. */
    private val clock: () -> Long,
) : ArtworkRepository {

    override fun customCover(source: String, refId: String): Flow<ByteArray?> = covers.observe(source, refId).map { it?.image }

    override fun customCovers(): Flow<Map<Pair<String, String>, ByteArray>> = covers.observeAll().map { l -> l.associate { (it.source to it.refId) to it.image } }

    override suspend fun setCustomCover(source: String, refId: String, image: ByteArray) {
        if (image.size > CUSTOM_COVER_MAX_BYTES) throw CoverRejected(CoverRejected.Reason.TOO_LARGE)
        if (!looksLikeImage(image)) throw CoverRejected(CoverRejected.Reason.NOT_AN_IMAGE)
        covers.upsert(CustomCover(source, refId, image, clock()))
    }

    override suspend fun resetCustomCover(source: String, refId: String): Unit = covers.delete(source, refId)

    override fun pinnedThumbnailRow(source: String, itemId: String): Flow<PinnedThumbnail?> = pins.observe(source, itemId)

    override fun pinnedThumbnail(source: String, itemId: String): Flow<ByteArray?> = pinnedThumbnailRow(source, itemId).map { it?.image }

    override fun pinnedThumbnails(): Flow<Map<ItemKey, ByteArray>> = pins.observeAll().map { l -> l.associate { ItemKey(it.source, it.itemId) to it.image } }

    override suspend fun setPinnedThumbnail(source: String, itemId: String, variantId: String?, image: ByteArray) {
        pins.upsert(PinnedThumbnail(source, itemId, variantId, image, clock()))
    }

    override suspend fun clearPinnedThumbnail(source: String, itemId: String) {
        pins.delete(source, itemId)
    }

    override fun storedThumbnails(source: String, itemId: String): Flow<Map<String, ByteArray>> = stored.observe(source, itemId).map { l -> l.associate { it.variantId to it.image } }

    override suspend fun storeThumbnailVariants(source: String, itemId: String, images: Map<String, ByteArray>) {
        val now = clock()
        if (images.isNotEmpty()) stored.upsertAll(images.map { (id, bytes) -> StoredThumbnail(source, itemId, id, bytes, now) })
    }
}
