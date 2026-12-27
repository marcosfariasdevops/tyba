package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.FORBIDDEN_ERROR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.NOBODY_ERROR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SeriesDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.UNAVAILABLE_ERROR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.chapterRanges
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.rowActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.downloadsChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentAccess
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.localized
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_audio
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_chapters_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_chapters_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_read_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_read_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_seen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_seen_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_seen_chapters_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_seen_chapters_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_seen_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_seen_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_seen_tracks
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_seen_tracks_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_seen_tracks_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_downloading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_forbidden
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_missing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_on_device
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_pages_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_pages_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_paused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_pinned
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_queued
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_series_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_series_left
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_status_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_nobody
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_off
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.downloads_section_archive
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_unavailable
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_wait_route
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_wait_tunnel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_wait_wifi
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A size in the unit people read it in: "640 MB", "8.4 GB", "41 GB". */
internal fun bytes(b: Long): String = when {
    b >= 10_000_000_000L -> localized("%.0f GB", b / 1e9)
    b >= 1_000_000_000L -> localized("%.1f GB", b / 1e9)
    else -> localized("%.0f MB", b / 1e6)
}

/** A chapter download's progress by pages; null while the page count is unknown. */
internal fun pagesFraction(done: Int, count: Int?): Float? = count?.takeIf { it > 0 }?.let { (done.toFloat() / it).coerceIn(0f, 1f) }

/** The one button of a chapter row: cancel what is on its way, retry what failed, delete what is done; a chapter the source cannot give is cancelled away. */
internal fun chapterAction(e: DownloadEntry): DownloadAction = when {
    e.inProgress -> DownloadAction.CANCEL
    e.status == DownloadStatus.DONE -> DownloadAction.DELETE
    else -> rowActions(e).primary ?: DownloadAction.CANCEL
}

/** What can be done to all of [rows] at once: Pause all while one runs or waits, else Resume all while one is paused or can be retried; null when nothing is left to do. */
internal fun bulkAction(rows: List<DownloadEntry>): DownloadAction? = when {
    rows.any { it.running } -> DownloadAction.PAUSE
    rows.any { rowActions(it).primary.let { a -> a == DownloadAction.RESUME || a == DownloadAction.RETRY || a == DownloadAction.DOWNLOAD_AGAIN } } -> DownloadAction.RESUME
    else -> null
}

/** Running or waiting its turn, which is what a pause stops. */
internal val DownloadEntry.running: Boolean get() = status == DownloadStatus.RUNNING || status == DownloadStatus.QUEUED

/** The parts of [seriesSummary] in words: "14 of 24 chapters", "10 left", "1 failed". */
internal class SeriesWords(val entries: String, val left: String, val failed: String)

/** "14 of 24 chapters · 589 MB · 10 left · 1 failed": the size only once something is done, the counts only when not zero. */
internal fun seriesSummary(s: SeriesDownloads, words: SeriesWords): String = listOfNotNull(
    words.entries,
    bytes(s.bytes).takeIf { s.bytes > 0 },
    words.left.takeIf { s.active > 0 },
    words.failed.takeIf { s.failed > 0 },
).joinToString(" · ")

/** The number column of a chapter row, "10.5" or "3"; empty for a row with no entry. */
internal fun chapterNumber(e: DownloadEntry): String = e.entry?.number?.let { chapterRanges(listOf(it)) }.orEmpty()

@Composable
internal fun seriesWords(s: SeriesDownloads) = SeriesWords(
    seriesCount(s),
    pluralStringResource(Res.plurals.downloads_series_left, s.active, s.active),
    pluralStringResource(Res.plurals.downloads_series_failed, s.failed, s.failed),
)

/** "3 of 8 episodes" while some are not there yet, else "8 episodes", in the series' own term. */
@Composable
private fun seriesCount(s: SeriesDownloads): String {
    val all = entryCountText(Terms.of(s.type).entry, s.rows.size)
    return if (s.done == s.rows.size) all else stringResource(Res.string.downloads_progress, "${s.done}", all)
}

/** What deleting the entries read, watched or heard to their end is called, in the word the rows count them by. */
internal enum class DeleteFinished(val label: StringResource, val title: PluralStringResource, val none: StringResource) {
    READ(Res.string.downloads_delete_read, Res.plurals.downloads_delete_read_title, Res.string.downloads_delete_read_none),
    EPISODES(Res.string.downloads_delete_seen, Res.plurals.downloads_delete_seen_title, Res.string.downloads_delete_seen_none),
    CHAPTERS(Res.string.downloads_delete_seen_chapters, Res.plurals.downloads_delete_seen_chapters_title, Res.string.downloads_delete_seen_chapters_none),
    TRACKS(Res.string.downloads_delete_seen_tracks, Res.plurals.downloads_delete_seen_tracks_title, Res.string.downloads_delete_seen_tracks_none),
    ;

