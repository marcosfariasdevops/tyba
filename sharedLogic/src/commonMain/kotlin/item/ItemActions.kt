package io.gitlab.marcosfariasdev.tyba.sharedlogic.item

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isLasting

/** What a Download action may do for an item. */
public enum class DownloadOffer {
    /** No download row: Download starts one. */
    AVAILABLE,

    /** Failed or its file is missing: Download retries it, in the format it names (`DownloadManager.download` resumes the row or switches it). */
    RETRY,

    /** Queued, running or paused. */
    QUEUED,

    /** Downloaded, or playing from a local file. */
    DONE,

    /** The source gives nothing downloadable (`chooseDownload` says Unavailable, or the manager marked it so). */
    UNAVAILABLE,
}

/** Where an item's actions are offered. */
public sealed interface ItemContext {
    /** A list's item menu. [queue]: offer play next and the queue toggle; [channel]: the item's channel is linked here, so hiding it may be offered. */
    public data class Menu(val queue: Boolean = true, val channel: Boolean = true) : ItemContext

    /** The player's action row for the playing item; [choice] is what its resolved streams allow to download, null until they are known. */
    public data class Player(val live: Boolean, val offline: Boolean, val audioOnly: Boolean, val choice: DownloadChoice?) : ItemContext
}

/** One action offered on an item, with its state. */
public sealed interface ItemAction {
    /** Hide the item's channel: offered only for a channel that is not subscribed and not hidden yet. */
    public data object HideChannel : ItemAction

    /** Toggle membership of a built-in playlist (like, dislike, watch later); [on] is the item's current membership. */
    public data class Builtin(val playlist: BuiltinPlaylist, val on: Boolean) : ItemAction

    public data object SaveToPlaylist : ItemAction

    /** Put a film in the library (docs/library.md): offered only for one that is not there. */
    public data object AddToLibrary : ItemAction

    /** Mark watched, or unwatched when [on]. Never offered on live items. */
    public data class Watched(val on: Boolean) : ItemAction

    public data object PlayNext : ItemAction

    /** Add to the queue, or remove when [on] (already up next). */
    public data class Queue(val on: Boolean) : ItemAction

    /**
     * Download the item (only its audio when [audioOnly]); does something only when [enabled]. With [keepsFormat] the format is for a new download alone,
     * and a stopped one goes on in its own: for a button that stands for several items, or one that names no format.
     */
    public data class Download(val offer: DownloadOffer, val audioOnly: Boolean = false, val keepsFormat: Boolean = false) : ItemAction {
        val enabled: Boolean get() = offer == DownloadOffer.AVAILABLE || offer == DownloadOffer.RETRY
    }

    public data object OpenInBrowser : ItemAction

    /** Add or suggest [item] for the running watch session's shared queue; [direct] when this participant may add directly. */
    public data class WatchQueue(val direct: Boolean) : ItemAction
}

/** What an action did, for the surface to tell; the same event reads the same in a list and in the player. */
public sealed interface ItemFeedback {
    /** The item went into a built-in playlist (taking it out says nothing). */
    public data class Saved(val playlist: BuiltinPlaylist) : ItemFeedback

    public data object AddedToLibrary : ItemFeedback

    public data object DownloadAdded : ItemFeedback

    public data class ChannelHidden(val name: String) : ItemFeedback

    /** A queue change. [undo] reverts it where it changed something; [QueueChange.ALREADY_QUEUED] offers [ItemAction.PlayNext] instead. */
    public class Queued(public val change: QueueChange, public val undo: (suspend () -> Unit)?) : ItemFeedback

    /** The surface picks the playlist (its dialog); nothing is changed yet. */
    public data object ChoosePlaylist : ItemFeedback

    /** The surface opens [url]. */
    public data class Open(val url: String) : ItemFeedback

    /** An item was added to or suggested for the watch session queue. */
    public data class WatchQueued(val direct: Boolean) : ItemFeedback
}

/** What an add-to-queue or play-next did, as told to the user. */
public enum class QueueChange { ADDED, PLAYING_NEXT, MOVED_NEXT, ALREADY_QUEUED, ALREADY_NEXT }

/** Null for live items: there is nothing to download. */
internal fun downloadOffer(download: DownloadEntry?, live: Boolean, offline: Boolean, choice: DownloadChoice?): DownloadOffer? {
    val offer = downloadOffer(download?.status, download?.error)
    return when {
        live -> null
        offline -> DownloadOffer.DONE
        (offer == DownloadOffer.AVAILABLE || offer == DownloadOffer.RETRY) && choice is DownloadChoice.Unavailable -> DownloadOffer.UNAVAILABLE
        else -> offer
    }
}

/** What a download row of [status] that failed with [error] leaves to do; null is no row. */
internal fun downloadOffer(status: DownloadStatus?, error: String?): DownloadOffer = when (status) {
    null -> DownloadOffer.AVAILABLE
    DownloadStatus.DONE -> DownloadOffer.DONE
    DownloadStatus.QUEUED, DownloadStatus.RUNNING, DownloadStatus.PAUSED -> DownloadOffer.QUEUED
    DownloadStatus.FAILED -> if (isLasting(error)) DownloadOffer.UNAVAILABLE else DownloadOffer.RETRY
    DownloadStatus.MISSING -> DownloadOffer.RETRY
}
