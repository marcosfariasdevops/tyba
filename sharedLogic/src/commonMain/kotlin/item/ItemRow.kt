package io.gitlab.marcosfariasdev.tyba.sharedlogic.item

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ThumbnailVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.withoutTorrentLink

/**
 * The item fields every row that snapshots an item carries, under the names its columns already have.
 * Rows implement it by overriding their own vals, so no column changes (ADR 0019).
 */
public interface ItemRow {
    public val source: String
    public val itemId: String
    public val type: ContentType
    public val title: String
    public val url: String
    public val creatorId: String?
    public val creatorName: String?
    public val thumbnail: String?
    public val durationSeconds: Long?

    /** The sizes of [thumbnail] (API 1.16.0), picked at display time; empty for rows that have none. */
    public val thumbnails: List<SizedImage> get() = emptyList()

    /** False for rows that do not store it. */
    public val membersOnly: Boolean get() = false

    /** Null for rows that do not store it. */
    public val entry: EntryRef? get() = null

    /** Every channel the item credits (API 1.37.0); empty for rows that carry only the single [creatorId]/[creatorName]. */
    public val creators: List<CreatorRef> get() = emptyList()

    /** The distinct thumbnail variants of the item (API 1.38.0); empty for rows that carry only [thumbnails]. */
    public val thumbnailVariants: List<ThumbnailVariant> get() = emptyList()

    /** The item's age rating when the source gave one; null for rows that do not store it (docs/library.md). */
    public val contentRating: ContentRating? get() = null

    /** [ItemKind.SERIES] for a card standing for a whole series (API 1.24.0); [ItemKind.MEDIA] for rows that do not store it. */
    public val itemKind: ItemKind get() = ItemKind.MEDIA
}

/** The one conversion from a stored row to what the player and the cards take. An item another device or person sent comes without the link of a torrent (docs/torrents.md). */
public fun ItemRow.toPlayItem(): PlayItem = when (this) {
    is PlayItem -> this
    is WireItem -> converted().withoutTorrentLink()
    else -> converted()
}

private fun ItemRow.converted() = PlayItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, membersOnly, entry = entry, thumbnails = thumbnails, creators = creators, thumbnailVariants = thumbnailVariants, contentRating = contentRating, kind = itemKind, origin = ItemOrigin.ROW)

/** The playlist row for this item at [position]. */
public fun ItemRow.toPlaylistEntry(playlistId: Long, position: Int, addedAtMillis: Long): PlaylistEntry = PlaylistEntry(playlistId, source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, position, addedAtMillis, entry, thumbnails, contentRating, kind = itemKind)
