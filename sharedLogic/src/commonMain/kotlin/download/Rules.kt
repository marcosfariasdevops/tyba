package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isBuiltInSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.downloadsChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.paged

/** Stored in DownloadEntry.error when nothing downloadable exists (live, or manifest-only without ffmpeg); the UI shows "Download unavailable". */
public const val UNAVAILABLE_ERROR: String = "unavailable"

/** Stored in DownloadEntry.error when nobody shares the torrent of the file; the UI says so. */
public const val NOBODY_ERROR: String = "nobody"

/** Stored in DownloadEntry.error when who published the item forbids that a copy stays. */
public const val FORBIDDEN_ERROR: String = "forbidden"

/** Whether [error] says that trying again is no use. */
internal fun isLasting(error: String?): Boolean = error == UNAVAILABLE_ERROR || error == FORBIDDEN_ERROR

public const val MAX_RETRIES: Int = 3
public const val MAX_PARALLEL_DOWNLOADS: Int = 2

public enum class DownloadEvent { FAIL, PAUSE, RESUME, FILE_MISSING, RELAUNCH }

/** The next status, or null when [event] does not apply to [status]. [attempts] = failed attempts including this one (FAIL only); [error] = the row's error (RESUME refuses a FAILED row whose error [isLasting]). */
public fun nextStatus(status: DownloadStatus, event: DownloadEvent, attempts: Int = 0, error: String? = null): DownloadStatus? = when (event) {
    DownloadEvent.FAIL ->
        if (status != DownloadStatus.RUNNING) {
            null
        } else if (attempts <= MAX_RETRIES) {
            DownloadStatus.QUEUED
        } else {
            DownloadStatus.FAILED
        }

    DownloadEvent.PAUSE ->
        if (status == DownloadStatus.QUEUED || status == DownloadStatus.RUNNING) DownloadStatus.PAUSED else null

    DownloadEvent.RESUME ->
        if (status == DownloadStatus.FAILED && isLasting(error)) {
            null
        } else if (status == DownloadStatus.PAUSED || status == DownloadStatus.FAILED || status == DownloadStatus.MISSING) {
            DownloadStatus.QUEUED
        } else {
            null
        }

    DownloadEvent.FILE_MISSING -> if (status == DownloadStatus.DONE) DownloadStatus.MISSING else null

    DownloadEvent.RELAUNCH -> if (status == DownloadStatus.RUNNING) DownloadStatus.QUEUED else null
}

/** Wait before retry [attempts] (1-based): 30 s, 60 s, 120 s. */
public fun retryDelayMillis(attempts: Int): Long = 30_000L shl (attempts - 1).coerceAtLeast(0)

public const val ARCHIVE_AFTER_MILLIS: Long = 30_000
private const val MAX_STEP_MILLIS = 5_000L

/**
 * Accumulates playing time for one item (paused time and seeks do not count) and fires once,
 * the first time it reaches [thresholdMillis] (grill §4). Feed it every engine state with the wall clock.
 */
public class ArchiveTrigger(private val thresholdMillis: Long = ARCHIVE_AFTER_MILLIS) {
    public var accumulatedMillis: Long = 0
        private set
    private var wasPlaying = false
    private var lastAt = 0L
    private var fired = false

    /** True exactly once. Time between two consecutive playing states counts, capped at 5 s per step (engines tick every 250 ms; a longer gap is a stall or a suspended process). */
    public fun onState(playing: Boolean, nowMillis: Long): Boolean {
        if (wasPlaying && playing) accumulatedMillis += (nowMillis - lastAt).coerceIn(0, MAX_STEP_MILLIS)
        wasPlaying = playing
        lastAt = nowMillis
        if (!fired && accumulatedMillis >= thresholdMillis) {
            fired = true
            return true
        }
        return false
    }

    /** Next item: zero and re-arm. */
    public fun reset() {
        accumulatedMillis = 0
        wasPlaying = false
        lastAt = 0
        fired = false
    }
}