    companion object {
        fun of(type: ContentType): DeleteFinished = when {
            type.readable -> READ
            Terms.of(type).entry == EntryTerm.TRACK -> TRACKS
            Terms.of(type).entry == EntryTerm.CHAPTER -> CHAPTERS
            else -> EPISODES
        }
    }
}

/** What a row of Downloads says of its downloads as a whole. */
internal enum class RowState(val label: StringResource) {
    DOWNLOADING(Res.string.downloads_downloading),
    QUEUED(Res.string.downloads_queued),
    PAUSED(Res.string.downloads_paused),
    FAILED(Res.string.downloads_status_failed),
    MISSING(Res.string.downloads_missing),
    DONE(Res.string.downloads_on_device),
    ;

    val problem: Boolean get() = this == FAILED || this == MISSING
}

private val stateOf = mapOf(
    DownloadStatus.RUNNING to RowState.DOWNLOADING,
    DownloadStatus.QUEUED to RowState.QUEUED,
    DownloadStatus.PAUSED to RowState.PAUSED,
    DownloadStatus.FAILED to RowState.FAILED,
    DownloadStatus.MISSING to RowState.MISSING,
    DownloadStatus.DONE to RowState.DONE,
)

/** What keeps the torrents of queued rows from starting, in words. Its [error] stands on those rows, only shown and never stored. */
internal enum class TorrentHold(val text: StringResource) {
    NO_ENGINE(CoreRes.string.torrents_unavailable),
    OFF(Res.string.torrents_off),
    WIFI(CoreRes.string.torrents_wait_wifi),
    ROUTE(CoreRes.string.torrents_wait_route),
    TUNNEL(CoreRes.string.torrents_wait_tunnel),
    ;

    val error: String = "torrent hold: $name"
}

/** The hold of torrents that are [on] or not, over what the network lets them do; null when they can start. */
internal fun torrentHold(available: Boolean, on: Boolean, access: TorrentAccess): TorrentHold? = when {
    !available -> TorrentHold.NO_ENGINE
    !on -> TorrentHold.OFF
    access == TorrentAccess.NEEDS_WIFI -> TorrentHold.WIFI
    access == TorrentAccess.NEEDS_ROUTE -> TorrentHold.ROUTE
    access == TorrentAccess.ROUTE_DOWN -> TorrentHold.TUNNEL
    else -> null
}

private val DownloadEntry.torrentHold: TorrentHold? get() = TorrentHold.entries.firstOrNull { it.error == error }

/** The state of [rows] together: what is still going on speaks for them before what failed, and that before what is done. */
internal fun rowState(rows: List<DownloadEntry>): RowState = rows.minOf { stateOf.getValue(it.status) }

/** How much of this download has arrived, 0..1; null while its size is unknown. */
internal val DownloadEntry.fraction: Float?
    // why: a chapter counts its pages and an audiobook its chapters (docs/library.md); anything else, and either as one file, its bytes
    get() = if ((type.readable || type.downloadsChapters) && pageCount != null) pagesFraction(pagesDone, pageCount) else totalBytes?.takeIf { it > 0 }?.let { (downloadedBytes.toFloat() / it).coerceIn(0f, 1f) }

/** How much of this series has arrived, 0..1, with the part of each entry on its way; null once none is. */
internal val SeriesDownloads.arrived: Float? get() = if (active == 0) {
    null
} else {
    rows.sumOf {
        (
            if (it.status == DownloadStatus.DONE) {
                1f
            } else if (it.inProgress) {
                it.fraction ?: 0f
            } else {
                0f
            }
            ).toDouble()
    }.toFloat() / rows.size
}

/** The line under a row's title: what is wrong, which the row marks, before the rest of its [facts]. */
internal class RowMeta(val problem: String?, facts: List<String?>) {
    val facts: String = facts.filterNotNull().joinToString(" · ")
}

