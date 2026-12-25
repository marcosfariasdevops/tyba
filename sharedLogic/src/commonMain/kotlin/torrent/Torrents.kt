package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackSocks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path

/** Torrents are off. */
public class TorrentsOffException : IOException("Torrents are off")

/** Nothing here can open torrents: this build has no engine for them, or the device cannot load it. */
public class TorrentsUnavailableException : IOException("There is no engine for torrents")

/** A file of [size] bytes does not fit in the [allowed] space for temporary data. */
public class TorrentSpaceException(public val size: Long, public val allowed: Long) : IOException("The file does not fit in the space for torrents")

/**
 * The torrents open now (ADR 0028): the first one starts the [engine] and the last one to close stops it, so nothing runs and no port is
 * open in between. While it runs, it follows the app's network and settings; turning torrents off closes all of them.
 */
public class Torrents(
    private val prefs: PrefStore,
    private val network: AppNetwork,
    private val device: DeviceState,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val scope: CoroutineScope,
    /** Holds what is being watched or downloaded, by torrent, and nothing else: what is not [kept] goes before each start. */
    private val folder: Path,
    private val fileSystem: FileSystem,
    /** Null where the platform has none; [bridge] comes with it. */
    private val engine: TorrentEngine?,
    private val bridge: LoopbackSocks?,
    /** The files, each as its torrent's id, `/` and its path, whose data stays while nobody holds them: those of unfinished downloads. */
    private val kept: suspend () -> Set<String> = { emptySet() },
) {
    private data class Plan(val on: Boolean, val access: TorrentAccess, val way: TorrentWay)

    private class Held(val torrent: Torrent) {
        val holders = mutableListOf<Holder>()

        /** True once the torrent is gone, by its last holder or because the run ended. */
        val gone = MutableStateFlow(false)
    }

    /** One [OpenTorrent], with the paths of the [files] it asked for. */
    private class Holder {
        val files = mutableSetOf<String>()
    }

    /** One run of the engine, from the first torrent to the last. */
    private class Run(val engine: TorrentEngine, var way: TorrentWay) {
        val held = mutableMapOf<String, Held>()
        var following: Job? = null
    }

    private val lock = Mutex()
    private var run: Run? = null

    /** Whether this build can open torrents. */
    public val available: Boolean get() = engine != null

    /** What the network lets torrents do, now and on every change, whether or not one is open. */
    public val access: Flow<TorrentAccess> = plans().map { it.access }.distinctUntilChanged()

    private fun plans(): Flow<Plan> = combine(
        prefs.pref(TorrentsOnPref),
        network.changes,
        device.metered,
        prefs.pref(TorrentsWifiOnlyPref),
        prefs.pref(TorrentsRoutedOnlyPref),
        ::plan,
    ).distinctUntilChanged()

    private fun plan(on: Boolean, settings: NetworkSettings, metered: Boolean, wifiOnly: Boolean, routedOnly: Boolean): Plan {
        val access = torrentAccess(settings, metered, wifiOnly, routedOnly)
        return Plan(on, access, torrentWay(access, settings))
    }

    /** Opens [source], starting the engine for the first one; the caller closes it. Throws [TorrentsUnavailableException] without an engine and [TorrentsOffException] while torrents are off. */
    public suspend fun open(source: TorrentSource): OpenTorrent {
        val opened = hold(source)
        try {
            currentCoroutineContext().ensureActive()
        } catch (e: CancellationException) {
            opened.close()
            throw e
        }
        return opened
    }

    /** See [TorrentEngine.details]; throws as [open] does without an engine or while torrents are off. */
    public suspend fun details(file: TorrentSource.File): TorrentDetails {
        if (engine == null) throw TorrentsUnavailableException()
        if (!prefs.prefValue(TorrentsOnPref)) throw TorrentsOffException()
        return engine.details(file)
    }

    /** See [TorrentEngine.freeBytes], for the temporary data. */
    internal suspend fun freeBytes(): Long? = engine?.freeBytes(folder)

    private suspend fun hold(source: TorrentSource): OpenTorrent = lock.withLock {
        val now = run ?: start()
        // why: a caller cancelled after the engine opened the torrent would leave it running with nobody to close it
        withContext(NonCancellable) {
            var opened = false
            try {
                val torrent = now.engine.open(source)
                val held = now.held.getOrPut(torrent.id) { Held(torrent) }
                val holder = Holder()
                held.holders += holder
                opened = true
                OpenTorrent(torrent, prefs, held.gone, { lock.withLock { holder.files += it } }, { letGo(now, held, holder, it) }) { release(now, held, holder) }
            } finally {
                if (!opened && now.held.isEmpty()) end(now)
            }
        }
    }

    private suspend fun start(): Run {
        // why: the stored proxy or tunnel applies in a start-up coroutine, and the first connection must not leave before it (ADR 0009)
        network.awaitStored()
        val plan = plans().first()
        if (engine == null) throw TorrentsUnavailableException()
        if (!plan.on) throw TorrentsOffException()
        // why: a crash leaves what was being watched behind
        clear()
        fileSystem.createDirectories(folder)
        val next = Run(engine, plan.way)
        var started = false
        try {
            engine.start(TorrentSetup(folder, route(plan.way)))
            started = true
        } finally {
            if (!started) end(next)
        }
        run = next
        next.following = scope.launch { plans().collect { follow(next, it) } }
        return next
    }

    private suspend fun route(way: TorrentWay): TorrentRoute = when (way) {
        is TorrentWay.By -> way.route
        is TorrentWay.Bridge -> bridge?.open()?.route() ?: TorrentRoute.Blocked
    }

    private suspend fun follow(now: Run, plan: Plan) = lock.withLock {
        try {
            when {
                run !== now -> Unit
                !plan.on -> end(now)
                plan.way != now.way -> move(now, plan.way)
            }
        } catch (_: IOException) {
            // why: the run is over even when the engine complains while it stops, and nobody here can be told
        }
    }

    private suspend fun move(now: Run, way: TorrentWay) {
        var moved = false
        try {
            if (now.way is TorrentWay.Bridge) {
                // why: what the bridge already dialed stays on the old proxy or resolver, so it closes with its connections before the next way opens (ADR 0009)
                now.engine.changeRoute(TorrentRoute.Blocked)
                bridge?.close()
            }
            now.engine.changeRoute(route(way))
            now.way = way
            moved = true
        } catch (_: IOException) {
            // why: an engine that did not move may still use the old way, so it stops below instead
        } finally {
            if (!moved) end(now)
        }
    }

    // why: a player or a download that is cancelled still has to stop the traffic
    private suspend fun release(now: Run, held: Held, holder: Holder) = withContext(NonCancellable) {
        lock.withLock {
            if (run !== now) return@withLock
            held.holders -= holder
            if (held.holders.isNotEmpty()) {
                drop(held, holder.files)
                return@withLock
            }
            now.held -= held.torrent.id
            held.gone.value = true
            try {
                held.torrent.remove(keepData = kept().any { it.substringBefore('/') == held.torrent.id })
            } finally {
                if (now.held.isEmpty()) end(now) else clear(now.held.keys)
            }
        }
    }

    private suspend fun letGo(now: Run, held: Held, holder: Holder, paths: Set<String>) = withContext(NonCancellable) {
        lock.withLock {
            holder.files -= paths
            if (run === now && !held.gone.value) drop(held, paths)
        }
    }

    /** Deletes what is here of the files at [paths] of an open torrent, but those somebody holds or that are [kept]. */
    private suspend fun drop(held: Held, paths: Set<String>) {
        val kept = kept()
        val over = paths.filterTo(mutableSetOf()) { path -> held.holders.none { path in it.files } && "${held.torrent.id}/$path" !in kept }
        if (over.isNotEmpty()) held.torrent.drop(over)
    }

    /** The download of [path] of torrent [id] is wanted no more: what is here of it goes, unless somebody holds it, and with it all that [tidy] deletes. */
    internal suspend fun forget(id: String, path: String): Unit = withContext(NonCancellable) {
        lock.withLock {
            run?.held?.get(id)?.let { drop(it, setOf(path)) }
            clear(run?.held?.keys.orEmpty())
        }
    }

    private suspend fun end(now: Run) = withContext(NonCancellable) {
        run = null
        now.following?.cancel()
        now.held.values.forEach { it.gone.value = true }
        try {
            now.engine.stop()
        } finally {
            bridge?.close()
            clear()
        }
    }

    /** Deletes the data of every torrent that is not open, but the files [kept], such as what an app that was closed while something played left behind. */
    public suspend fun tidy(): Unit = lock.withLock { clear(run?.held?.keys.orEmpty()) }

    /** Deletes what it can: Windows keeps a file a reader still has open, and the next start tries again. */
    private suspend fun clear(open: Set<String> = emptySet()) {
        val there = fileSystem.listOrNull(folder).orEmpty()
        // why: nothing to choose from, so the start of an app without torrents asks the database nothing
        if (there.isEmpty() && open.isEmpty()) return quietly { fileSystem.deleteRecursively(folder) }
        val kept = kept()
        val ids = kept.mapTo(mutableSetOf()) { it.substringBefore('/') }
        val stays = open + ids
        val lefts = if (stays.isEmpty()) listOf(folder) else there.filterNot { it.name in stays }
        for (left in lefts) quietly { fileSystem.deleteRecursively(left) }
        // why: what was watched of a torrent that is also downloaded goes too, or it would be shared once the download goes on
        for (id in ids - open) {
            quietly {
                fileSystem.listRecursively(folder / id).filter { fileSystem.metadataOrNull(it)?.isRegularFile == true && "$id/${it.relativeTo(folder / id).segments.joinToString("/")}" !in kept }.toList().forEach(fileSystem::delete)
            }
        }
    }

    private inline fun quietly(delete: () -> Unit) {
        try {
            delete()
        } catch (_: IOException) {
            // why: its message names the file, which stays out of crash reports (ADR 0028)
        }
    }
}

