package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

/** The largest `.torrent` file taken. */
public const val MAX_TORRENT_FILE_BYTES: Int = 10_000_000

/** What the search for a torrent's list of files, which a magnet link does not hold, has come to. */
public enum class TorrentSearch {
    /** Nobody is asked now. */
    IDLE,

    /** Asking the people who share it, or waiting for a network that torrents may use. */
    LOOKING,

    /** Nobody answered in time. */
    NOBODY,

    /** The engine failed. */
    FAILED,
}

/**
 * A torrent the person added. [title] is null when nothing names it yet, and [content] until the list of its files is known. [link] finds it on
 * another device: it goes with its entries into the history, the queue and the playlists. Null when no short one does.
 */
public data class AddedTorrent(val id: String, val title: String?, val content: TorrentContent?, val size: Long, val addedAtMillis: Long, val search: TorrentSearch, val link: String? = null) {
    override fun toString(): String = "AddedTorrent"
}
