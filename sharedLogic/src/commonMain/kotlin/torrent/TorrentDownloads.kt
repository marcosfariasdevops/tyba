package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.decodeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath

/** Torrents are off or their network is not there, so a download waits for its turn again; no attempt of it failed. */
internal class TorrentNotNowException : IOException("Torrents cannot go on now")

/** What a finished download wrote. */
internal class TorrentFetched(val file: Path, val size: Long, val subtitles: List<Subtitle>)

/** How much of what was downloaded of a torrent was [sent] on, in times its size, and the [goal] where that ends. */
public data class TorrentSharing(val sent: Double, val goal: Double)

/**
 * Fetches files of the added torrents for the download queue and shares them afterwards, until the ratio of the settings (docs/torrents.md). What
 * arrived of a download that stopped stays with the torrent's data ([Torrents]), so the next try goes on from there.
 */
public class TorrentDownloads internal constructor(
    private val added: AddedTorrents,
    private val torrents: Torrents,
    private val prefs: PrefStore,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val scope: CoroutineScope,
    private val fileSystem: FileSystem,
    private val waits: TorrentWaits,
    /** [IoDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher]. */
    private val ioDispatcher: CoroutineDispatcher,
) {
    /** A download that is shared: its [size] and the [paths] of its files in the torrent. */
    private class Part(val size: Long, val paths: Set<String>)

    /** One torrent being shared, for all its downloaded [parts] by their item ids. */
    private class Share(val torrent: OpenTorrent) {
        val parts = MutableStateFlow(emptyMap<String, Part>())
        var job: Job? = null
    }

    private val lock = Mutex()
    private val shares = MutableStateFlow(emptyMap<String, Share>())

    /** How many files of each torrent are being fetched. */
    private val fetching = MutableStateFlow(emptyMap<String, Int>())

    /** Whether a download can go on: torrents are on and the network lets them. */
    public val ready: Flow<Boolean> = combine(prefs.pref(TorrentsOnPref), torrents.access) { on, access -> torrents.available && on && !access.blocked }.distinctUntilChanged()

    /** Whether anything is fetched or shared; no gap between the two of a download. */
    // why: read in this order, since a download is shared before it is counted as fetched
    internal val isBusy: Boolean get() = fetching.value.isNotEmpty() || shares.value.isNotEmpty()

    /** [isBusy], as it changes. */
    internal val busy: Flow<Boolean> = combine(fetching, shares) { _, _ -> isBusy }

    /** The torrents being shared, by id. */
    @OptIn(ExperimentalCoroutinesApi::class)
    public val sharing: Flow<Map<String, TorrentSharing>> = shares.flatMapLatest { now ->
        if (now.isEmpty()) {
            flowOf(emptyMap())
        } else {
            combine(now.map { (id, share) -> combine(share.torrent.status, share.parts, prefs.pref(TorrentRatioPref)) { status, parts, goal -> id to sharing(status.uploaded, parts.size(), goal) } }) { it.toMap() }
        }
    }.distinctUntilChanged()

    private fun Map<String, Part>.size() = values.sumOf { it.size }

    // why: in tenths, as it is shown, so not every byte sent is a change
    private fun sharing(uploaded: Long, size: Long, goal: Double) = TorrentSharing(if (size == 0L) goal else minOf(uploaded * TENTHS / size / TENTHS.toDouble(), goal), goal)

    /**
     * Fetches [itemId], a file of a torrent that [link] brings when it is not here, and its subtitles into [folder], named after [base]; [report] hears
     * how much is there, of how much. Then it is [taken]: false deletes what was written, true shares it. Returns false when the torrent has no such file.
     * Throws [TorrentNotNowException] when torrents may not go on, and [TorrentNobodyException] when nobody sends it.
     */
    internal suspend fun fetch(itemId: String, link: String, folder: Path, base: String, report: (Long, Long) -> Unit, taken: suspend (TorrentFetched) -> Boolean): Boolean {
        val id = itemId.substringBefore('/')
        try {
            val entry = added.bring(id, link)?.content?.entries?.firstOrNull { it.file.path == itemId.substringAfter('/') } ?: return false
            val source = added.source(id) ?: return false
            count(id, 1)
            try {
                val torrent = torrents.open(source)
                var kept = false
                try {
                    val got = torrent.fetch(entry, folder, base, report)
                    kept = taken(got)
                    if (kept) share(itemId, got.size, torrent) else discard(got)
                } finally {
                    if (!kept) close(torrent)
                }
            } finally {
                count(id, -1)
            }
            return true
        } catch (e: TorrentNotNowException) {
            throw e
        } catch (e: IOException) {
            throw if (ready.first()) e else TorrentNotNowException()
        }
    }

    private fun count(id: String, by: Int) = fetching.update { now -> (now + (id to (now[id] ?: 0) + by)).filterValues { it > 0 } }

    private suspend fun OpenTorrent.fetch(entry: TorrentEntry, folder: Path, base: String, report: (Long, Long) -> Unit): TorrentFetched {
        val written = mutableListOf<Path>()
        var whole = false
        try {
            val video = folder / "$base.${entry.file.extension()}"
            val arrived = folder / "$base.part"
            arrive(entry.file, arrived) { report(it, entry.file.size) }
            written += arrived
            val subtitles = entry.keptSubtitles().mapIndexedNotNull { i, subtitle ->
                val target = folder / listOfNotNull(base, i, subtitle.language, subtitle.file.extension()).joinToString(".")
                val part = folder / "$base.sub.part"
                try {
                    arrive(subtitle.file, part) {}
                    written += target
                    withContext(ioDispatcher) { fileSystem.write(target) { writeUtf8(decodeText(fileSystem.read(part) { readByteArray() })) } }
                    subtitle.at(target)
                } catch (e: TorrentNotNowException) {
                    // why: without a network the whole download waits, and goes on from what is here
                    throw e
                } catch (_: IOException) {
                    // why: the video plays without them
                    null
                } finally {
                    withContext(NonCancellable) { delete(part) }
                }
            }
            // why: last, so an app that is closed while the subtitles arrive leaves no video by a name that no download knows
            written += video
            move(arrived, video)
            whole = true
            return TorrentFetched(video, entry.file.size, subtitles)
        } finally {
            if (!whole) withContext(NonCancellable) { written.forEach { delete(it) } }
        }
    }

    /** [OpenTorrent.download], ended when nothing arrives for a while or torrents may not go on. */
    private suspend fun OpenTorrent.arrive(file: TorrentFile, target: Path, report: (Long) -> Unit) = coroutineScope {
        val here = MutableStateFlow(0L)
        val watching = launch {
            // why: once all of it is here only a copy is left, which needs nobody
            combine(here, status.map { it.downloaded to it.checking }, ready, ::Triple).distinctUntilChanged().collectLatest { (bytes, status, ready) ->
                if (bytes >= file.size) return@collectLatest
                if (!ready) {
                    delay(waits.network)
                    throw TorrentNotNowException()
                }
                if (!status.second) {
                    delay(waits.patience)
                    throw TorrentNobodyException()
                }
            }
        }
        download(file, target) {
            here.value = it
            report(it)
        }
        watching.cancel()
    }

    private suspend fun move(from: Path, to: Path) = withContext(ioDispatcher) {
        // why: two names of the same data stay two names when one is moved over the other
        fileSystem.delete(to, mustExist = false)
        fileSystem.atomicMove(from, to)
    }

    private suspend fun discard(got: TorrentFetched) = (got.subtitles.map { it.url.toPath() } + got.file).forEach { delete(it) }

    private suspend fun delete(path: Path) = withContext(ioDispatcher) {
        try {
            fileSystem.delete(path, mustExist = false)
        } catch (_: IOException) {
            // why: its message names the file, which stays out of crash reports (ADR 0028); the next try writes over it
        }
    }

    private suspend fun letGo(torrent: OpenTorrent, paths: Set<String>) {
        try {
            torrent.letGo(paths)
        } catch (_: IOException) {
            // why: the download is deleted all the same, and its data goes with the torrent at the latest
        }
    }

    private suspend fun close(torrent: OpenTorrent) = withContext(NonCancellable) {
        try {
            torrent.close()
        } catch (_: IOException) {
            // why: it is let go of even when the engine complains, and nobody here can be told
        }
    }

    // why: atomic, so a share that is stopped before it runs is let go of too; one for each torrent, since what was sent is only known of all its files together
    @OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
    private suspend fun share(itemId: String, size: Long, torrent: OpenTorrent) = withContext(NonCancellable) {
        val spare = lock.withLock {
            val running = shares.value[torrent.id]
            val share = running ?: Share(torrent)
            val part = Part(size, torrent.held.value)
            if (running != null) share.torrent.hold(part.paths)
            share.parts.update { it + (itemId to part) }
            if (running == null) {
                shares.update { it + (torrent.id to share) }
                share.job = scope.launch(start = CoroutineStart.ATOMIC) { run(share) }
            }
            torrent.takeIf { running != null }
        }
        if (spare != null) close(spare)
    }

    private suspend fun run(share: Share) {
        val id = share.torrent.id
        try {
            coroutineScope {
                val watching = launch {
                    added.torrent(id).first { it == null }
                    // why: what the list no longer shows could not be stopped there
                    throw IOException("The torrent was removed")
                }
                // why: not while another file of it is fetched, since who sends nothing is sent little
                share.torrent.share(combine(share.parts, fetching) { parts, busy -> parts.size().takeIf { id !in busy } })
                watching.cancel()
            }
        } catch (_: IOException) {
            // The torrent was removed or torrents were turned off, which ends it too
        } finally {
            withContext(NonCancellable) {
                lock.withLock { shares.update { it - id } }
                close(share.torrent)
            }
        }
    }

    /** Ends the sharing of the torrent [id], or of all; what was downloaded stays. */
    public suspend fun stopSharing(id: String? = null): Unit = lock.withLock { shares.value.filterKeys { id == null || it == id }.values.mapNotNull { it.job } }.forEach { it.cancelAndJoin() }

    /** The download of [itemId] was deleted: it is shared no more, and what is left of its data goes. */
    internal suspend fun forget(itemId: String) {
        val id = itemId.substringBefore('/')
        val over = lock.withLock {
            shares.value[id]?.let { share ->
                val part = share.parts.value[itemId]
                share.parts.update { it - itemId }
                val left = share.parts.value.values
                if (part != null && left.isNotEmpty()) letGo(share.torrent, part.paths - left.flatMap { it.paths }.toSet())
                share.job.takeIf { left.isEmpty() }
            }
        }
        over?.cancelAndJoin()
        try {
            withContext(ioDispatcher) { torrents.forget(id, itemId.substringAfter('/')) }
        } catch (_: IOException) {
            // why: as in letGo
        }
    }

    private companion object {
        const val TENTHS = 10
    }
}
