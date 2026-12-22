package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.LastOpened
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress

/** How the collection orders its works. */
public enum class TrackSort { UPDATED, TITLE, SCORE, ADDED }

/** What narrows the collection (docs/library.md): a list, a tag, a media family and words to find; null or blank leaves that part open. */
public data class CollectionFilter(val status: TrackStatus? = null, val tag: String? = null, val family: FeedKind? = null, val query: String = "")

// why: a saved work is a whole series, so its videos and lives are the Series family, never single videos

/** The media family of a saved work, named as the Feed names it. */
public val TrackedWork.family: FeedKind get() = type.feedKind(series = true)

/** The works that fit every part of [by], in the order of [sort]; [TrackSort.UPDATED] keeps the order they come in. */
public fun List<TrackedWork>.collection(by: CollectionFilter, sort: TrackSort): List<TrackedWork> {
    val words = by.query.split(' ').filter { it.isNotBlank() }
    val found = filter { w ->
        (by.status == null || w.status == by.status) &&
            (by.tag == null || by.tag in w.tagList) &&
            (by.family == null || w.family == by.family) &&
            words.all { word -> w.title.contains(word, ignoreCase = true) || w.tagList.any { it.contains(word, ignoreCase = true) } }
    }
    return when (sort) {
        TrackSort.UPDATED -> found
        TrackSort.TITLE -> found.sortedBy { it.title.lowercase() }
        TrackSort.SCORE -> found.sortedByDescending { it.score ?: -1 }
        TrackSort.ADDED -> found.sortedByDescending { it.addedAtMillis }
    }
}

/**
 * The collection (docs/library.md): the saved [works], last updated first, with the entry count their source lists now, the age [ratings] known of
 * them by source and work id, and what to continue, the last opened first. The content gate is for the screen to apply.
 */
public data class SavedWorks(val works: List<TrackedWork>, val ratings: Map<SubKey, ContentRating>, val continuing: List<ContinueItem>)

/** Something to carry on with: the history entry opened [last], of a saved [work], or of none (null) for music, a podcast or an audiobook heard part way. */
public data class ContinueItem(val last: HistoryEntry, val work: TrackedWork? = null)

/**
 * What to continue, the last opened first: the saved [works] in progress or again, with an entry in history ([opened]), and the items of [listening]
 * that have a place to resume. A work read or watched to its last known entry has nothing left, unless it is being repeated.
 */
internal fun continueItems(works: List<TrackedWork>, opened: List<LastOpened>, listening: List<HistoryEntry>): List<ContinueItem> {
    val byWork = works.filter { it.status == TrackStatus.CURRENT || it.status == TrackStatus.REPEATING }.associateBy { it.source to it.seriesId }
    val saved = opened.mapNotNull { o ->
        val work = byWork[o.entry.source to o.entry.entry?.seriesId] ?: return@mapNotNull null
        val total = work.total
        val caughtUp = work.status == TrackStatus.CURRENT && o.entry.finished && total != null && work.progress >= total
        if (caughtUp) null else ContinueItem(o.entry, work)
    }
    // why: an item's copies on other sources get its place when it is written (docs/library.md), so rows of one time and place are one item
    val items = listening.filter { it.resumes }.distinctBy { Triple(it.type, it.lastWatchedAtMillis, it.positionMillis) }.map { ContinueItem(it) }
    return (saved + items).sortedByDescending { it.last.lastWatchedAtMillis }
}

/** Playing this again goes on from where it stopped, by the rule of [Progress.resumeMillis], or from a later part. */
private val HistoryEntry.resumes: Boolean get() = !finished && (progress.resumeMillis > 0 || pastFirstPart)

private val HistoryEntry.pastFirstPart: Boolean get() {
    val part = partIndex ?: 1
    return part > 1 || (part < (partCount ?: 1) && Progress.reached(type, positionMillis, durationMillis))
}

/**
 * What a list narrowed by [by] continues, given the [works] it shows: those works, and the items of no saved work, which count as in progress and have
 * no tag. A search offers nothing to continue.
 */
public fun List<ContinueItem>.continuing(by: CollectionFilter, works: List<TrackedWork>): List<ContinueItem> {
    if (by.query.isNotBlank()) return emptyList()
    val here = works.mapTo(HashSet()) { it.source to it.seriesId }
    val takesItems = by.tag == null && (by.status == null || by.status == TrackStatus.CURRENT)
    return filter { c ->
        val work = c.work
        if (work == null) takesItems && (by.family == null || by.family == c.last.type.feedKind()) else (work.source to work.seriesId) in here
    }
}