/** Archive files that count against the cap: ARCHIVE, not pinned, DONE. Manual and pinned files never count and are never evicted. */
public fun isEvictable(e: DownloadEntry): Boolean = e.kind == DownloadKind.ARCHIVE && !e.pinned && e.status == DownloadStatus.DONE
public fun archiveUsedBytes(entries: List<DownloadEntry>): Long = entries.filter(::isEvictable).sumOf { it.sizeBytes }

/** What these downloads take on this device: the finished files, and what has arrived of the others. */
public fun usedBytes(entries: List<DownloadEntry>): Long = entries.sumOf { e ->
    when (e.status) {
        DownloadStatus.DONE -> e.sizeBytes
        DownloadStatus.MISSING -> 0L
        else -> e.downloadedBytes
    }
}

public enum class DownloadAction { PAUSE, RESUME, RETRY, DOWNLOAD_AGAIN, CANCEL, DELETE, PIN, UNPIN, SUBTITLES }

/** [primary]: the row's main button, or null; [menu]: the rest, in display order. */
public data class RowActions(val primary: DownloadAction?, val menu: List<DownloadAction>)

/** A finished video or audio file, which its source can give more subtitles for. */
private val DownloadEntry.takesSubtitles: Boolean
    get() = status == DownloadStatus.DONE && !type.paged && type != ContentType.BOOK && !type.downloadsChapters && !isBuiltInSource(source)

public fun rowActions(e: DownloadEntry): RowActions {
    val primary = when {
        e.status == DownloadStatus.RUNNING || e.status == DownloadStatus.QUEUED -> DownloadAction.PAUSE
        e.status == DownloadStatus.PAUSED -> DownloadAction.RESUME
        e.status == DownloadStatus.FAILED && nextStatus(e.status, DownloadEvent.RESUME, error = e.error) != null -> DownloadAction.RETRY
        e.status == DownloadStatus.MISSING -> DownloadAction.DOWNLOAD_AGAIN
        else -> null
    }
    val menu = listOfNotNull(
        DownloadAction.CANCEL.takeIf { e.status != DownloadStatus.DONE && e.status != DownloadStatus.MISSING },
        DownloadAction.SUBTITLES.takeIf { e.takesSubtitles },
        DownloadAction.DELETE.takeIf { e.status == DownloadStatus.DONE || e.status == DownloadStatus.FAILED || e.status == DownloadStatus.MISSING },
        if (e.pinned) DownloadAction.UNPIN else DownloadAction.PIN,
    )
    return RowActions(primary, menu)
}

/**
 * Which archive files to delete so used + [incomingBytes] <= [capBytes], oldest first. [skip] (a download key) counts as used but is never picked.
 * Age = lastWatched[key] (history's lastWatchedAtMillis); never-watched items use completedAtMillis ?: createdAtMillis.
 */
public fun evictionPlan(entries: List<DownloadEntry>, lastWatched: Map<String, Long>, capBytes: Long, incomingBytes: Long = 0, skip: String? = null): List<DownloadEntry> {
    var over = archiveUsedBytes(entries) + incomingBytes - capBytes
    if (over <= 0) return emptyList()
    val plan = ArrayList<DownloadEntry>()
    for (e in entries.filter { isEvictable(it) && it.key != skip }.sortedBy { lastWatched[it.key] ?: it.completedAtMillis ?: it.createdAtMillis }) {
        if (over <= 0) break
        plan += e
        over -= e.sizeBytes
    }
    return plan
}

/**
 * Feed items to archive for "always archive" subscriptions: published after the flag was set (nothing retroactive),
 * not live, not in [existing] (download keys of current and removed downloads). Items without a publish date are skipped.
 */
public fun alwaysArchiveCandidates(subs: List<Subscription>, items: List<FeedItem>, existing: Set<String>): List<FeedItem> {
    val since = subs.mapNotNull { s -> s.alwaysArchiveSinceMillis?.let { (s.source to s.creatorId) to it } }.toMap()
    return items.filter {
        val at = it.publishedAtMillis
        val s = since[it.source to it.creatorId]
        s != null && at != null && at > s && it.type != ContentType.LIVE && downloadKey(it.source, it.itemId) !in existing
    }
}
