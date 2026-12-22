package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.LastOpened
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind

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

/** A saved [work] to carry on with, and the entry of it opened [last]. */
public data class ContinueWork(val work: TrackedWork, val last: HistoryEntry)

/**
 * The saved [works] to carry on with, the one opened last first: in progress or again, with an entry in history ([opened]). A work read or watched
 * to its last known entry has nothing left, unless it is being repeated.
 */
internal fun continueWorks(works: List<TrackedWork>, opened: List<LastOpened>): List<ContinueWork> {
    val byWork = works.filter { it.status == TrackStatus.CURRENT || it.status == TrackStatus.REPEATING }.associateBy { it.source to it.seriesId }
    return opened.sortedByDescending { it.openedAtMillis }.mapNotNull { o ->
        val work = byWork[o.entry.source to o.entry.entry?.seriesId] ?: return@mapNotNull null
        val total = work.total
        val caughtUp = work.status == TrackStatus.CURRENT && o.entry.finished && total != null && work.progress >= total
        if (caughtUp) null else ContinueWork(work, o.entry)
    }
}
