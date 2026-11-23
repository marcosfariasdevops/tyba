package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind

/** What the player, history and queue pass around: enough to resolve streams and to draw a row. */
public data class PlayItem(
    val source: String,
    val itemId: String,
    val type: ContentType,
    val title: String,
    val url: String,
    val creatorId: String? = null,
    val creatorName: String? = null,
    val thumbnail: String? = null,
    val durationSeconds: Long? = null,
    val membersOnly: Boolean = false,
    /** The source the item was listed under (API 1.14.0); in memory only, never stored. */
    val sourceId: String? = null,
    /** The entry this is, when it is one (API 1.24.0); stored on every row made from it. */
    val entry: EntryRef? = null,
    /** [ItemKind.SERIES] for a card standing for a whole series (its page opens, nothing plays); in memory only, never stored. */
    val kind: ItemKind = ItemKind.MEDIA,
)

public fun FeedItem.toPlayItem(): PlayItem =
    PlayItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, membersOnly, entry = entry)

public fun UpdateEntry.toPlayItem(): PlayItem =
    PlayItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, entry = entry)

// why: a comic's row holds its page count where the duration goes (ADR 0069), which is no length to show on a card
public fun HistoryEntry.toPlayItem(): PlayItem =
    PlayItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationMillis?.takeIf { type != ContentType.COMIC }?.let { it / 1000 }, entry = entry)

public fun QueueEntry.toPlayItem(): PlayItem =
    PlayItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, entry = entry)

public fun PlayItem.toQueueEntry(position: Int): QueueEntry =
    QueueEntry(0, position, source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, entry = entry)

public fun DownloadEntry.toPlayItem(): PlayItem =
    PlayItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, entry = entry)

public fun PlayItem.toDownloadEntry(kind: DownloadKind, audioOnly: Boolean, height: Int?, nowMillis: Long): DownloadEntry =
    DownloadEntry(
        source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds,
        kind = kind, audioOnly = audioOnly, height = height, createdAtMillis = nowMillis, entry = entry,
    )