/** A torrent one part of the app holds open; others may hold the same one. Turning torrents off ends it, and what it was doing then fails. */
public class OpenTorrent internal constructor(
    private val torrent: Torrent,
    private val prefs: PrefStore,
    private val gone: Flow<Boolean>,
    private val take: suspend (Set<String>) -> Unit,
    private val drop: suspend (Set<String>) -> Unit,
    private val release: suspend () -> Unit,
) {
    private val closed = MutableStateFlow(false)

    /** See [Torrent.id]. */
    public val id: String get() = torrent.id

    /** The paths of the files it was asked for: what is here of them stays until it lets go of them or closes. */
    internal val held: StateFlow<Set<String>> get() = asked
    private val asked = MutableStateFlow(emptySet<String>())

    /** True once it can do nothing more: torrents were turned off, or the engine stopped. */
    public val ended: Flow<Boolean> get() = gone
    public val status: StateFlow<TorrentStatus> get() = torrent.status

    /** See [Torrent.files]. */
    public suspend fun files(): List<TorrentFile> = torrent.files()

    /** See [Torrent.reader]; throws [TorrentSpaceException] for a file larger than the space for temporary data. */
    public suspend fun reader(file: TorrentFile): TorrentReader {
        val allowed = prefs.prefValue(TorrentSpacePref)
        if (file.size > allowed) throw TorrentSpaceException(file.size, allowed)
        hold(setOf(file.path))
        return torrent.reader(file)
    }

    /** See [Torrent.download]. */
    public suspend fun download(file: TorrentFile, target: Path, onProgress: (Long) -> Unit = {}) {
        hold(setOf(file.path))
        torrent.download(file, target, onProgress)
    }

    /** What is here of the files at [paths] stays for this one too. */
    internal suspend fun hold(paths: Set<String>) {
        asked.update { it + paths }
        take(paths)
    }

    /** Lets go of the files at [paths]: what is here of them goes, unless another part of the app needs it. */
    internal suspend fun letGo(paths: Set<String>) {
        asked.update { it - paths }
        drop(paths)
    }

    /** Goes on sharing until the ratio of the settings for [size] fetched bytes is reached, then stops sending; while [size] is null it goes on. Fails once the torrent is closed. */
    public suspend fun share(size: Flow<Long?>): Unit = torrent.shareUntil(prefs.pref(TorrentRatioPref), size, combine(gone, closed, Boolean::or))

    /** Lets go of it and its files: what nobody else holds of them is deleted, unless a download needs it, and the last one to close leaves the torrent. */
    public suspend fun close() {
        if (closed.compareAndSet(expect = false, update = true)) release()
    }
}

// why: counted here and not by the engine, so every engine shares the same amount

/** Returns once [size] times [ratio] bytes were sent, following a change of either, and stops sharing; throws once the torrent is [gone]. */
internal suspend fun Torrent.shareUntil(ratio: Flow<Double>, size: Flow<Long?>, gone: Flow<Boolean>) {
    combine(status, ratio, size, gone) { now, wanted, bytes, over ->
        if (over) throw IOException("The torrent is closed")
        bytes != null && now.uploaded >= bytes * wanted
    }.first { it }
    stopSharing()
}
