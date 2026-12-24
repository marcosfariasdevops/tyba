package io.gitlab.marcosfariasdev.tyba.sharedui.torrents

import okio.ByteString

/** What another app opened Tyba with to add a torrent. [App][io.gitlab.marcosfariasdev.tyba.sharedui.App] shows it filled in, and it is added only when the user says so. */
sealed interface TorrentRequest {
    /** A magnet link, as it came. */
    class Link(val text: String) : TorrentRequest

    /** A `.torrent` file called [name]; [bytes] is null when it could not be read or is too large. */
    class File(val name: String, val bytes: ByteString?) : TorrentRequest
}
