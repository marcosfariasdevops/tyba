package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.BookContent
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MAX_EPUB_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.openEpubPackage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFatal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isBuiltInSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.archivable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.downloadable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.downloadsChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.oneFormat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.paged
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.fromSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.pickAudio
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.playbackPrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.seriesKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.COMIC_ARCHIVE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ComicLimits
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ComicRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.WorkReaderSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.unpackComic
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntriesAhead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionWalk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.openable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ThisDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.looksBlocked
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentNobodyException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentNotNowException
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.Path
import okio.Path.Companion.toPath
import kotlin.concurrent.atomics.AtomicBoolean

private const val PROGRESS_EVERY_MILLIS = 500L
private const val WAKE_EVERY_MILLIS = 30_000L

// why: evictions append to the list on every delete, so without a cap it grows for the life of the install
private const val REMOVED_KEPT = 500

/** Not finished and not going to run until it is resumed. */
private val DownloadEntry.stopped: Boolean get() = status == DownloadStatus.PAUSED || status == DownloadStatus.FAILED || status == DownloadStatus.MISSING

/** What waits while nothing can go through another device: the [sources] that did as the wait began, and the [rows], by key, that were blocked since. */
private data class RelayWaits(
    val sources: Set<String> = emptySet(),
    val rows: Set<String> = emptySet(),
    /** The app is back: a row waits only for a device of its own source ([DownloadManager.goOnWhereRelayed]). */
    val returning: Boolean = false,
)

