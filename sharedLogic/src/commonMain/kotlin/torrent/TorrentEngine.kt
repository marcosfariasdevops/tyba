package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import kotlinx.coroutines.flow.StateFlow
import okio.ByteString
import okio.IOException
import okio.Path

/**
 * What the app knows of a program that fetches torrents (ADR 0028). Nothing here names one, or an idea only one of them has: an adapter
 * speaks to it, and changing the program changes the adapter alone. Every failure is an okio [IOException].
 */
public interface TorrentEngine {
    /** Starts with [setup]. Until then, and after [stop], nothing runs and no port is open. */
    public suspend fun start(setup: TorrentSetup)

    /** Moves everything to [route], what is open included: nothing leaves by the old one after this is called, and what was open stays open. */
    public suspend fun changeRoute(route: TorrentRoute)

    /** Opens [source] without waiting for its details ([Torrent.files] does), and fetches nothing of its files. Opening what is open already returns the same [Torrent]. */
    public suspend fun open(source: TorrentSource): Torrent

    /** Reads what a `.torrent` file holds; it needs no connection, so it works before [start] too. */
    public suspend fun details(file: TorrentSource.File): TorrentDetails

    /** The bytes it can still write in [folder], or where that will be made, counted as it does before it refuses a file ([TorrentDiskException]); null when that is not known. It needs no [start]. */
    public suspend fun freeBytes(folder: Path): Long?

    /** Ends every connection and closes every port; does nothing when it is not running. */
    public suspend fun stop()
}

/** [temporaryData]: the folder for what arrives, each file at its [TorrentFile.path] in one named by [Torrent.id]; [route]: how the first connection may already leave. */
public data class TorrentSetup(val temporaryData: Path, val route: TorrentRoute)

/** The device has no room for what arrives, or cannot write it. */
public class TorrentDiskException : IOException("The device could not store the file")

/** How torrent traffic may leave the device. What cannot go through [Proxy] is not sent at all (ADR 0009). */
public sealed interface TorrentRoute {
    public data object Direct : TorrentRoute

    /** A SOCKS5 server that also resolves the names; [carriesUdp]: it takes UDP too. */
    public data class Proxy(val host: String, val port: Int, val user: String = "", val password: String = "", val carriesUdp: Boolean = false) : TorrentRoute {
        // why: the login never reaches a log or a crash report
        override fun toString(): String = "Proxy"
    }

    /** Nothing leaves. */
    public data object Blocked : TorrentRoute
}

/** What the person brought. Its text never tells what it is, so it cannot reach a crash report. */
public sealed interface TorrentSource {
    public data class Link(val magnet: String) : TorrentSource {
        override fun toString(): String = "Link"
    }

    public data class File(val bytes: ByteString) : TorrentSource {
        override fun toString(): String = "File"
    }
}

/** What a torrent says of itself: its [id] (see [Torrent.id]), the [name] a stranger gave it, not cleaned, its [files] (see [Torrent.files]) and the magnet [link] that finds the same torrent. */
public data class TorrentDetails(val id: String, val name: String, val files: List<TorrentFile>, val link: String) {
    // why: nothing of a torrent's content reaches a log or a crash report (ADR 0028)
    override fun toString(): String = "TorrentDetails"
}

/** One open torrent. */
public interface Torrent {
    /** The torrent's v1 info hash in lowercase hexadecimal, or the start of the v2 one when it has no other: the same whatever fetches it, so history survives a change of engine. */
    public val id: String
    public val status: StateFlow<TorrentStatus>

    /** The files, once their list has arrived from other people. Those that only pad the torrent are left out. */
    public suspend fun files(): List<TorrentFile>

    /** Reads [file] while it arrives. The reader that moved last says what to fetch first. Fails with [TorrentDiskException] when the device cannot store it, as a read does; asked for again, it is tried again. */
    public suspend fun reader(file: TorrentFile): TorrentReader

    /**
     * Fetches all of [file] and returns once it is whole at [target], a path of its own that changes nothing here when it is moved or deleted.
     * [onProgress] hears how many of its bytes are here, what was there before included. Fails with [TorrentDiskException] when the device cannot store it.
     */
    public suspend fun download(file: TorrentFile, target: Path, onProgress: (Long) -> Unit = {})

    /** Deletes what is here of the files at [paths] and neither fetches nor sends more of them; the others go on, even one that shares a piece with them. */
    public suspend fun drop(paths: Set<String>)

    /** Sends no more of it to anyone. */
    public suspend fun stopSharing()

    /** Leaves the torrent and deletes its temporary data, unless [keepData]: opened again in the same folder, it goes on from what is there and is intact. */
    public suspend fun remove(keepData: Boolean = false)
}

/** [path] inside the torrent names the file, since programs number files differently. */
public data class TorrentFile(val path: String, val size: Long) {
    override fun toString(): String = "TorrentFile"
}

/** [people] connected now, the speeds in bytes per second, the bytes of files fetched and sent since the torrent was opened, and whether it is [checking] what was kept of it, before it fetches the rest. */
public data class TorrentStatus(
    val people: Int = 0,
    val downloadSpeed: Long = 0,
    val uploadSpeed: Long = 0,
    val downloaded: Long = 0,
    val uploaded: Long = 0,
    val checking: Boolean = false,
)

/** Reads a file that is still arriving. */
public interface TorrentReader : AutoCloseable {
    public val size: Long

    /** Waits for the bytes at [position] and returns how many it put in [into], at least one; -1 at the end of the file. */
    public suspend fun read(position: Long, into: ByteArray): Int

    override fun close()
}
