package io.gitlab.marcosfariasdev.tyba.sharedlogic.item

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemStats
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ThumbnailVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry

/**
 * Whether a [PlayItem] was made from a stored row ([toPlayItem]), which keeps only its extension's id. It is no part of which item it is, so
 * every origin equals every other.
 */
public class ItemOrigin private constructor(public val storedRow: Boolean) {
    override fun equals(other: Any?): Boolean = other is ItemOrigin

    override fun hashCode(): Int = 0

    public companion object {
        public val SOURCE: ItemOrigin = ItemOrigin(false)
        public val ROW: ItemOrigin = ItemOrigin(true)
    }
}

/** What the player, history and queue pass around: enough to resolve streams and to draw a row. */
public data class PlayItem(
    override val source: String,
    override val itemId: String,
    override val type: ContentType,
    override val title: String,
    override val url: String,
    override val creatorId: String? = null,
    override val creatorName: String? = null,
    override val thumbnail: String? = null,
    override val durationSeconds: Long? = null,
    override val membersOnly: Boolean = false,
    /** The source the item was listed under (API 1.14.0); in memory only, never stored. */
    val sourceId: String? = null,
    /** The entry this is, when it is one (API 1.24.0); stored on every row made from it. */
    override val entry: EntryRef? = null,
    /** [ItemKind.SERIES] for a card standing for a whole series (its page opens, nothing plays); stored on the feed, update, history, download, queue and playlist rows made from it. */
    val kind: ItemKind = ItemKind.MEDIA,
    /** The counts the source shows for the entry (API 1.29.0), e.g. a chapter's views; in memory only, never stored. */
    val stats: ItemStats? = null,
    /** Why the source cannot open this entry (API 1.29.0), null when it can; in memory only, never stored. */
    val unavailable: String? = null,
    /** The sizes of [thumbnail] (API 1.16.0); stored on every row made from it. */
    override val thumbnails: List<SizedImage> = emptyList(),
    /** Every channel the item credits (API 1.37.0), the primary [creatorId]/[creatorName] among them; empty: the single creator. */
    override val creators: List<CreatorRef> = emptyList(),
    /** Every distinct thumbnail variant (API 1.38.0); in memory only, never stored. */
    override val thumbnailVariants: List<ThumbnailVariant> = emptyList(),
    /** The item's age rating (docs/library.md); stored on every row made from it. */
    override val contentRating: ContentRating? = null,
    /** Where the item was made from, which the content gate reads; in memory only. */
    val origin: ItemOrigin = ItemOrigin.SOURCE,
) : ItemRow {
    override val itemKind: ItemKind get() = kind
}

/** This item, a whole work once its source says so in [detail]: a bookmark, a saved film never played and a row from an older version do not know it. */
internal fun PlayItem.markedBy(detail: Detail?): PlayItem = if (kind == ItemKind.MEDIA && detail?.item?.kind == ItemKind.WORK) copy(kind = ItemKind.WORK) else this

/** A film its source marked as one, whose card shows its cover, says so and has its length under the title; any other video can be saved as a film too. */
public val PlayItem.isMarkedFilm: Boolean get() = type == ContentType.VIDEO && kind == ItemKind.WORK

/** The channels to show for this item: [creators] when the source gave them, else its single [creatorId]/[creatorName]; empty when it names none. */
public fun PlayItem.creatorChannels(): List<CreatorRef> = creators.ifEmpty {
    creatorId?.let { listOf(CreatorRef(it, creatorName.orEmpty())) }.orEmpty()
}

/** A label for a list of channels: empty for none, the name for one, `A & B` for two and `A +N` for more. */
public fun List<CreatorRef>.channelLabel(): String = when (size) {
    0 -> ""
    1 -> first().name
    2 -> "${this[0].name} & ${this[1].name}"
    else -> "${first().name} +${size - 1}"
}

/**
 * A channel an item can open, with the source it lives on (docs/library.md): the item's own source or a copy's. [listedBy] is that copy, which the
 * content gate judges the channel by; null for a channel of the item itself, which goes by the item.
 */
public data class ChannelTarget(val source: String, val creator: CreatorRef, val listedBy: ItemRow? = null)

/** Every channel an item credits: its [creators] on [source], then each copy's channel on its own source, deduplicated. */
public fun channelTargets(source: String, creators: List<CreatorRef>, copies: List<FeedItem> = emptyList()): List<ChannelTarget> = (creators.map { ChannelTarget(source, it) } + copies.map { ChannelTarget(it.source, CreatorRef(it.creatorId, it.creatorName), listedBy = it) })
    .distinctBy { it.source to it.creator.id }

/** [channelTargets] for this item, its single creator as the fallback. */
public fun PlayItem.channelTargets(copies: List<FeedItem> = emptyList()): List<ChannelTarget> = channelTargets(source, creatorChannels(), copies)

public fun PlayItem.toQueueEntry(position: Int): QueueEntry = QueueEntry(0, position, source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, entry = entry, thumbnails = thumbnails, contentRating = contentRating, kind = kind)

public fun PlayItem.toDownloadEntry(kind: DownloadKind, audioOnly: Boolean, height: Int?, nowMillis: Long): DownloadEntry = DownloadEntry(
    source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds,
    kind = kind, audioOnly = audioOnly, height = height, createdAtMillis = nowMillis, entry = entry, thumbnails = thumbnails, contentRating = contentRating, itemKind = this.kind,
)
