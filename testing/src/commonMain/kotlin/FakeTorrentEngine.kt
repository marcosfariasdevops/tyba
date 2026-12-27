package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import okio.FileSystem
import okio.IOException
import okio.Path

/** A torrent [FakeTorrentEngine] knows: its [id], what a person brings to open it, and its files by path. */
public class FakeTorrentContent(public val id: String, public val sources: Set<TorrentSource>, public val files: Map<String, ByteArray>)

/** A [TorrentEngine] with no network: [contents] arrive at once, unless [arrived] says that only the first bytes of each file are there. */
public class FakeTorrentEngine(private val contents: List<FakeTorrentContent> = emptyList(), private val fileSystem: FileSystem = systemFileSystem()) : TorrentEngine {
    private val running = MutableStateFlow<TorrentSetup?>(null)
    private val open = mutableMapOf<String, FakeTorrent>()

    /** Every route it was given, the first one included, in order. */
    public val routes: MutableList<TorrentRoute> = mutableListOf()

    /** How often it started. */
    public var starts: Int = 0
        private set

    /** The ids of the torrents that are open, in the order they were opened. */
    public val openIds: List<String> get() = open.keys.toList()
    public val isRunning: Boolean get() = running.value != null

    /** How many bytes of each file have arrived. */
    public val arrived: MutableStateFlow<Long> = MutableStateFlow(Long.MAX_VALUE)

    /** What [freeBytes] answers. */
    public var free: Long? = null

    /** The next call of [start], [changeRoute], [open] or [details] throws it. */
    public var failure: IOException? = null

    private fun failOnce() {
        failure?.let {
            failure = null
            throw it
        }
    }

    override suspend fun start(setup: TorrentSetup) {
        failOnce()
        starts++
        routes += setup.route
        running.value = setup
    }

    override suspend fun changeRoute(route: TorrentRoute) {
        failOnce()
        routes += route
        running.update { it?.copy(route = route) }
    }

    override suspend fun open(source: TorrentSource): Torrent {
        failOnce()
        val setup = running.value ?: throw IOException("The engine is not running")
        val content = contents.firstOrNull { source in it.sources } ?: throw IOException("Not a torrent")
        return open.getOrPut(content.id) { FakeTorrent(content, setup.temporaryData / content.id) }
    }

    override suspend fun details(file: TorrentSource.File): TorrentDetails {
        failOnce()
        val content = contents.firstOrNull { file in it.sources } ?: throw IOException("Not a torrent")
        return TorrentDetails(content.id, content.files.keys.first().substringBefore('/'), content.list(), "magnet:?xt=urn:btih:${content.id}")
    }

    override suspend fun freeBytes(folder: Path): Long? = free

    override suspend fun stop() {
        running.value = null
        open.clear()
    }

    /** Reports [status] for the open torrent [id]. */
    public fun report(id: String, status: TorrentStatus) {
        open.getValue(id).status.value = status
    }

    /** Whether the open torrent [id] still sends to others. */
    public fun shares(id: String): Boolean = open.getValue(id).sharing

    /** Waits until [end] bytes of a file are there and nothing blocks them. */
    private suspend fun await(end: Long) {
        combine(running, arrived) { now, bytes ->
            if (now == null) throw IOException("The engine stopped")
            now.route != TorrentRoute.Blocked && bytes >= end
        }.first { it }
    }

    private fun FakeTorrentContent.list() = files.map { (path, bytes) -> TorrentFile(path, bytes.size.toLong()) }

    private inner class FakeTorrent(private val content: FakeTorrentContent, private val folder: Path) : Torrent {
        override val id: String get() = content.id
        override val status = MutableStateFlow(TorrentStatus())
        var sharing = true

        init {
            fileSystem.createDirectories(folder)
        }

        override suspend fun files(): List<TorrentFile> {
            await(0)
            return content.list()
        }

        private fun bytes(file: TorrentFile) = content.files[file.path] ?: throw IOException("No such file in the torrent")

        override suspend fun reader(file: TorrentFile): TorrentReader = FakeReader(bytes(file), folder / file.path)

        override suspend fun download(file: TorrentFile, target: Path, onProgress: (Long) -> Unit) {
            val bytes = bytes(file)
            val copy = folder / file.path
            // why: what was fetched before, to watch or by a download that stopped, is there already
            if (fileSystem.metadataOrNull(copy)?.size != bytes.size.toLong()) {
                combine(running, arrived) { now, count ->
                    if (now == null) throw IOException("The engine stopped")
                    if (now.route != TorrentRoute.Blocked) onProgress(minOf(count, bytes.size.toLong()))
                    now.route != TorrentRoute.Blocked && count >= bytes.size
                }.first { it }
                copy.parent?.let(fileSystem::createDirectories)
                fileSystem.write(copy) { write(bytes) }
                status.update { it.copy(downloaded = it.downloaded + bytes.size) }
            }
            onProgress(bytes.size.toLong())
            target.parent?.let(fileSystem::createDirectories)
            fileSystem.copy(copy, target)
        }

        override suspend fun drop(paths: Set<String>) {
            for (path in paths) fileSystem.delete(folder / path)
        }

        override suspend fun stopSharing() {
            sharing = false
        }

        override suspend fun remove(keepData: Boolean) {
            open -= id
            if (!keepData) fileSystem.deleteRecursively(folder)
        }
    }

    private inner class FakeReader(private val bytes: ByteArray, private val copy: Path) : TorrentReader {
        override val size: Long = bytes.size.toLong()

        override suspend fun read(position: Long, into: ByteArray): Int {
            if (position >= size) return -1
            await(position + 1)
            copy.parent?.let(fileSystem::createDirectories)
            fileSystem.write(copy) { write(bytes) }
            val end = minOf(size, position + into.size, arrived.value)
            bytes.copyInto(into, 0, position.toInt(), end.toInt())
            return (end - position).toInt()
        }

        override fun close() = Unit
    }
}
