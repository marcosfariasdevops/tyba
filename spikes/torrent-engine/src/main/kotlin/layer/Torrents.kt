package layer

import kotlinx.coroutines.flow.StateFlow
import java.nio.file.Path

/** What the rest of the app knows about torrents. Nothing here names an engine, or an idea only one engine has. */
interface TorrentEngine {
    suspend fun start(settings: TorrentSettings)

    /** Applies to what is open too: a torrent stays open across a change of route. */
    suspend fun changeRoute(route: Route)

    /** Returns at once; [Torrent.files] waits for the details. */
    suspend fun open(source: TorrentSource): Torrent

    /** Ends every connection, port and process. */
    suspend fun stop()
}

data class TorrentSettings(
    val temporaryData: Path,
    val route: Route,
    /** Bytes per second, null for no limit. */
    val uploadLimit: Long? = null,
)

/** How torrent traffic may leave the device. An engine that cannot send something through [Proxy] does not send it. */
sealed interface Route {
    data object Direct : Route

    data class Proxy(val host: String, val port: Int, val user: String? = null, val password: String? = null, val carriesUdp: Boolean = false) : Route

    /** The proxy or tunnel the person chose is down: nothing leaves. */
    data object Blocked : Route
}

sealed interface TorrentSource {
    data class Link(val magnet: String) : TorrentSource

    class File(val bytes: ByteArray) : TorrentSource
}

interface Torrent {
    /** The torrent's v1 info hash, or the start of the v2 one when that is all it has: the same in every engine, so history survives a change. */
    val id: String
    val status: StateFlow<TorrentStatus>

    /** Waits until the details are known. */
    suspend fun files(): List<TorrentFile>

    suspend fun reader(file: TorrentFile): TorrentReader

    /** Returns once the whole file is at [target]. */
    suspend fun download(file: TorrentFile, target: Path)

    suspend fun stopSharing()

    suspend fun remove()
}

/** The path names the file: engines number files differently. Files that only pad the torrent are left out. */
data class TorrentFile(val path: String, val size: Long)

data class TorrentStatus(
    val people: Int = 0,
    val downloadSpeed: Long = 0,
    val uploadSpeed: Long = 0,
    val downloaded: Long = 0,
    val uploaded: Long = 0,
)

/** Reads a file that is still arriving. The place being read is the hint of what to fetch first. */
interface TorrentReader : AutoCloseable {
    val size: Long

    /** Waits for bytes at [position] and returns how many were put in [into], or -1 at the end. */
    suspend fun read(position: Long, into: ByteArray): Int
}
