package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SeriesDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.isSeriesMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.familyFacet

/** What the Status filter of Downloads tells apart: on its way, on this device, or failed, with a file that went missing. */
internal enum class DownloadState { ACTIVE, DONE, FAILED }

/** The orders of Downloads, for its shelf and for each of its sections; none of them moves the queue. */
internal enum class DownloadSort { RECENT, TITLE, SIZE }

/** Queued, running or paused: still on its way. */
internal val DownloadEntry.inProgress: Boolean
    get() = status == DownloadStatus.QUEUED || status == DownloadStatus.RUNNING || status == DownloadStatus.PAUSED

/** The value the Status filter knows this download by. */
internal val DownloadEntry.state: DownloadState
    get() = when {
        inProgress -> DownloadState.ACTIVE
        status == DownloadStatus.DONE -> DownloadState.DONE
        else -> DownloadState.FAILED
    }

/** The values the filters of Downloads know this download by. */
internal fun DownloadEntry.facets(): List<FacetValue> = listOf(
    familyFacet(type.feedKind(isSeriesMedia(follow = null))),
    FacetValue(FacetKind.SOURCE, source),
    FacetValue(FacetKind.STATUS, state.name),
)

/** What Downloads shows of its rows: the [series] of its shelf, each whole, and the [videos], the rows that play. */
@Immutable
internal data class ShownDownloads(val series: List<SeriesDownloads> = emptyList(), val videos: List<DownloadEntry> = emptyList())

/**
 * What the filters leave ([rows]) and the words of [query] find, in the order of [sort]. A series of [series] shows while any of its rows does, and always with
 * all of them, so that what its page does to all of its chapters never leaves out the ones a filter hides.
 */
internal fun shownDownloads(rows: List<DownloadEntry>, series: List<SeriesDownloads>, query: String, sort: DownloadSort): ShownDownloads {
    val search = TextSearch(query)
    val found = rows.filter { search.matches(it.title, it.entry?.seriesTitle, it.creatorName) }
    val kept = found.toSet()
    val shelf = series.filter { s -> s.rows.any { it in kept } }
    val videos = found.filter { !it.type.readable }
    return when (sort) {
        DownloadSort.RECENT -> ShownDownloads(shelf, videos)
        DownloadSort.TITLE -> ShownDownloads(shelf.sortedBy { it.title.lowercase() }, videos.sortedBy { it.title.lowercase() })
        DownloadSort.SIZE -> ShownDownloads(shelf.sortedByDescending { it.bytes }, videos.sortedByDescending { maxOf(it.sizeBytes, it.downloadedBytes) })
    }
}