/** "1 failed · Season 2 · 3 of 8 episodes · 2.1 GB" for a series' row; a row with no state label of its own ([labelled]) says first that it waits. */
@Composable
internal fun seriesMeta(s: SeriesDownloads, state: RowState, labelled: Boolean): RowMeta {
    val section = s.rows.map { it.entry?.section }.distinct().singleOrNull()
    val problem = when {
        s.rows.any { it.status == DownloadStatus.FAILED } -> pluralStringResource(Res.plurals.downloads_series_failed, s.failed, s.failed)
        s.failed > 0 && !(labelled && state == RowState.MISSING) -> stringResource(RowState.MISSING.label)
        else -> null
    }
    return RowMeta(problem, listOf(waiting(s.rows.firstOrNull { it.torrentHold != null } ?: s.rows.first(), state, labelled), section?.let { sectionName(Terms.of(s.type).section, it) }, seriesCount(s), bytes(s.bytes).takeIf { s.bytes > 0 }))
}

/**
 * "1080p · 640 MB · Mountain Daily" for one download: what it is, how much of it is there and [who] it is from, or why it failed. A row with no state label
 * of its own ([labelled]) says here that it waits, failed or lost its file.
 */
@Composable
internal fun itemMeta(e: DownloadEntry, who: String?, labelled: Boolean): RowMeta {
    val state = rowState(listOf(e))
    val problem = when {
        state == RowState.FAILED -> if (labelled && e.error != UNAVAILABLE_ERROR && e.error != FORBIDDEN_ERROR && e.error != NOBODY_ERROR && !e.error.isNullOrBlank()) e.error else downloadStatus(e)
        state == RowState.MISSING && !labelled -> stringResource(state.label)
        else -> null
    }
    val kind = when {
        e.audioOnly -> stringResource(Res.string.downloads_audio)
        e.type.readable -> stringResource(typeLabel(e.type))
        else -> e.height?.let { "${it}p" }
    }
    val facts = listOf(
        waiting(e, state, labelled),
        kind,
        if (state == RowState.DOWNLOADING || state == RowState.PAUSED) {
            arrivedText(e)
        } else if (state == RowState.DONE) {
            downloadStatus(e)
        } else {
            null
        },
        stringResource(CoreRes.string.downloads_section_archive).takeIf { e.kind == DownloadKind.ARCHIVE },
        stringResource(Res.string.downloads_pinned).takeIf { e.pinned },
        who,
    )
    return RowMeta(problem, facts)
}

@Composable
private fun waiting(e: DownloadEntry, state: RowState, labelled: Boolean): String? {
    val hold = e.torrentHold
    return when {
        state == RowState.QUEUED && hold != null -> stringResource(hold.text)
        !labelled && (state == RowState.QUEUED || state == RowState.PAUSED) -> stringResource(state.label)
        else -> null
    }
}

/** A download's state in words, the same on a video card and on a chapter row. */
@Composable
internal fun downloadStatus(e: DownloadEntry): String {
    val count = e.pageCount ?: e.pagesDone
    return when (e.status) {
        DownloadStatus.QUEUED -> stringResource(e.torrentHold?.text ?: Res.string.downloads_queued)

        DownloadStatus.RUNNING -> arrivedText(e)

        DownloadStatus.PAUSED -> stringResource(Res.string.downloads_paused)

        DownloadStatus.FAILED ->
            when (e.error) {
                UNAVAILABLE_ERROR -> stringResource(Res.string.downloads_unavailable)
                FORBIDDEN_ERROR -> stringResource(Res.string.downloads_forbidden)
                NOBODY_ERROR -> stringResource(Res.string.torrents_nobody)
                else -> stringResource(CoreRes.string.common_failed, e.error.orEmpty())
            }

        DownloadStatus.MISSING -> stringResource(Res.string.downloads_missing)

        DownloadStatus.DONE -> when {
            count == 0 -> bytes(e.sizeBytes)
            e.type.readable -> pluralStringResource(Res.plurals.downloads_pages_done, count, count, bytes(e.sizeBytes))
            e.type.downloadsChapters -> pluralStringResource(Res.plurals.downloads_chapters_done, count, count, bytes(e.sizeBytes))
            else -> bytes(e.sizeBytes)
        }
    }
}

/** What has arrived of a download, in words: "210 MB of 640 MB", "p. 9/24"; only the bytes while its size is unknown. */
@Composable
private fun arrivedText(e: DownloadEntry): String {
    val count = e.pageCount
    val total = e.totalBytes?.takeIf { it > 0 }
    return when {
        e.type.readable && count != null -> stringResource(Res.string.downloads_pages_progress, e.pagesDone, count)
        e.type.downloadsChapters && count != null -> stringResource(Res.string.downloads_chapters_progress, e.pagesDone, count)
        total != null -> stringResource(Res.string.downloads_progress, bytes(e.downloadedBytes), bytes(total))
        else -> bytes(e.downloadedBytes)
    }
}
