package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemStats
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage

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
    /** [ItemKind.SERIES] for a card standing for a whole series (its page opens, nothing plays); in memory only, never stored. */
    val kind: ItemKind = ItemKind.MEDIA,
    /** The counts the source shows for the entry (API 1.29.0), e.g. a chapter's views; in memory only, never stored. */
    val stats: ItemStats? = null,
    /** Why the source cannot open this entry (API 1.29.0), null when it can; in memory only, never stored. */
    val unavailable: String? = null,
    /** The sizes of [thumbnail] (API 1.16.0); stored on every row made from it. */
    override val thumbnails: List<SizedImage> = emptyList(),
) : ItemRow

public fun PlayItem.toQueueEntry(position: Int): QueueEntry =
    QueueEntry(0, position, source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, entry = entry, thumbnails = thumbnails)

public fun PlayItem.toDownloadEntry(kind: DownloadKind, audioOnly: Boolean, height: Int?, nowMillis: Long): DownloadEntry =
    DownloadEntry(
        source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds,
        kind = kind, audioOnly = audioOnly, height = height, createdAtMillis = nowMillis, entry = entry, thumbnails = thumbnails,
    )
