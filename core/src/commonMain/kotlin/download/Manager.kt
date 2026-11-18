package io.gitlab.marcosfariasdev.tyba.core.download

import io.gitlab.marcosfariasdev.tyba.core.extension.openRuntime
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadKind
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.core.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
import io.gitlab.marcosfariasdev.tyba.core.library.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.subtitle.STORED_AS_IS
import io.gitlab.marcosfariasdev.tyba.core.subtitle.forEngine
import io.gitlab.marcosfariasdev.tyba.core.player.audioLanguagesOf
import io.gitlab.marcosfariasdev.tyba.core.player.pickAudioLanguage
import io.gitlab.marcosfariasdev.tyba.core.player.originalAudioOf
import io.gitlab.marcosfariasdev.tyba.core.player.podcastStreams
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/** Stored in DownloadEntry.error when nothing downloadable exists (live, or manifest-only without ffmpeg); the UI shows "Download unavailable". */
public const val UNAVAILABLE_ERROR: String = "unavailable"

private const val PROGRESS_EVERY_MILLIS = 500L
private const val WAKE_EVERY_MILLIS = 30_000L

public class DownloadManager(
    private val library: Library,
    private val host: DownloadHost,
    /** No request timeout on purpose: downloads run for minutes. */
    private val http: HttpClient = HttpClient(),
    private val scope: CoroutineScope = library.scope,
    private val systemLanguage: () -> String = { java.util.Locale.getDefault().language },
    /** Detail + streams for an item; tests replace it. */
    internal val resolve: suspend (PlayItem) -> Pair<Detail?, Streams> = { library.resolveForDownload(it) },
) {
    private val dao get() = library.db.downloads()
    private val lock = Mutex()
    /** Keys being processed; the job is null for runNext() (inline). Guarded by [lock]. */
    private val running = HashMap<String, Job?>()
    private val kicks = Channel<Unit>(Channel.CONFLATED)
    private val started = AtomicBoolean(false)
    private val _busy = MutableStateFlow(false)

    public fun downloads(): Flow<List<DownloadEntry>> = dao.observe()
    public val supportsManifests: Boolean get() = host.supportsManifests
    public fun locations(): List<DownloadLocation> = host.locations()

    public suspend fun currentLocation(): DownloadLocation {
        val path = library.db.settings().get(DOWNLOAD_LOCATION_SETTING)
        return host.locations().firstOrNull { it.path == path } ?: host.locations().first()
    }

    /** True while at least one download runs (004.5 keeps an Android foreground worker alive on it). */
    public val busy: StateFlow<Boolean> get() = _busy

    private suspend fun defaultHeight(): Int? = (library.downloadQuality().first() as? Quality.Max)?.height

    /** Manual download (grill §2): height from downloadQuality(); an archived row becomes manual (never evicted); live is ignored. */
    public suspend fun download(item: PlayItem, audioOnly: Boolean = false) {
        if (item.type == ContentType.LIVE) return
        val e = dao.get(item.source, item.itemId)
        when {
            e == null -> dao.upsert(item.toDownloadEntry(DownloadKind.MANUAL, audioOnly, defaultHeight(), library.clock()))
            e.kind == DownloadKind.ARCHIVE -> dao.upsert(e.copy(kind = DownloadKind.MANUAL))
            e.status == DownloadStatus.FAILED || e.status == DownloadStatus.MISSING -> resume(item.source, item.itemId)
            else -> return
        }
        kick()
    }

    /** Archive download (30 s rule, always-archive): no-op for live or when a row exists. Works with the toggle off. */
    public suspend fun archive(item: PlayItem, height: Int?, audioOnly: Boolean) {
        if (item.type == ContentType.LIVE || dao.get(item.source, item.itemId) != null) return
        dao.upsert(item.toDownloadEntry(DownloadKind.ARCHIVE, audioOnly, height, library.clock()))
        kick()
    }

    /** The 30 s rule: archive() only when "Archive as you go" is on (grill §4). */
    public suspend fun archiveWatched(item: PlayItem, height: Int?, audioOnly: Boolean) {
        if (library.archiveEnabled().first()) archive(item, height, audioOnly)
    }

    public suspend fun pause(source: String, itemId: String) {
        if (dao.pause(source, itemId) == 0) return
        lock.withLock { running[downloadKey(source, itemId)] }?.cancel()
    }

    /** Resume, Retry and "Download again" (PAUSED, FAILED, MISSING -> QUEUED, attempts reset). */
    public suspend fun resume(source: String, itemId: String) {
        val e = dao.get(source, itemId) ?: return
        val next = nextStatus(e.status, DownloadEvent.RESUME) ?: return
        dao.upsert(e.copy(status = next, attempts = 0, retryAtMillis = 0, error = null))
        kick()
    }

    /** Stops and forgets an unfinished download, deleting its temp files. */
    public suspend fun cancel(source: String, itemId: String): Unit = remove(source, itemId, keepFinished = true)

    /** Deletes the row, its file, sidecars and temp files (assumptions: deleting a download removes its file). */
    public suspend fun delete(source: String, itemId: String): Unit = remove(source, itemId, keepFinished = false)

    private suspend fun remove(source: String, itemId: String, keepFinished: Boolean) {
        lock.withLock { running[downloadKey(source, itemId)] }?.cancelAndJoin()
        val e = dao.get(source, itemId) ?: return
        if (keepFinished && e.status == DownloadStatus.DONE) return
        deleteFiles(e, File(currentLocation().path))
        dao.delete(source, itemId)
    }

    /** True when [path] lies inside one of the download locations; a restored backup can carry any path, and we must not delete or move files we did not write. */
    private fun managed(path: String): Boolean {
        val f = File(path).canonicalFile.toPath()
        return host.locations().any { f.startsWith(File(it.path).canonicalFile.toPath()) }
    }

    private fun deleteFiles(e: DownloadEntry, dir: File) {
        e.path?.takeIf(::managed)?.let { File(it).delete() }
        decodeSubtitles(e.subtitlesJson).forEach { if (managed(it.url)) File(it.url).delete() }
        val base = fileBase(e)
        listOf("part", "video.part", "audio.part").forEach { File(dir, "$base.$it").delete() }
    }

    public suspend fun setPinned(source: String, itemId: String, pinned: Boolean) {
        dao.setPinned(source, itemId, pinned)
    }

    /** Copies every finished file (and sidecars) to [to], updates paths, deletes the old copies, then stores the choice (grill §7). */
    public suspend fun moveTo(to: DownloadLocation) {
        val from = currentLocation()
        if (from.path == to.path) return
        lock.withLock { running.values.filterNotNull() }.forEach { it.cancelAndJoin() }
        val target = File(to.path).apply { mkdirs() }
        for (e in dao.list()) {
            if (e.status == DownloadStatus.RUNNING) { dao.upsert(e.copy(status = DownloadStatus.QUEUED)); deleteFiles(e, File(from.path)); continue }
            if (e.status != DownloadStatus.DONE) { deleteFiles(e, File(from.path)); continue }
            val old = e.path?.takeIf(::managed)?.let(::File)?.takeIf { it.exists() } ?: continue
            val moved = old.copyTo(File(target, old.name), overwrite = true)
            val subs = decodeSubtitles(e.subtitlesJson)
            val newSubs = subs.map { s -> File(s.url).takeIf { managed(s.url) && it.exists() }?.let { f -> s.copy(url = f.copyTo(File(target, f.name), overwrite = true).path) } ?: s }
            dao.upsert(e.copy(path = moved.path, subtitlesJson = encodeSubtitles(newSubs)))
            old.delete()
            subs.zip(newSubs).forEach { (o, n) -> if (o.url != n.url) File(o.url).delete() }
        }
        library.db.settings().put(Setting(DOWNLOAD_LOCATION_SETTING, to.path))
        kick()
    }

    /** Once per process: RUNNING rows -> QUEUED (RELAUNCH), DONE rows whose file is gone -> MISSING, start the runner, queue always-archive items whenever the feed changes. Idempotent. */
    public fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            for (e in dao.list()) {
                val next = nextStatus(e.status, DownloadEvent.RELAUNCH)
                    ?: if (e.status == DownloadStatus.DONE && e.path?.let { File(it).exists() } != true) nextStatus(e.status, DownloadEvent.FILE_MISSING) else null
                if (next != null) dao.upsert(e.copy(status = next))
            }
            launch { library.db.feed().observe().collect { queueAlwaysArchive(it) } }
            while (true) {
                while (true) {
                    val e = claim(MAX_PARALLEL_DOWNLOADS) ?: break
                    val job = scope.launch(start = CoroutineStart.LAZY) {
                        try { process(e) } finally { finished(e.key) }
                    }
                    lock.withLock { running[e.key] = job }
                    job.start()
                    _busy.value = true
                }
                withTimeoutOrNull(WAKE_EVERY_MILLIS) { kicks.receive() }
            }
        }
    }

    /** Re-check the queue now (new row, network change). */
    public fun kick() { kicks.trySend(Unit) }

    private suspend fun finished(key: String) {
        withContext(NonCancellable) { lock.withLock { running.remove(key); _busy.value = running.isNotEmpty() } }
        kick()
    }

    /** Marks the oldest runnable row RUNNING and registers it, or null. [limit]: free slots required (null for inline runs). */
    private suspend fun claim(limit: Int?): DownloadEntry? = lock.withLock {
        if (limit != null && running.size >= limit) return null
        val wifiOnly = library.archiveWifiOnly().first()
        val now = library.clock()
        val e = dao.list().firstOrNull {
            it.status == DownloadStatus.QUEUED && it.retryAtMillis <= now && it.key !in running &&
                !(it.kind == DownloadKind.ARCHIVE && wifiOnly && !host.unmetered())
        } ?: return null
        val r = e.copy(status = DownloadStatus.RUNNING)
        dao.upsert(r)
        running[r.key] = null
        r
    }

    internal suspend fun runNext(): Boolean {
        val e = claim(null) ?: return false
        _busy.value = true
        try { process(e) } finally { finished(e.key) }
        return true
    }

    private fun fileBase(e: DownloadEntry): String {
        val title = e.title.replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").trim().take(80)
        val hash = MessageDigest.getInstance("SHA-1").digest(e.key.encodeToByteArray()).joinToString("") { "%02x".format(it) }.take(8)
        return "$title [$hash]"
    }

    /** Deletes the oldest evictable archive rows over the cap; [skip] is counted but never deleted (the file just written, and delete() would cancel the running job from inside itself). */
    private suspend fun evictArchive(skip: String? = null) {
        val watched = library.db.history().list().associate { downloadKey(it.source, it.itemId) to it.lastWatchedAtMillis }
        evictionPlan(dao.list(), watched, library.archiveCapBytes().first()).filter { it.key != skip }.forEach { delete(it.source, it.itemId) }
    }

    private suspend fun process(e: DownloadEntry) {
        try {
            val dir = File(currentLocation().path).apply { mkdirs() }
            val base = fileBase(e)
            if (e.kind == DownloadKind.ARCHIVE) evictArchive()
            val (detail, streams) = resolve(e.toPlayItem())
            val choice = chooseDownload(
                streams, e.type, e.height, e.audioOnly, pickAudioLanguage(audioLanguagesOf(streams), systemLanguage(), originalAudioOf(streams)), host.supportsManifests,
            )
            if (choice == DownloadChoice.Unavailable) {
                dao.upsert((dao.get(e.source, e.itemId) ?: return).copy(status = DownloadStatus.FAILED, error = UNAVAILABLE_ERROR, attempts = MAX_RETRIES + 1))
                return
            }
            val part = File(dir, "$base.part")
            var lastReport = 0L
            fun report(done: Long, total: Long?) {
                val now = library.clock()
                if (now - lastReport < PROGRESS_EVERY_MILLIS) return
                lastReport = now
                scope.launch { dao.setProgress(e.source, e.itemId, done, total) }
            }
            val ext = when (choice) {
                is DownloadChoice.Single -> {
                    fetchTo(http, choice.stream.url, streams.playerHeaders, part, ::report)
                    fileExtension(choice.stream)
                }
                is DownloadChoice.Separate -> {
                    val v = File(dir, "$base.video.part"); val a = File(dir, "$base.audio.part")
                    var vd = 0L; var vt: Long? = null; var ad = 0L; var at: Long? = null
                    fetchTo(http, choice.video.url, streams.playerHeaders, v) { d, t -> vd = d; vt = t; report(vd + ad, vt?.let { x -> at?.let { x + it } }) }
                    fetchTo(http, choice.audio.url, streams.playerHeaders, a) { d, t -> ad = d; at = t; report(vd + ad, vt?.let { x -> at?.let { x + it } }) }
                    host.mux(v, a, part)
                    v.delete(); a.delete()
                    host.muxExtension
                }
                is DownloadChoice.Manifest -> {
                    host.fetchManifest(choice.stream.url, streams.playerHeaders, choice.maxHeight, e.audioOnly, part) { report(it, null) }
                    host.muxExtension
                }
                DownloadChoice.Unavailable -> error("unreachable")
            }
            val subs = pickSubtitles(streams.subtitles, systemLanguage()).mapNotNull { s ->
                runCatching {
                    val lang = s.language.replace(Regex("[^A-Za-z0-9-]"), "_")
                    val sub = File(dir, "$base.$lang.sub.part")
                    sub.delete()
                    fetchTo(http, s.url, streams.playerHeaders, sub)
                    // shortcut: a 10 MiB cap, no streaming; real subtitles are far smaller
                    if (sub.length() > 10L shl 20) { sub.delete(); return@runCatching null }
                    val out = runCatching { forEngine(sub.readText(), s.format, s.url, STORED_AS_IS) }.getOrNull()
                    if (out != null) {
                        val f = File(dir, "$base.$lang.${out.format.extension}")
                        f.delete()
                        f.writeText(out.text)
                        sub.delete()
                        s.copy(url = f.path, format = out.format.name.lowercase())
                    } else {
                        val suffix = s.url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "")
                            .takeIf { it.length in 2..4 && it.all(Char::isLetterOrDigit) } ?: "vtt"
                        val f = File(dir, "$base.$lang.$suffix")
                        f.delete()
                        check(sub.renameTo(f)) { "Cannot write ${f.path}" }
                        s.copy(url = f.path)
                    }
                }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            }
            val file = File(dir, "$base.$ext")
            file.delete()
            check(part.renameTo(file)) { "Cannot write ${file.path}" }
            val row = dao.get(e.source, e.itemId)
            if (row == null || row.status != DownloadStatus.RUNNING) {
                file.delete(); subs.forEach { File(it.url).delete() }
                return
            }
            dao.upsert(row.copy(
                status = DownloadStatus.DONE, path = file.path, sizeBytes = file.length(), downloadedBytes = file.length(),
                completedAtMillis = library.clock(), detailJson = encodeDetail(detail), subtitlesJson = encodeSubtitles(subs), error = null,
            ))
            if (e.kind == DownloadKind.ARCHIVE) evictArchive(skip = e.key)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            val row = dao.get(e.source, e.itemId)?.takeIf { it.status == DownloadStatus.RUNNING } ?: return
            val attempts = row.attempts + 1
            val next = nextStatus(DownloadStatus.RUNNING, DownloadEvent.FAIL, attempts)
            dao.upsert(
                if (next == DownloadStatus.QUEUED) row.copy(status = next, attempts = attempts, retryAtMillis = library.clock() + retryDelayMillis(attempts))
                else row.copy(status = DownloadStatus.FAILED, attempts = attempts, error = t.message ?: t::class.simpleName),
            )
        }
    }

    internal suspend fun queueAlwaysArchive(feed: List<FeedItem>) {
        val height = defaultHeight()
        alwaysArchiveCandidates(library.db.subscriptions().list(), feed, dao.list().map { it.key }.toSet())
            .forEach { archive(it.toPlayItem(), height, audioOnly = false) }
    }
}

internal suspend fun Library.resolveForDownload(item: PlayItem): Pair<Detail?, Streams> =
    if (item.source == RSS_SOURCE) null to podcastStreams(item)
    else (openRuntime(item.source) ?: throw IllegalStateException("No extension for ${item.source}"))
        .use { rt -> runCatching { rt.detail(item.itemId) }.getOrNull() to rt.streams(item.itemId) }