public class DownloadManager(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val device: DeviceState,
    private val gatekeeper: ContentGatekeeper,
    private val sourceCalls: SourceCalls,
    private val sourceRelay: SourceRelay,
    private val streamRepository: StreamRepository,
    private val seriesRepository: SeriesRepository,
    private val thisDevice: ThisDevice,
    private val workReader: WorkReaderSettings,
    private val torrents: TorrentDownloads,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    private val host: DownloadHost,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope] in the app. */
    private val scope: CoroutineScope,
    /** No request timeout on purpose: downloads run for minutes. */
    private val http: HttpClient,
    private val systemLanguage: () -> String = ::deviceLanguage,
    /** Detail + streams for an item; tests replace it. */
    internal val resolve: suspend (PlayItem) -> Pair<Detail?, Streams> = { streamRepository.resolveMedia(it, forDownload = true).let { r -> r.detail to r.streams } },
    // why: tests replace it
    internal val pages: suspend (PlayItem) -> Pages = { seriesRepository.chapterPages(it.source, it.itemId, forDownload = true) },
    private val network: AppNetwork,
) : DownloadQueue,
    RelayedWork {
    private val dao get() = db.downloads()
    private val store = DownloadStore(prefs, host)
    private val fetcher = ArtifactFetcher(http, host)
    private val lock = Mutex()

    // why: by extension, so chapters of one source share their places, and for the app's run, so a source that was busy is not asked four at a time again
    private val pageGates = concurrentMap<String, PageGate>()

    /** Keys being processed; the job is null for runNext() (inline). Guarded by [lock]. */
    private val running = HashMap<String, Job?>()
    private val kicks = Channel<Unit>(Channel.CONFLATED)
    private val started = AtomicBoolean(false)

    /** True while [moveTo] runs; nothing is claimed meanwhile. Guarded by [lock]. */
    private var moving = false

    /** True between [hold] and [goOn]; nothing is claimed meanwhile. Guarded by [lock]. */
    private var held = false

    /** Set from [holdRelayed] to [goOnRelayed]. */
    private val relayedWaits = MutableStateFlow<RelayWaits?>(null)
    private val _busy = MutableStateFlow(false)

    public fun downloads(): Flow<List<DownloadEntry>> = gatekeeper.gated(dao.observe())

    /** How many downloads run or are queued, without those the content gate hides. */
    // why: read all the time the app is open, and progress writes change the table twice a second per download, so it never reads the finished rows with their details
    public fun activeCount(): Flow<Int> = combine(dao.observeActive().distinctUntilChanged(), gatekeeper.contentGate()) { rows, gate ->
        rows.count { gate.visibility(it.source, it.contentRating, it.creatorId, stored = true) != ContentVisibility.HIDE }
    }.distinctUntilChanged()

    /** The downloads that run, with their progress, without those the content gate hides. */
    public fun running(): Flow<List<DownloadEntry>> = gatekeeper.gated(dao.observeRunning().distinctUntilChanged())

    /** The download row of one item, before the content gate: what the item's own actions read. */
    internal fun row(source: String, itemId: String): Flow<DownloadEntry?> = dao.observeOne(source, itemId).distinctUntilChanged()

    public val supportsManifests: Boolean get() = host.manifests != null
    public fun locations(): List<DownloadLocation> = store.locations()

    public suspend fun currentLocation(): DownloadLocation = store.current()

    /** What is still free where the downloads go, in bytes; null when the system does not say. */
    public suspend fun freeBytes(): Long? = host.freeBytes(currentLocation().path.toPath())

    /**
     * True while a row runs or is queued, also waiting for its retry, but not one waiting for its network ([waitsForNetwork]; it starts on a
     * network change, which makes it RUNNING) or for device sync ([holdRelayed]), and while a finished torrent is shared; keeps the Android worker, and its notification, alive.
     */
    override fun pending(): Flow<Boolean> = combine(dao.observeActive().distinctUntilChanged(), prefs.pref(ArchiveWifiOnlyPref), torrents.ready, torrents.busy, relayedWaits) { rows, wifiOnly, torrentsReady, _, _ ->
        // why: read now, since a download that is done and its sharing are told of apart, and the worker ends at the first false
        torrents.isBusy || rows.any { it.status == DownloadStatus.RUNNING || !(waitsForNetwork(it.source, it.kind, wifiOnly, torrentsReady) || waitsForRelay(it.source, it.itemId)) }
    }.distinctUntilChanged()

    /** Whether a queued row waits for the network: an archive for Wi-Fi, a torrent for one it may use, or to be turned on. */
    private fun waitsForNetwork(source: String, kind: DownloadKind, wifiOnly: Boolean, torrentsReady: Boolean) = (kind == DownloadKind.ARCHIVE && wifiOnly && !host.unmetered()) || (source == TORRENT_SOURCE && !torrentsReady)

    // why: a source on the automatic route goes direct once its device is gone, where it was blocked before
    private suspend fun waitsForRelay(source: String, itemId: String): Boolean {
        val waits = relayedWaits.value ?: return false
        if (source !in waits.sources && downloadKey(source, itemId) !in waits.rows && isDirect(source)) return false
        return !(waits.returning && sourceRelay.isReady(source))
    }

    /** True while at least one download runs (004.5 keeps an Android foreground worker alive on it). */
    public val busy: StateFlow<Boolean> get() = _busy

    private suspend fun defaultHeight(): Int? = (prefs.downloadQuality().first() as? Quality.Max)?.height

    /**
     * Manual download (grill §2): height from downloadQuality(); an archived row becomes manual (never evicted); live is ignored. Takes the item off the removed list.
     * [audioOnly] is the format picked, null when nothing was: a new row is then the full item, and a stopped row resumes in its own format. A
     * stopped row of the other format switches to the one picked, unless it [keepsFormat]; a queued, running or finished row keeps its own.
     */
    public suspend fun download(item: PlayItem, audioOnly: Boolean? = null, keepsFormat: Boolean = false) {
        if (!item.type.downloadable || item.kind == ItemKind.SERIES) return
        prefs.restoreRemovedDownload(downloadKey(item.source, item.itemId))
        val picked = audioOnly?.takeUnless { item.oneFormat }
        val e = dao.get(item.source, item.itemId)
        when {
            e == null -> dao.upsert(item.toDownloadEntry(DownloadKind.MANUAL, picked == true, defaultHeight(), clock()))

            else -> {
                if (e.kind == DownloadKind.ARCHIVE) dao.upsert(e.copy(kind = DownloadKind.MANUAL))
                if (e.stopped) {
                    if (!keepsFormat && picked != null && picked != e.audioOnly) switchFormat(item.source, item.itemId, picked)
                    resume(item.source, item.itemId)
                } else if (e.kind != DownloadKind.ARCHIVE) {
                    return
                }
            }
        }
        kick()
    }

    /** Turns a stopped row into one of the other format, without the partial files, progress and error of the old one. A file the row still points at stays until the new one is there ([process]). */
    private suspend fun switchFormat(source: String, itemId: String, audioOnly: Boolean) {
        // why: a paused download may still be writing its partial files; finished() takes the lock, so the wait is outside it
        lock.withLock { running[downloadKey(source, itemId)] }?.join()
        // why: nothing is claimed under the lock, so the partial files deleted are never those of a running download
        lock.withLock {
            val e = dao.get(source, itemId)?.takeIf { it.stopped } ?: return
            store.deletePartials(fileBase(e))
            dao.upsert(e.copy(audioOnly = audioOnly, downloadedBytes = 0, totalBytes = null, error = null))
        }
    }

    /** Queues every openable chapter of the section [ref] names, walked to its end; unavailable entries are skipped and existing rows left alone. Returns how many were queued. */
    public suspend fun downloadSection(source: String, ref: EntryRef): Int {
        var queued = 0
        val known = dao.keys().toMutableSet()
        for (item in SectionWalk(seriesRepository, source, ref).toEnd().items) {
            if (!item.openable || !item.type.downloadable || !known.add(downloadKey(source, item.id))) continue
            download(item.toPlayItem(source))
            queued++
        }
        return queued
    }

    /** Every chapter of the series, every section walked to its end, in section order then entry order; unopenable entries left out. read from history (finished), downloaded from the downloads table. */
    public suspend fun seriesChapters(source: String, seriesId: String, seriesTitle: String): List<SeriesChapter> {
        val series = seriesRepository.info(source, seriesId).series
        val finished = db.history().list().filter { it.source == source && it.finished }.map { it.itemId }.toSet()
        val items = series.sections.flatMap { section ->
            SectionWalk(seriesRepository, source, EntryRef(seriesId, seriesTitle, section.id, section.number), series = series).toEnd().items
        }
        return items.filter { it.openable }.distinctBy { it.id }.map {
            SeriesChapter(it.toPlayItem(source), it.id in finished, dao.get(source, it.id) != null)
        }
    }

    /** Queues each chapter via download(); returns how many new rows were queued (existing rows are untouched and not counted). */
    public suspend fun downloadChapters(chapters: List<SeriesChapter>): Int {
        val known = dao.keys().toSet()
        val fresh = chapters.filter { downloadKey(it.item.source, it.item.itemId) !in known }
        fresh.forEach { download(it.item) }
        // why: download() may refuse an item, so what was queued is read back once
        val after = dao.keys().toSet()
        return fresh.count { downloadKey(it.item.source, it.item.itemId) in after }
    }

    public suspend fun pauseAll(rows: List<DownloadEntry>) {
        rows.forEach { pause(it.source, it.itemId) }
    }

    /** Resumes the PAUSED, FAILED and MISSING rows among [rows]. */
    public suspend fun resumeAll(rows: List<DownloadEntry>) {
        rows.filter { it.stopped }.forEach { resume(it.source, it.itemId) }
    }

    /** Cancels the unfinished rows among [rows]; DONE rows stay. */
    public suspend fun cancelAll(rows: List<DownloadEntry>) {
        rows.forEach { cancel(it.source, it.itemId) }
    }

    public suspend fun deleteAll(rows: List<DownloadEntry>) {
        val removed = rows.mapNotNull { removeRow(it.source, it.itemId, keepFinished = false) }
        if (removed.isNotEmpty()) rememberRemoved(removed)
    }

    /** The DONE rows among [rows] whose item's history row is finished. */
    public suspend fun readRows(rows: List<DownloadEntry>): List<DownloadEntry> = rows.filter { it.status == DownloadStatus.DONE && db.history().get(it.source, it.itemId)?.finished == true }

    /** Archive download (30 s rule, always-archive): no-op for live, for a torrent, which is only fetched when it is asked for, when a row exists, when the item was removed or when a rule says never (ADR 0010). Works with the toggle off. */
    public suspend fun archive(item: PlayItem, height: Int?, audioOnly: Boolean) {
        if (!item.type.archivable || item.source == TORRENT_SOURCE || item.kind == ItemKind.SERIES || dao.get(item.source, item.itemId) != null) return
        val key = downloadKey(item.source, item.itemId)
        if (prefs.prefValue(RemovedDownloadsPref).any { it.key == key }) return
        val plan = streamRepository.archivePlan(item, height, audioOnly) ?: return
        // why: nobody asked for this copy, so one that may not stay leaves no failed row; a source that cannot say now is asked again by the download
        if (runCatchingContained { sourceCalls.file(item.source, item.itemId)?.mayBeKept }.getOrNull() == false) return
        dao.upsert(item.toDownloadEntry(DownloadKind.ARCHIVE, plan.audioOnly, plan.height, clock()))
        kick()
    }

    /** The 30 s rule: archive() only when "Archive as you go" is on (grill §4). */
    public suspend fun archiveWatched(item: PlayItem, height: Int?, audioOnly: Boolean) {
        if (prefs.pref(ArchivePref).first()) archive(item, height, audioOnly)
    }

    public suspend fun pause(source: String, itemId: String) {
        if (dao.pause(source, itemId) == 0) return
        lock.withLock { running[downloadKey(source, itemId)] }?.cancel()
        dao.get(source, itemId)?.let { stopSystem(it) }
    }

    /** Resume, Retry and "Download again" (PAUSED, FAILED, MISSING -> QUEUED, attempts reset). */
    public suspend fun resume(source: String, itemId: String) {
        val e = dao.get(source, itemId) ?: return
        val next = nextStatus(e.status, DownloadEvent.RESUME, error = e.error) ?: return
        dao.upsert(e.copy(status = next, attempts = 0, retryAtMillis = 0, error = null))
        kick()
    }

    /** Stops and forgets an unfinished download, deleting its temp files. */
    public suspend fun cancel(source: String, itemId: String): Unit = remove(source, itemId, keepFinished = true)

    /** Deletes the row, its file, sidecars and temp files (assumptions: deleting a download removes its file). */
    public suspend fun delete(source: String, itemId: String): Unit = remove(source, itemId, keepFinished = false)

    private suspend fun remove(source: String, itemId: String, keepFinished: Boolean) {
        removeRow(source, itemId, keepFinished)?.let { rememberRemoved(listOf(it)) }
    }

    /** Stops what the system fetches for [e], also what no job here waits for since an earlier run of the app asked for it. */
    private suspend fun stopSystem(e: DownloadEntry) {
        host.systemDownloads?.stopAll(fileBase(e))
    }

    /** Stops what the system fetches directly for a source as soon as that source goes through a relay. */
    private suspend fun followRoutes() {
        if (host.systemDownloads == null) return
        dao.observeStates().map { rows -> rows.filter { it.status != DownloadStatus.DONE }.map { it.source }.toSet() }.distinctUntilChanged().collectLatest { sources ->
            sources.map { source -> prefs.pref(relayRoutePref(source)).map { source } }.merge().collect { source ->
                if (!isDirect(source)) dao.list().filter { it.source == source && it.status != DownloadStatus.DONE }.forEach { stopSystem(it) }
            }
        }
    }

    private suspend fun isDirect(source: String): Boolean = runCatchingExceptions { sourceRelay.peerFor(source) == null }.getOrDefault(false)

    private suspend fun removeRow(source: String, itemId: String, keepFinished: Boolean): RemovedDownload? {
        lock.withLock { running[downloadKey(source, itemId)] }?.cancelAndJoin()
        val e = dao.get(source, itemId) ?: return null
        if (keepFinished && e.status == DownloadStatus.DONE) return null
        stopSystem(e)
        store.deleteFiles(e, fileBase(e))
        dao.delete(source, itemId)
        if (source == TORRENT_SOURCE) torrents.forget(itemId)
        return RemovedDownload(source, itemId, e.title, e.creatorName, clock(), e.contentRating)
    }

    // why: one write for all of [removed] (oldest first), put at the head of the list newest first
    private suspend fun rememberRemoved(removed: List<RemovedDownload>) {
        val newest = removed.asReversed()
        val keys = newest.map { it.key }.toSet()
        prefs.set(RemovedDownloadsPref, (newest + prefs.prefValue(RemovedDownloadsPref).filterNot { it.key in keys }).take(REMOVED_KEPT))
    }

    public suspend fun setPinned(source: String, itemId: String, pinned: Boolean) {
        dao.setPinned(source, itemId, pinned)
    }

    /** Copies every finished file (and sidecars) to [to], updates paths, deletes the old copies, then stores the choice (grill §7). */
    public suspend fun moveTo(to: DownloadLocation) {
        val from = currentLocation()
        if (from.path == to.path) return
        lock.withLock {
            moving = true
            running.values.filterNotNull()
        }.forEach { it.cancelAndJoin() }
        try {
            val target = to.path.toPath().also { it.mkdirs() }
            val rows = dao.list()
            for (e in rows) {
                if (e.status == DownloadStatus.DONE) continue
                if (e.status == DownloadStatus.RUNNING) dao.upsert(e.copy(status = DownloadStatus.QUEUED))
                stopSystem(e)
                // why: only what a new start can do without; a file found again (an SD card put back) stays until its replacement is there
                store.deletePartials(fileBase(e))
            }
            moveFiles(rows.filter { it.status == DownloadStatus.DONE }, target)
            store.choose(to)
        } finally {
            lock.withLock { moving = false }
            kick()
        }
    }

    // why: every file is copied first and the rows are saved together, so a failure on one file leaves every row and the chosen folder on the old location
    private suspend fun moveFiles(done: List<DownloadEntry>, target: Path) {
        val moved = mutableListOf<Pair<DownloadEntry, DownloadEntry>>()
        undoOnFailure({ moved.forEach { (old, copy) -> store.discardCopy(old, copy) } }) {
            for (e in done) store.copyTo(e, target)?.let { moved += e to it }
            db.useWriterConnection { tx ->
                tx.immediateTransaction<Unit> {
                    for ((_, copy) in moved) dao.upsert(copy)
                }
            }
        }
        moved.forEach { (old, copy) -> store.deleteOriginals(old, copy) }
    }

    /** Once per process: RUNNING rows -> QUEUED (RELAUNCH), DONE rows whose file is gone -> MISSING, start the runner, queue always-archive items whenever the feed changes. Idempotent. Not [relayed]: as after [holdRelayed]. */
    public fun start(relayed: Boolean = true) {
        if (!started.compareAndSet(false, true)) return
        if (!relayed) relayedWaits.value = RelayWaits()
        scope.launch {
            for (e in dao.list()) {
                val next = nextStatus(e.status, DownloadEvent.RELAUNCH)
                    ?: if (e.status == DownloadStatus.DONE && e.path?.let { it.toPath().exists() } != true) nextStatus(e.status, DownloadEvent.FILE_MISSING) else null
                if (next != null) dao.upsert(e.copy(status = next))
            }
            launch { db.feed().observeAlwaysArchive().collect { queueAlwaysArchive(it) } }
            launch { followReading() }
            launch { followRoutes() }
            launch { torrents.ready.collect { kick() } }
            while (true) {
                while (true) {
                    val e = claim(MAX_PARALLEL_DOWNLOADS) ?: break
                    val job = scope.launch(start = CoroutineStart.LAZY) {
                        try {
                            process(e)
                        } finally {
                            finished(e.key)
                        }
                    }
                    lock.withLock { running[e.key] = job }
                    job.start()
                    _busy.value = true
                }
                withTimeoutOrNull(WAKE_EVERY_MILLIS) { kicks.receive() }
            }
        }
    }

    /**
     * Stops cleanly before the system suspends the app: what runs goes back to the queue with its partial files and no failed attempt, and
     * nothing starts until [goOn]. What the system fetches ([SystemDownloads]) goes on.
     */
    override suspend fun hold(): Unit = putBack({ held = true }) { true }

    /** [hold] for the rows whose source goes through another device, until [goOnRelayed]; the others go on. */
    override suspend fun holdRelayed() {
        val close = {
            val before = relayedWaits.value ?: RelayWaits()
            relayedWaits.value = before.copy(sources = before.sources + sourceRelay.moved.value.keys, returning = false)
        }
        putBack(close) { waitsForRelay(it.source, it.itemId) }
    }

    override suspend fun goOnWhereRelayed() {
        lock.withLock { relayedWaits.value = relayedWaits.value?.copy(returning = true) }
        kick()
    }

    override suspend fun goOnRelayed() {
        lock.withLock { relayedWaits.value = null }
        kick()
    }

    /** Puts the running rows that are [chosen] back in the queue; from [close] on none of them is claimed. */
    private suspend fun putBack(close: () -> Unit, chosen: suspend (DownloadEntry) -> Boolean) {
        val jobs = lock.withLock {
            close()
            running.toMap()
        }
        val stopped = dao.list().filter { it.status == DownloadStatus.RUNNING && chosen(it) && host.systemDownloads?.isFetching(fileBase(it)) != true }
        stopped.forEach { jobs[it.key]?.cancelAndJoin() }
        // why: conditional, so one that finished or was paused meanwhile keeps what it became
        stopped.forEach { dao.requeueIfRunning(it.source, it.itemId, it.attempts, 0) }
        // why: a row that was being claimed had no job yet, and one that starts now ends at once
        lock.withLock { stopped.mapNotNull { running[it.key] } }.forEach { it.cancelAndJoin() }
    }

    /** Lets the queue run again after [hold]. */
    override suspend fun goOn() {
        lock.withLock { held = false }
        kick()
    }

    /** Re-check the queue now (new row, network change). */
    public fun kick() {
        kicks.trySend(Unit)
    }

    private suspend fun finished(key: String) {
        withContext(NonCancellable) {
            lock.withLock {
                running.remove(key)
                _busy.value = running.isNotEmpty()
            }
        }
        kick()
    }

    /** Marks the oldest runnable row RUNNING and registers it, or null. [limit]: free slots required (null for inline runs). */
    private suspend fun claim(limit: Int?): DownloadEntry? = lock.withLock {
        if (moving || held || (limit != null && running.size >= limit)) return null
        val wifiOnly = prefs.pref(ArchiveWifiOnlyPref).first()
        val torrentsReady = torrents.ready.first()
        val now = clock()
        for (e in dao.runnable(now)) {
            if (e.key in running || waitsForNetwork(e.source, e.kind, wifiOnly, torrentsReady) || waitsForRelay(e.source, e.itemId)) continue
            if (dao.markRunning(e.source, e.itemId) != 1) continue
            running[e.key] = null
            return e.copy(status = DownloadStatus.RUNNING)
        }
        null
    }

    internal suspend fun runNext(): Boolean {
        val e = claim(null) ?: return false
        _busy.value = true
        try {
            process(e)
        } finally {
            finished(e.key)
        }
        return true
    }

    /** Deletes the oldest evictable archive rows over the cap; [skip] is counted but never deleted (the file just written, and delete() would cancel the running job from inside itself). */
    private suspend fun evictArchive(skip: String? = null) {
        val cap = prefs.pref(ArchiveCapPref).first()
        // why: nothing is evicted under the cap, so the common case reads one sum and no rows
        if (dao.archiveUsedBytes() <= cap) return
        val watched = db.history().downloadWatches().associate { downloadKey(it.source, it.itemId) to it.lastWatchedAtMillis }
        evictionPlan(dao.list(), watched, cap, skip = skip).forEach { delete(it.source, it.itemId) }
    }

    private suspend fun process(e: DownloadEntry) {
        // why: a pause between claim and the job's registration found no job to cancel, so the row is checked here
        if (dao.get(e.source, e.itemId)?.status != DownloadStatus.RUNNING) return
        runCatchingContained {
            val dir = currentLocation().path.toPath().also { it.mkdirs() }
            val base = fileBase(e)
            if (e.kind == DownloadKind.ARCHIVE) evictArchive()
            sourceCalls.file(e.source, e.itemId, e.height, e.audioOnly)?.let { return processFile(e, it, dir, base) }
            if (e.type.paged) return processChapter(e, dir, base)
            if (e.type == ContentType.BOOK) return processBook(e, dir, base)
            if (e.type.downloadsChapters) return processAudiobook(e, dir, base)
            if (e.source == TORRENT_SOURCE) return processTorrent(e, dir, base)
            val (detail, streams) = resolve(e.toPlayItem())
            val choice = chooseDownload(
                streams,
                e.type,
                e.height,
                e.audioOnly,
                pickAudio(streams, prefs.playbackPrefs(device.metered.value, seriesKey(e.toPlayItem(), detail)).savedAudio, systemLanguage()),
                host.manifests != null,
            )
            if (choice == DownloadChoice.Unavailable) {
                dao.failIfRunning(e.source, e.itemId, MAX_RETRIES + 1, UNAVAILABLE_ERROR)
                return
            }
            val relay = sourceRelay.proxyFor(e.source)
            // why: the manifest fetcher may dial outside the app's clients (ffmpeg), so it reads the relay from the context
            val art = withContext(RelayContext(relay)) { fetcher.fetch(choice, streams, e.audioOnly, dir, base, subtitleChoice(streams, detail), filesOf(e, relay), relay?.http ?: http, reporter(e)) }
            val file = art.file
            // why: one conditional write, so a pause between a read and the write cannot be overwritten with DONE
            if (dao.completeIfRunning(e.source, e.itemId, file.toString(), file.size(), clock(), encodeDetail(detail), encodeSubtitles(art.subtitles)) == 0) {
                fetcher.discard(art)
                return
            }
            store.deleteReplaced(e, file, art.subtitles)
            if (e.kind == DownloadKind.ARCHIVE) evictArchive(skip = e.key)
        }.onFailure { t ->
            // why: what the source, the network or the disk throws is one failed attempt, recorded on the row, and an Error is too, so a row is
            // never left RUNNING (it would go back to QUEUED on the next launch and be claimed again at once, and an item that always throws
            // one would end every launch). A VM failure (isFatal) leaves after the record, like a crash, at most MAX_RETRIES + 1 times per
            // item; any other Error is this item's failure, as in SourceCalls.forEachOfSource, and does not end the app. A cancellation
            // leaves without a record
            if (t !is Exception) CrashReports.error("download", t)
            withContext(NonCancellable) { recordFailedAttempt(e, t) }
            if (t.isFatal()) throw t
        }
    }

    /** What the source of a finished download lists beside the subtitles kept with it; throws when the source cannot be asked. */
    public suspend fun subtitles(source: String, itemId: String): DownloadSubtitles {
        val e = finished(source, itemId)
        val (detail, streams) = resolve(e.toPlayItem())
        val kept = decodeSubtitles(e.subtitlesJson)
        // why: a kept one has a local address, so it is known by what the source called it; each stands for one listed
        val have = kept.map { Triple(it.language, it.label, it.auto) }.toMutableList()
        val offered = streams.subtitles.filterNot { have.remove(Triple(it.language, it.label, it.auto)) }
        return DownloadSubtitles(kept, offered, subtitleChoice(streams, detail).original, streams.playerHeaders)
    }

    /** Fetches [picked] of [found] beside a finished download, without its media, and answers how many arrived. */
    public suspend fun addSubtitles(source: String, itemId: String, found: DownloadSubtitles, picked: List<Subtitle>): Int {
        val e = finished(source, itemId)
        val path = checkNotNull(e.path)
        val base = fileBase(e)
        val taken = decodeSubtitles(e.subtitlesJson).mapNotNull { s -> s.url.toPath().name.takeIf { it.startsWith("$base.") }?.removePrefix("$base.")?.substringBeforeLast('.') }.toSet()
        val relay = sourceRelay.proxyFor(source)
        val saved = fetcher.saveSubtitles(picked, found.headers, checkNotNull(path.toPath().parent), base, relay?.http ?: http, taken)
        // why: deleted, replaced or being moved meanwhile, so these files belong to no row
        val stored = lock.withLock {
            val row = dao.get(source, itemId)
            val same = !moving && row?.status == DownloadStatus.DONE && row.path == path
            if (same) dao.setSubtitlesJson(source, itemId, encodeSubtitles(decodeSubtitles(row.subtitlesJson) + saved))
            same
        }
        if (!stored) saved.forEach { it.url.toPath().deleteQuietly() }
        check(stored) { "The download changed" }
        return saved.size
    }

    private suspend fun finished(source: String, itemId: String): DownloadEntry = checkNotNull(dao.get(source, itemId)?.takeIf { it.status == DownloadStatus.DONE }) { "Not a finished download" }

    private suspend fun subtitleChoice(streams: Streams, detail: Detail?): SubtitleChoice {
        val keep = prefs.prefValue(DownloadSubtitlesPref)
        val chosen = if (keep == SubtitleKeep.CHOSEN) prefs.prefValue(DownloadSubtitleLanguagesPref) else ""
        // why: a list nobody picked yet is the languages the user reads
        val languages = keptLanguagesFor(chosen.ifBlank { prefs.prefValue(KeptLanguagesPref) }, systemLanguage())
        // why: only an audio marked original says what the work was made in; a first listed one may be a dub
        val original = streams.streams.firstOrNull { it.original && !it.language.isNullOrBlank() }?.language ?: detail?.item?.originalLanguage?.takeIf { it.isNotBlank() }
        return SubtitleChoice(keep, languages, original)
    }

    private suspend fun filesOf(e: DownloadEntry, relay: RelayProxy?): FileFetch = FileFetch(
        relay?.http ?: http,
        host.systemDownloads,
        relayed = relay != null,
        unmeteredOnly = e.kind == DownloadKind.ARCHIVE && prefs.prefValue(ArchiveWifiOnlyPref),
        isDirect = { isDirect(e.source) },
    )

    /** Writes the progress of [e] to its row, twice a second at most. */
    private fun reporter(e: DownloadEntry): (Long, Long?) -> Unit {
        var last = 0L
        return { done, total ->
            val now = clock()
            if (now - last >= PROGRESS_EVERY_MILLIS) {
                last = now
                scope.launch { dao.setProgress(e.source, e.itemId, done, total) }
            }
        }
    }

    /** Saves [from] as one file, or a comic's as the chapter it holds. */
    private suspend fun processFile(e: DownloadEntry, from: SourceFile, dir: Path, base: String) {
        if (!from.mayBeKept) {
            store.deletePartials(base)
            dao.failIfRunning(e.source, e.itemId, MAX_RETRIES + 1, FORBIDDEN_ERROR)
            return
        }
        val part = dir / "$base.part"
        val size = totalFile(part)
        // why: another size is another file (a different quality, or one that took its place), so what is there is not its start
        if (!size.isFile() || size.readText() != from.size.toString()) part.deleteQuietly()
        val comic = e.type.paged && from.extension == COMIC_ARCHIVE
        if (comic && refused(e, base) { ComicLimits().checkFile(from.size) }) return
        size.writeText(from.size.toString())
        val report = reporter(e)
        from.save(part) { done -> report(done, from.size) }
        if (comic) return keepComic(e, part, dir, base)
        size.deleteQuietly()
        val file = dir / "$base.${from.extension}"
        check(part.renameOver(file)) { "cannot move ${part.name} to ${file.name}" }
        // why: a pause after the last byte still wins, and then the file is not a download
        if (dao.completeIfRunning(e.source, e.itemId, file.toString(), file.size(), clock(), encodeDetail(from.detail), null) == 0) {
            file.deleteQuietly()
            return
        }
        store.deleteReplaced(e, file)
        if (e.kind == DownloadKind.ARCHIVE) evictArchive(skip = e.key)
    }

    /** Unpacks the comic [archive] into the same folder a chapter fetched page by page gets. */
    private suspend fun keepComic(e: DownloadEntry, archive: Path, dir: Path, base: String) {
        val temp = chapterTempDir(dir, base)
        // why: a page is not renamed when it is whole, so what an attempt that ended halfway left says nothing
        temp.deleteTree()
        temp.mkdirs()
        var names = emptyList<String>()
        if (refused(e, base) { names = unpackComic(archive, temp) }) return
        writeChapterIndex(temp, names.map { PageImage(it) }, names)
        archive.deleteQuietly()
        totalFile(archive).deleteQuietly()
        keepChapter(e, temp, dir, base, names)
    }

    /** Whether [check] refused the comic of [e]: another try would not help, so the row fails and nothing of it stays. */
    private suspend fun refused(e: DownloadEntry, base: String, check: suspend () -> Unit): Boolean = try {
        check()
        false
    } catch (r: ComicRejected) {
        store.deletePartials(base)
        dao.failIfRunning(e.source, e.itemId, MAX_RETRIES + 1, r.message ?: UNAVAILABLE_ERROR)
        true
    }

    private suspend fun processTorrent(e: DownloadEntry, dir: Path, base: String) {
        try {
            val there = torrents.fetch(e.itemId, e.url, dir, base, reporter(e)) { got ->
                val done = dao.completeIfRunning(e.source, e.itemId, got.file.toString(), got.size, clock(), null, encodeSubtitles(got.subtitles)) != 0
                if (done) store.deleteReplaced(e, got.file, got.subtitles)
                done
            }
            if (!there) dao.failIfRunning(e.source, e.itemId, MAX_RETRIES + 1, UNAVAILABLE_ERROR)
        } catch (_: TorrentNotNowException) {
            // why: nothing failed, so the row waits for its network with the attempts it had
            dao.requeueIfRunning(e.source, e.itemId, e.attempts, 0)
        }
    }

    // why: with device sync closed nothing says which sources the automatic route sent through a device in an earlier run, until one is blocked
    private suspend fun waitsForItsRelay(e: DownloadEntry, t: Throwable): Boolean {
        if (relayedWaits.value == null || !looksBlocked(t) || !prefs.prefValue(SyncOnPref) || !sourceRelay.mayMove(e.source)) return false
        return lock.withLock {
            val waits = relayedWaits.value
            // why: with a device there the row would not wait but start again at once, and be blocked again
            if (waits == null || (waits.returning && sourceRelay.isReady(e.source))) return false
            // why: the row alone, since one may be blocked for what it is (a region lock) and its source's others not
            relayedWaits.value = waits.copy(rows = waits.rows + e.key)
            true
        }
    }

    private suspend fun recordFailedAttempt(e: DownloadEntry, t: Throwable) {
        val row = dao.get(e.source, e.itemId)?.takeIf { it.status == DownloadStatus.RUNNING } ?: return
        if (waitsForItsRelay(e, t)) {
            dao.requeueIfRunning(e.source, e.itemId, row.attempts, 0)
            return
        }
        val attempts = row.attempts + 1
        val next = nextStatus(DownloadStatus.RUNNING, DownloadEvent.FAIL, attempts)
        if (next == DownloadStatus.QUEUED) {
            dao.requeueIfRunning(e.source, e.itemId, attempts, clock() + retryDelayMillis(attempts))
        } else {
            dao.failIfRunning(e.source, e.itemId, attempts, if (t is TorrentNobodyException) NOBODY_ERROR else t.message ?: t::class.simpleName)
        }
    }

    // why: pages go to `<base>.chapter.part` and the folder is renamed only when all are there, so a half chapter never looks finished (ADR 0010)
    private suspend fun processChapter(e: DownloadEntry, dir: Path, base: String) {
        val pages = try {
            pages(e.toPlayItem())
        } catch (_: PagesUnsupported) {
            null
        }
        if (pages == null || pages.images.isEmpty()) {
            dao.failIfRunning(e.source, e.itemId, MAX_RETRIES + 1, UNAVAILABLE_ERROR)
            return
        }
        val count = pages.images.size
        val temp = chapterTempDir(dir, base)
        // why: a different page count means another edition of the chapter, so the pages already there may not match
        if (e.pageCount != null && e.pageCount != count) temp.deleteTree()
        temp.mkdirs()
        val have = pages.images.indices.count { (temp / pageFileName(it, count, pages.images[it].url)).exists() }
        dao.setPages(e.source, e.itemId, have, count)
        val relay = sourceRelay.proxyFor(e.source)
        val names = fetchChapter(relay?.http ?: http, pages, temp, { sourceCalls.picture(e.source, it) }, pageGate(e.source, relay)) { done -> dao.setPages(e.source, e.itemId, done, count) }
        writeChapterIndex(temp, pages.images, names)
        keepChapter(e, temp, dir, base, names)
    }

    // why: one at a time, as before, for the app's own sources (their pictures are no plain fetch), through another device (its connection is
    // shared with sync), through the WireGuard tunnel (refusals that come together would count as three in a row and change its server,
    // BlockSwitch) and where the user set a rate limit
    private suspend fun pageGate(source: String, relay: RelayProxy?): PageGate? {
        if (relay != null || isBuiltInSource(source)) return null
        network.awaitStored()
        if (network.settings.tunnel != null) return null
        val extension = parseSourceKey(source).first
        if (prefs.prefValue(rateLimitPref(extension)) is RateLimit.Fixed) return null
        return pageGates.getOrCreate(extension) { PageGate() }
    }

    /** Makes the folder [temp], with every page of [names] in it, the finished chapter of [e]. */
    private suspend fun keepChapter(e: DownloadEntry, temp: Path, dir: Path, base: String, names: List<String>) {
        if (dao.get(e.source, e.itemId)?.status != DownloadStatus.RUNNING) {
            temp.deleteTree()
            return
        }
        val folder = dir / base
        folder.deleteTree()
        check(temp.renameOver(folder)) { "cannot move ${temp.name} to ${folder.name}" }
        val size = names.sumOf { (folder / it).size() }
        // why: a pause after the check above still wins, and then the folder is not a download
        if (dao.completeChapterIfRunning(e.source, e.itemId, folder.toString(), size, names.size, clock()) == 0) folder.deleteTree() else store.deleteReplaced(e, folder)
    }

    // why: chapters go to `<base>.audiobook.part`, one file each, and the folder is renamed only when all are there, so a half book never looks finished (ADR 0010 and docs/library.md)
    private suspend fun processAudiobook(e: DownloadEntry, dir: Path, base: String) {
        val detail = sourceCalls.callSource(e.source) { it.detail(e.itemId) }
        val parts = detail.parts
        if (parts.isEmpty()) {
            dao.failIfRunning(e.source, e.itemId, MAX_RETRIES + 1, UNAVAILABLE_ERROR)
            return
        }
        val count = parts.size
        val chapters = parts.map { AudiobookChapter(it.id, it.title, it.durationSeconds) }
        val temp = audiobookTempDir(dir, base)
        // why: another chapter list is another edition of the book, so the files already there may not match
        if (readAudiobookIndex(temp)?.parts?.map { it.id } != parts.map { it.id }) temp.deleteTree()
        temp.mkdirs()
        writeAudiobookIndex(temp, AudiobookIndex(chapters))
        var done = parts.indices.count { finishedChapterFile(temp, it, count) != null }
        dao.setPages(e.source, e.itemId, done, count)
        val relay = sourceRelay.proxyFor(e.source)
        val names = parts.mapIndexed { i, part ->
            finishedChapterFile(temp, i, count)?.name ?: run {
                val streams = sourceCalls.callSource(e.source) { it.streams(part.id) }.fromSource(e.source).copy(subtitles = emptyList())
                    .let { sourceCalls.streamsWithWebViewHeaders(e.source, it) }
                val choice = chooseDownload(streams, e.type, null, true, pickAudio(streams, prefs.playbackPrefs(device.metered.value, seriesKey(e.toPlayItem(), null)).savedAudio, systemLanguage()), host.manifests != null)
                if (choice == DownloadChoice.Unavailable) {
                    dao.failIfRunning(e.source, e.itemId, MAX_RETRIES + 1, UNAVAILABLE_ERROR)
                    return
                }
                // why: the manifest fetcher may dial outside the app's clients (ffmpeg), so it reads the relay from the context; bytes go unreported because the bar counts chapters (pagesDone) on purpose, the book's byte total being unknown up front
                val art = withContext(RelayContext(relay)) { fetcher.fetch(choice, streams, true, temp, chapterFileBase(i, count), subtitleChoice(streams, null), FileFetch(relay?.http ?: http), relay?.http ?: http) { _, _ -> } }
                dao.setPages(e.source, e.itemId, ++done, count)
                art.file.name
            }
        }
        writeAudiobookIndex(temp, AudiobookIndex(chapters.mapIndexed { i, c -> c.copy(file = names[i]) }))
        if (dao.get(e.source, e.itemId)?.status != DownloadStatus.RUNNING) {
            temp.deleteTree()
            return
        }
        val folder = dir / base
        folder.deleteTree()
        check(temp.renameOver(folder)) { "cannot move ${temp.name} to ${folder.name}" }
        val size = (names + AUDIOBOOK_INDEX).sumOf { (folder / it).size() }
        // why: a pause after the check above still wins, and then the folder is not a download
        if (dao.completeAudiobookIfRunning(e.source, e.itemId, folder.toString(), size, count, clock(), encodeDetail(detail)) == 0) folder.deleteTree() else store.deleteReplaced(e, folder)
    }

    // why: an EPUB goes to `<base>.epub.part` and an HTML book to `<base>.book.part`, renamed only when whole, so a half book never looks finished (ADR 0010 and docs/reader.md)
    private suspend fun processBook(e: DownloadEntry, dir: Path, base: String) {
        val content = try {
            streamRepository.bookContent(e.source, e.itemId)
        } catch (_: BookUnsupported) {
            null
        }
        val epubUrl = content?.epub
        if (content == null || (epubUrl == null && content.html.isNullOrBlank())) {
            dao.failIfRunning(e.source, e.itemId, MAX_RETRIES + 1, UNAVAILABLE_ERROR)
            return
        }
        val client = sourceRelay.proxyFor(e.source)?.http ?: http
        if (epubUrl != null) processEpub(e, dir, base, client, epubUrl, content.headers) else processHtmlBook(e, dir, base, client, content)
    }

    private suspend fun processEpub(e: DownloadEntry, dir: Path, base: String, client: HttpClient, url: String, headers: Map<String, String>) {
        val part = dir / "$base.epub.part"
        try {
            // why: a source's EPUB is untrusted, so the fetch stops at the cap instead of filling the disk first (docs/reader.md)
            fetchTo(client, url, headers, part) { done, total ->
                if (done > MAX_EPUB_BYTES || (total ?: 0) > MAX_EPUB_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 100 MB")
            }
            openEpubPackage(part).use { }
        } catch (r: BookRejected) {
            part.deleteQuietly()
            totalFile(part).deleteQuietly()
            dao.failIfRunning(e.source, e.itemId, MAX_RETRIES + 1, r.message ?: UNAVAILABLE_ERROR)
            return
        }
        totalFile(part).deleteQuietly()
        val file = dir / "$base.epub"
        check(part.renameOver(file)) { "cannot move ${part.name} to ${file.name}" }
        // why: a pause after the fetch still wins, and then the file is not a download
        if (dao.completeIfRunning(e.source, e.itemId, file.toString(), file.size(), clock(), null, null) == 0) file.deleteQuietly() else store.deleteReplaced(e, file)
    }

    private suspend fun processHtmlBook(e: DownloadEntry, dir: Path, base: String, client: HttpClient, content: BookContent) {
        val temp = bookTempDir(dir, base)
        temp.deleteTree()
        val size = fetchBook(client, content, temp) { done, count -> dao.setPages(e.source, e.itemId, done, count) }
        if (dao.get(e.source, e.itemId)?.status != DownloadStatus.RUNNING) {
            temp.deleteTree()
            return
        }
        val folder = dir / base
        folder.deleteTree()
        check(temp.renameOver(folder)) { "cannot move ${temp.name} to ${folder.name}" }
        val count = folder.children().count { it.name.startsWith("img-") }
        if (dao.completeChapterIfRunning(e.source, e.itemId, folder.toString(), size, count, clock()) == 0) folder.deleteTree() else store.deleteReplaced(e, folder)
    }

    // why: the chapter this device opened last starts both; a history row sync brought from another device never does (ADR 0010)
    private suspend fun followReading() {
        db.history().observeLatestOf(thisDevice.idAndName().first)
            .filterNotNull()
            .filter { it.type.paged && it.entry != null }
            .distinctUntilChangedBy { downloadKey(it.source, it.itemId) }
            .collectLatest { row ->
                // why: a source error, an Error included, must not end the watch, the runner loop or the archive watcher it runs beside; the next chapter opened tries again
                runCatchingContained { readAlong(row) }.onFailure { if (it !is Exception) CrashReports.error("download-read-along", it) }
            }
    }

    /**
     * Download ahead and delete after read for the chapter [row] just opened (ADR 0010): queues the next chapters the reader's Next walks to as
     * ARCHIVE rows (the archive's Wi-Fi rule and cap apply), skipping rows that exist and removed downloads, then deletes the read chapters of
     * the work other than the open one and those ahead. Source errors propagate before anything is deleted.
     */
    internal suspend fun readAlong(row: HistoryEntry) {
        val ref = row.entry ?: return
        if (!row.type.paged) return
        val count = prefs.prefValue(DownloadAheadPref)
        val deleteRead = prefs.prefValue(DeleteReadPref)
        if (count == 0 && !deleteRead) return
        val (ahead, complete) = if (count > 0) aheadOf(row.source, ref, row.itemId, count) else EntriesAhead(emptyList(), complete = true)
        if (deleteRead) {
            val work = dao.list().filter { it.source == row.source && it.entry?.seriesId == ref.seriesId }
            val finished = readRows(work).map { it.key }.toSet()
            val keep = ahead.map { it.id }.toSet()
            // why: a chapter read on and deleted is not a removal, so it is not added to the removed list and can be downloaded again
            readToDelete(work, row.source, ref.seriesId, row.itemId, finished).filter { it.itemId !in keep && (complete || it.isBefore(ref)) }.forEach { removeRow(it.source, it.itemId, keepFinished = false) }
        }
        if (ahead.isEmpty()) return
        val removed = prefs.prefValue(RemovedDownloadsPref).map { it.key }.toSet()
        for (item in ahead) {
            val key = downloadKey(row.source, item.id)
            if (!item.type.paged || key in removed || dao.get(row.source, item.id) != null) continue
            dao.upsert(item.toPlayItem(row.source).toDownloadEntry(DownloadKind.ARCHIVE, audioOnly = false, height = null, nowMillis = clock()))
        }
        kick()
    }

    // why: with some of the chapters ahead not known, only an earlier volume, or a lower number in the open one's, says that a chapter is not among them
    private fun DownloadEntry.isBefore(open: EntryRef): Boolean {
        val own = entry ?: return false
        return if (own.sectionId == open.sectionId) isLess(own.number, open.number) else isLess(own.section, open.section)
    }

    private fun <T : Comparable<T>> isLess(a: T?, b: T?): Boolean = a != null && b != null && a < b

    // why: the same walk as the reader's Next, with the work's "skip read chapters", so the chapters downloaded are the ones it opens
    private suspend fun aheadOf(source: String, ref: EntryRef, currentId: String, count: Int): EntriesAhead = seriesRepository.entriesAhead(source, ref, currentId, count, workReader.setting(SkipReadPref, source, ref.seriesId).first())

    internal suspend fun queueAlwaysArchive(feed: List<FeedItem>) {
        val subs = db.subscriptions().list()
        if (subs.none { it.alwaysArchiveSinceMillis != null }) return
        val height = defaultHeight()
        alwaysArchiveCandidates(subs, feed, dao.keys().toSet() + prefs.prefValue(RemovedDownloadsPref).map { it.key })
            .forEach { archive(it.toPlayItem(), height, audioOnly = false) }
    }
}
