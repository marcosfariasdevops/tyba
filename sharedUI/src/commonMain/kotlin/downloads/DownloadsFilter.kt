package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SeriesDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.usedBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.isSeriesMedia
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.familyFacet

/** What the Status filter of Downloads tells apart: on its way, on this device, or failed, with a file that went missing. */
internal enum class DownloadState { ACTIVE, DONE, FAILED }

/** The orders of Downloads; none of them moves the queue. [RECENT] puts what is still on its way first. */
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

/** One row of Downloads: the downloads of a series, or an item on its own. */
@Immutable
internal sealed interface ShownDownload {
    val key: String
    val title: String
    val active: Boolean

    /** What it takes on this device, with what has arrived of a download on its way. */
    val bytes: Long
    val createdAtMillis: Long

    data class Series(val series: SeriesDownloads) : ShownDownload {
        override val key: String get() = series.key
        override val title: String get() = series.title
        override val active: Boolean get() = series.active > 0
        override val bytes: Long get() = usedBytes(series.rows)
        override val createdAtMillis: Long get() = series.rows.maxOf { it.createdAtMillis }
    }

    data class Item(val entry: DownloadEntry) : ShownDownload {
        override val key: String get() = "item/${entry.source}/${entry.itemId}"
        override val title: String get() = entry.title
        override val active: Boolean get() = entry.inProgress
        override val bytes: Long get() = usedBytes(listOf(entry))
        override val createdAtMillis: Long get() = entry.createdAtMillis
    }
}

/** What Downloads shows, in order: the [series], each whole, and the [items] that are in none. */
@Immutable
internal data class ShownDownloads(val rows: List<ShownDownload> = emptyList()) {
    val series: List<SeriesDownloads> get() = rows.mapNotNull { (it as? ShownDownload.Series)?.series }
    val items: List<DownloadEntry> get() = rows.mapNotNull { (it as? ShownDownload.Item)?.entry }
}

/**
 * What the filters leave ([rows]) and the words of [query] find, in the order of [sort]. A series of [series] shows while any of its rows does, and always with
 * all of them, so that what its page does to all of its entries never leaves out the ones a filter hides.
 */
internal fun shownDownloads(rows: List<DownloadEntry>, series: List<SeriesDownloads>, query: String, sort: DownloadSort): ShownDownloads {
    val search = TextSearch(query)
    val found = rows.filter { search.matches(it.title, it.entry?.seriesTitle, it.creatorName) }
    val kept = found.toSet()
    val grouped = series.flatMapTo(HashSet()) { it.rows }
    val shown = series.filter { s -> s.rows.any { it in kept } }.map { ShownDownload.Series(it) } + found.filter { it !in grouped }.map { ShownDownload.Item(it) }
    return ShownDownloads(
        when (sort) {
            DownloadSort.RECENT -> shown.sortedWith(compareByDescending<ShownDownload> { it.active }.thenByDescending { it.createdAtMillis })
            DownloadSort.TITLE -> shown.sortedBy { it.title.lowercase() }
            DownloadSort.SIZE -> shown.sortedByDescending { it.bytes }
        },
    )
}
