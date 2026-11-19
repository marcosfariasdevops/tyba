package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.download.DownloadChoice
import io.gitlab.marcosfariasdev.tyba.core.download.UNAVAILABLE_ERROR
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** What a Download action may do for an item. */
public enum class DownloadOffer {
    /** No download row: Download starts one. */
    AVAILABLE,
    /** Failed or its file is missing: Download retries it ([DownloadManager.download] resumes). */
    RETRY,
    /** Queued, running or paused. */
    QUEUED,
    /** Downloaded, or playing from a local file. */
    DONE,
    /** The source gives nothing downloadable (`chooseDownload` says Unavailable, or the manager marked it so). */
    UNAVAILABLE,
}

/** What can be done to an item. [download] is null for live items: there is nothing to download. */
public data class ItemActions(
    val liked: Boolean = false,
    val disliked: Boolean = false,
    val watchLater: Boolean = false,
    val download: DownloadOffer? = DownloadOffer.AVAILABLE,
    /** Up next in the queue: the menu offers Remove from queue instead of Add. */
    val queued: Boolean = false,
)

/**
 * The rule, pure. [download] is the item's download row, if any; [live], [offline] and [choice] are known only in the player
 * (the playing item is live, plays from a local file, or its streams were resolved).
 */
public fun itemActions(
    item: PlayItem,
    builtins: Set<BuiltinPlaylist>,
    download: DownloadEntry?,
    live: Boolean = item.type == ContentType.LIVE,
    offline: Boolean = false,
    choice: DownloadChoice? = null,
    queued: Boolean = false,
): ItemActions {
    val status = download?.status
    val offer = when {
        live -> null
        offline || status == DownloadStatus.DONE -> DownloadOffer.DONE
        status == DownloadStatus.QUEUED || status == DownloadStatus.RUNNING || status == DownloadStatus.PAUSED -> DownloadOffer.QUEUED
        status == DownloadStatus.FAILED && download?.error == UNAVAILABLE_ERROR -> DownloadOffer.UNAVAILABLE
        choice is DownloadChoice.Unavailable -> DownloadOffer.UNAVAILABLE
        status == DownloadStatus.FAILED || status == DownloadStatus.MISSING -> DownloadOffer.RETRY
        else -> DownloadOffer.AVAILABLE
    }
    return ItemActions(BuiltinPlaylist.LIKED in builtins, BuiltinPlaylist.DISLIKED in builtins, BuiltinPlaylist.WATCH_LATER in builtins, offer, queued)
}

/** [itemActions] kept current from the Library (built-in playlists and the item's download row). */
public fun Library.itemActions(item: PlayItem, live: Boolean = item.type == ContentType.LIVE, offline: Boolean = false, choice: DownloadChoice? = null): Flow<ItemActions> =
    combine(
        builtinsContaining(item),
        db.downloads().observe().map { rows -> rows.firstOrNull { it.source == item.source && it.itemId == item.itemId } }.distinctUntilChanged(),
        queue().map { rows -> rows.upNext().any { it.source == item.source && it.itemId == item.itemId } }.distinctUntilChanged(),
    ) { b, d, q -> itemActions(item, b, d, live, offline, choice, q) }.distinctUntilChanged()
