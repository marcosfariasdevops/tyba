package io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomCover
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomCoverDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ImageStamp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PinnedThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PinnedThumbnailDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.StoredThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.StoredThumbnailDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSourceDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.homeKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The images the user keeps on the device for works and items (docs/library.md): custom covers, pinned thumbnails and stored
 * thumbnail variants. Device only: none of them is in backups or sync.
 */
public interface ArtworkRepository {
    /** The image the user chose for the work that [refId] on [source] is a source of (ADR 0030), or the frame of its video that a torrent got, or null to show the source's own. */
    public fun customCover(source: String, refId: String): Flow<KeptImage?>

    /** Every custom cover, by source and work id, a work's under each of its sources, for lists that show many works. */
    public fun customCovers(): Flow<Map<Pair<String, String>, KeptImage>>

    /** Makes [image] the cover of work [refId] on [source]; throws [CoverRejected] for a file that is no image or is too large. */
    public suspend fun setCustomCover(source: String, refId: String, image: ByteArray)

    /** Goes back to the source's poster for work [refId] on [source]. */
    public suspend fun resetCustomCover(source: String, refId: String)

    /** The pin row (variant id and image) for item [itemId] on [source], or null. */
    public fun pinnedThumbnailRow(source: String, itemId: String): Flow<PinnedThumbnail?>

    /** The image the user pinned for item [itemId] on [source], or null to show the source's own. */
    public fun pinnedThumbnail(source: String, itemId: String): Flow<ByteArray?>

    /** Every pinned image by item, for a ViewModel that draws a whole list of items from one query. */
    public fun pinnedThumbnails(): Flow<Map<ItemKey, KeptImage>>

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
    private val works: WorkSourceDao,
    /** [Clock]. */
    private val clock: () -> Long,
) : ArtworkRepository {

    override fun customCover(source: String, refId: String): Flow<KeptImage?> = covers.observeWork(source, refId).map { it?.cover() }.distinctUntilChanged()

    override fun customCovers(): Flow<Map<Pair<String, String>, KeptImage>> = combine(covers.observeAll(), works.observeLinks()) { stamps, links ->
        val own = stamps.associate { (it.source to it.id) to it.cover() }
        val joined = links.filter { it.source != it.homeSource || it.seriesId != it.homeSeriesId }
        val shared = joined.mapNotNull { link -> own[link.homeSource to link.homeSeriesId]?.let { (link.source to link.seriesId) to it } }
        own - joined.map { it.source to it.seriesId }.toSet() + shared
    }.distinctUntilChanged()

    override suspend fun setCustomCover(source: String, refId: String, image: ByteArray) {
        if (image.size > CUSTOM_COVER_MAX_BYTES) throw CoverRejected(CoverRejected.Reason.TOO_LARGE)
        if (!looksLikeImage(image)) throw CoverRejected(CoverRejected.Reason.NOT_AN_IMAGE)
        val home = works.homeKey(source, refId)
        covers.upsert(CustomCover(home.source, home.seriesId, image, after(covers.storedAt(home.source, home.seriesId))))
    }

    override suspend fun resetCustomCover(source: String, refId: String): Unit = works.homeKey(source, refId).let { covers.delete(it.source, it.seriesId) }

    override fun pinnedThumbnailRow(source: String, itemId: String): Flow<PinnedThumbnail?> = pins.observe(source, itemId)

    override fun pinnedThumbnail(source: String, itemId: String): Flow<ByteArray?> = pinnedThumbnailRow(source, itemId).map { it?.image }

    override fun pinnedThumbnails(): Flow<Map<ItemKey, KeptImage>> = pins.observeAll().map { l -> l.associate { ItemKey(it.source, it.id) to it.pin() } }.distinctUntilChanged()

    override suspend fun setPinnedThumbnail(source: String, itemId: String, variantId: String?, image: ByteArray) {
        pins.upsert(PinnedThumbnail(source, itemId, variantId, image, after(pins.storedAt(source, itemId))))
    }

    override suspend fun clearPinnedThumbnail(source: String, itemId: String) {
        pins.delete(source, itemId)
    }

    override fun storedThumbnails(source: String, itemId: String): Flow<Map<String, ByteArray>> = stored.observe(source, itemId).map { l -> l.associate { it.variantId to it.image } }

    override suspend fun storeThumbnailVariants(source: String, itemId: String, images: Map<String, ByteArray>) {
        val now = clock()
        if (images.isNotEmpty()) stored.upsertAll(images.map { (id, bytes) -> StoredThumbnail(source, itemId, id, bytes, now) })
    }

    private fun ImageStamp.cover() = KeptImage(key("cover")) { covers.image(source, id) }

    private fun ImageStamp.pin() = KeptImage(key("pin")) { pins.image(source, id) }

    // why: a source and an id can hold any text, so the source's length keeps two pairs from reading as one key
    private fun ImageStamp.key(kind: String) = "$kind:$updatedAtMillis:${source.length}:$source:$id"

    // why: the time tells an image from the stored one it replaces ([KeptImage.key]), also when the clock was turned back or did not move between them; [last] is null after a reset, and only the clock tells those two apart
    private fun after(last: Long?): Long = maxOf(clock(), (last ?: 0) + 1)
}
