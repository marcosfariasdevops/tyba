package io.gitlab.marcosfariasdev.tyba.core.download

import io.gitlab.marcosfariasdev.tyba.core.library.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadKind
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.core.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

public const val MAX_RETRIES: Int = 3
public const val MAX_PARALLEL_DOWNLOADS: Int = 2

public enum class DownloadEvent { START, SUCCEED, FAIL, PAUSE, RESUME, FILE_MISSING, RELAUNCH }

/** The next status, or null when [event] does not apply to [status]. [attempts] = failed attempts including this one (FAIL only). */
public fun nextStatus(status: DownloadStatus, event: DownloadEvent, attempts: Int = 0): DownloadStatus? = when (event) {
    DownloadEvent.START -> if (status == DownloadStatus.QUEUED) DownloadStatus.RUNNING else null
    DownloadEvent.SUCCEED -> if (status == DownloadStatus.RUNNING) DownloadStatus.DONE else null
    DownloadEvent.FAIL ->
        if (status != DownloadStatus.RUNNING) null else if (attempts <= MAX_RETRIES) DownloadStatus.QUEUED else DownloadStatus.FAILED
    DownloadEvent.PAUSE ->
        if (status == DownloadStatus.QUEUED || status == DownloadStatus.RUNNING) DownloadStatus.PAUSED else null
    DownloadEvent.RESUME ->
        if (status == DownloadStatus.PAUSED || status == DownloadStatus.FAILED || status == DownloadStatus.MISSING) DownloadStatus.QUEUED else null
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

/**
 * Which archive files to delete so used + [incomingBytes] <= [capBytes], oldest first.
 * Age = lastWatched[key] (history's lastWatchedAtMillis); never-watched items use completedAtMillis ?: createdAtMillis.
 */
public fun evictionPlan(entries: List<DownloadEntry>, lastWatched: Map<String, Long>, capBytes: Long, incomingBytes: Long = 0): List<DownloadEntry> {
    var over = archiveUsedBytes(entries) + incomingBytes - capBytes
    if (over <= 0) return emptyList()
    val plan = ArrayList<DownloadEntry>()
    for (e in entries.filter(::isEvictable).sortedBy { lastWatched[it.key] ?: it.completedAtMillis ?: it.createdAtMillis }) {
        if (over <= 0) break
        plan += e
        over -= e.sizeBytes
    }
    return plan
}

/**
 * Feed items to archive for "always archive" subscriptions: published after the flag was set (nothing retroactive),
 * not live, not already in [existing] (download keys). Items without a publish date are skipped.
 */
public fun alwaysArchiveCandidates(subs: List<Subscription>, items: List<FeedItem>, existing: Set<String>): List<FeedItem> {
    val since = subs.mapNotNull { s -> s.alwaysArchiveSinceMillis?.let { (s.source to s.creatorId) to it } }.toMap()
    return items.filter {
        val at = it.publishedAtMillis
        val s = since[it.source to it.creatorId]
        s != null && at != null && at > s && it.type != ContentType.LIVE && downloadKey(it.source, it.itemId) !in existing
    }
}
