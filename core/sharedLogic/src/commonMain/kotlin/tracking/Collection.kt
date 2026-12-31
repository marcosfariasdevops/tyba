package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.LastOpened
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import kotlinx.datetime.LocalDate

/** How the collection orders its works. */
public enum class TrackSort { UPDATED, TITLE, SCORE, ADDED }

// why: a saved work is a whole series, so its videos and lives are the Series family; only a film is a single video

/** The media family of a saved work, named as the Feed names it, films aside. */
public val TrackedWork.family: FeedKind get() = if (isFilm) FeedKind.FILMS else type.feedKind(series = true)

/** These works in the order of [sort]; [TrackSort.UPDATED] keeps the order they come in, and works that tie keep it too. */
public fun List<TrackedWork>.inOrder(sort: TrackSort): List<TrackedWork> = when (sort) {
    TrackSort.UPDATED -> this
    TrackSort.TITLE -> sortedBy { it.title.lowercase() }
    TrackSort.SCORE -> sortedByDescending { it.score ?: -1 }
    TrackSort.ADDED -> sortedByDescending { it.addedAtMillis }
}

/**
 * The collection (docs/library.md): the saved [works], each once under its home source (ADR 0030), last updated first, with the entry count their source lists now, the largest where a work has several (none where the work may be longer), the age [ratings] known of
 * them by source and work id, what to continue, the last opened first, and in [reading] the entry opened last of each work started and not completed, by source
 * and work id. [bySeries] has the work of every source and work id it goes by, its joined sources included, and [sources] how many each work has, by its home, where there are several.
 * [genres] are the ones the source lists for a work, else its tags there, for each work with some, and [today] is the day the works were read on.
 * [films] is what the gate goes by for each film; one with nothing in it is not known, and counts as the strictest. The content gate is for the screen to apply.
 */
public data class SavedWorks(
    val works: List<TrackedWork>,
    val ratings: Map<SubKey, ContentRating>,
    val continuing: List<ContinueItem>,
    val reading: Map<SubKey, HistoryEntry>,
    val bySeries: Map<SubKey, TrackedWork>,
    val genres: Map<SubKey, List<String>>,
    val today: LocalDate,
    val sources: Map<SubKey, Int> = emptyMap(),
    val films: Map<SubKey, FilmFacts> = emptyMap(),
)

/** Something to carry on with: the history entry opened [last], of a saved [work], or of none (null) for music, a podcast or an audiobook heard part way. */
public data class ContinueItem(val last: HistoryEntry, val work: TrackedWork? = null)

/**
 * What to continue, the last opened first: the saved [works] in progress or again, with an entry in history ([opened]), and the items of [listening]
 * that have a place to resume. The rows of history of the [films] saved stand for their works. A work read or watched to its last known entry has nothing left, unless it is being repeated.
 */
internal fun continueItems(works: List<TrackedWork>, opened: List<LastOpened>, listening: List<HistoryEntry>, films: List<HistoryEntry> = emptyList()): List<ContinueItem> {
    val byWork = works.filter { it.status == TrackStatus.CURRENT || it.status == TrackStatus.REPEATING }.associateBy { it.source to it.seriesId }
    val saved = opened.mapNotNull { o ->
        val work = byWork[o.workSource to o.workSeriesId] ?: return@mapNotNull null
        val total = work.total
        val caughtUp = work.status == TrackStatus.CURRENT && o.entry.finished && total != null && work.progress >= total
        if (caughtUp) null else ContinueItem(o.entry, work)
    } + films.mapNotNull { film -> byWork[film.source to filmId(film.itemId)]?.takeIf { film.resumes }?.let { ContinueItem(film, it) } }
    // why: an item's copies on other sources get its place when it is written (docs/library.md), so rows of one time and place are one item
    val items = listening.filter { it.resumes }.distinctBy { Triple(it.type, it.lastWatchedAtMillis, it.positionMillis) }.map { ContinueItem(it) }
    return (saved + items).sortedByDescending { it.last.lastWatchedAtMillis }
}

/** Playing this again goes on from where it stopped, by the rule of [Progress.resumeMillis], or from a later part. */
internal val HistoryEntry.resumes: Boolean get() = !finished && (progress.resumeMillis > 0 || pastFirstPart)

private val HistoryEntry.pastFirstPart: Boolean get() {
    val part = partIndex ?: 1
    return part > 1 || (part < (partCount ?: 1) && Progress.reached(type, positionMillis, durationMillis))
}
