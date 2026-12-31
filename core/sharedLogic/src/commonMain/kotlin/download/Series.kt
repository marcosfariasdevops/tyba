package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable

/** Which chapters of a series to pick for download. */
public enum class ChapterSet { UNREAD, READ, ALL }

/** One chapter of a series, in reading order. read = its history row is finished; downloaded = a downloads row exists for it. */
public data class SeriesChapter(val item: PlayItem, val read: Boolean, val downloaded: Boolean)

/** Drops downloaded ones, keeps those matching [set] (UNREAD = !read, READ = read, ALL), in the given order, then the first [limit] (all when null). */
public fun pickChapters(chapters: List<SeriesChapter>, set: ChapterSet, limit: Int?): List<SeriesChapter> {
    val picked = chapters.filter {
        !it.downloaded && when (set) {
            ChapterSet.UNREAD -> !it.read
            ChapterSet.READ -> it.read
            ChapterSet.ALL -> true
        }
    }
    return if (limit == null) picked else picked.take(limit)
}

private fun Double.isWhole(): Boolean = this == kotlin.math.floor(this) && !isInfinite()

private fun formatNumber(n: Double): String = if (n.isWhole()) n.toLong().toString() else n.toString()

/** [1,2,3,5,7,8] -> "1–3, 5, 7–8" (en dash U+2013, ", "). Sorted and de-duplicated first. Whole numbers print without ".0"; a fractional number prints as e.g. "10.5" and never joins a run. Empty -> "". */
public fun chapterRanges(numbers: List<Double>): String {
    val sorted = numbers.distinct().sorted()
    val parts = mutableListOf<String>()
    var i = 0
    while (i < sorted.size) {
        val start = sorted[i]
        var end = start
        if (start.isWhole()) {
            while (i + 1 < sorted.size && sorted[i + 1].isWhole() && sorted[i + 1] == end + 1) {
                end = sorted[i + 1]
                i++
            }
        }
        parts += if (end == start) formatNumber(start) else "${formatNumber(start)}–${formatNumber(end)}"
        i++
    }
    return parts.joinToString(", ")
}

/** The downloads of one series that are read, or those that play, in reading order: chapters or episodes, never both. */
public data class SeriesDownloads(val source: String, val seriesId: String, val title: String, val cover: String?, val rows: List<DownloadEntry>) {
    /** What tells it from every other group of [seriesDownloads]: "source/seriesId", with "play:" before it for the entries that play. */
    val key: String get() = (if (type.readable) "" else "play:") + "$source/$seriesId"
    val type: ContentType get() = rows.first().type
    val done: Int get() = rows.count { it.status == DownloadStatus.DONE }
    val active: Int get() = rows.count { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PAUSED }
    val failed: Int get() = rows.count { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.MISSING }
    val bytes: Long get() = rows.filter { it.status == DownloadStatus.DONE }.sumOf { it.sizeBytes }
    val fraction: Float? get() = if (active > 0) done.toFloat() / rows.size else null
}

private val readingOrder: Comparator<DownloadEntry> =
    compareBy<DownloadEntry, Int?>(nullsFirst()) { it.entry?.section }
        .thenBy(nullsLast()) { it.entry?.number }
        .thenBy { it.createdAtMillis }

/**
 * Groups [rows] by source + entry.seriesId, what is read apart from what plays (a series can hold both, and a group has one word and one button for all of its rows); title = entry.seriesTitle, cover = first row's thumbnail (after sorting). A readable row (comics and books) is always in a group, its own (seriesId = itemId, title = row title) when it has no entry; a row that plays is in one only beside another that plays of its series, or while its series is [open] (a [SeriesDownloads.key]), else it is left out. Rows in reading order: entry.section (nulls first), entry.number (nulls last), createdAtMillis. Groups with active > 0 first, then by newest createdAtMillis, newest first.
 */
public fun seriesDownloads(rows: List<DownloadEntry>, open: String? = null): List<SeriesDownloads> = rows.filter { it.type.readable || it.entry != null }
    .groupBy { Triple(it.source, it.entry?.seriesId ?: it.itemId, it.type.readable) }
    .map { (key, group) ->
        val sorted = group.sortedWith(readingOrder)
        SeriesDownloads(key.first, key.second, sorted.first().entry?.seriesTitle ?: sorted.first().title, sorted.first().thumbnail, sorted)
    }
    .filter { it.rows.size > 1 || it.type.readable || it.key == open }
    .sortedWith(
        compareByDescending<SeriesDownloads> { it.active > 0 }.thenByDescending { s -> s.rows.maxOf { it.createdAtMillis } },
    )
