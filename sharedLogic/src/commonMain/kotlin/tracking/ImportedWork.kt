package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.finishedEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.homeKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.movedTo
import kotlin.math.roundToLong

/**
 * What another app's file says of a work, before or after a source here has it. [ids]: its ids in other catalogues, by scheme. The key of
 * [marks] and [records] is not read: [saveImported] writes them under the series it is given.
 */
internal data class ImportedWork(
    val type: ContentType,
    val title: String,
    val url: String,
    val poster: String?,
    val status: TrackStatus,
    val score: Int?,
    val tags: List<String>,
    val startedOn: String?,
    val finishedOn: String?,
    val addedAtMillis: Long,
    val total: Int? = null,
    val repeats: Int = 0,
    val notes: String = "",
    /** The entries finished, for a file that only counts them; one with [marks] is counted by those. */
    val progress: Int = 0,
    val marks: List<PendingProgress> = emptyList(),
    val ids: Map<String, String> = emptyMap(),
    val records: List<TrackerRecord> = emptyList(),
)

/** What [saveImported] wrote: the [row], the one it took the place of, and what is new beside it; [oldIds] had the places of some of the [ids]. */
internal class SavedImport(val row: TrackedWork, val old: TrackedWork?, val marks: List<PendingProgress>, val ids: List<ExternalId>, val oldIds: List<ExternalId>, val oldRecords: List<TrackerRecord>, val records: List<TrackerRecord>)

/**
 * Saves [work] as the series [key], in the caller's transaction. A series saved already keeps what it has: only its tags are added to, and a
 * score or a date it lacks filled. The caller ends with [recountImported], since the marks count as progress.
 *
 * An id links the work to its service only when a record of that entry came with it. Of a work the user [picked] a series for, the others are kept
 * as ids of the series, which are not pushed, so that the same list read again finds it.
 */
internal suspend fun saveImported(db: TybaDatabase, key: WorkKey, work: ImportedWork, now: Long, picked: Boolean = true): SavedImport {
    val home = db.workSources().homeKey(key.source, key.seriesId)
    val old = db.tracked().get(home.source, home.seriesId)
    val row = if (old == null) {
        TrackedWork(
            key.source, key.seriesId, work.type, work.title, work.url, work.poster, work.status, work.score, total = work.total, repeats = work.repeats,
            startedOn = work.startedOn, finishedOn = work.finishedOn, notes = work.notes, addedAtMillis = work.addedAtMillis, updatedAtMillis = now,
        ).let { new -> db.workSources().get(home.source, home.seriesId)?.let(new::movedTo) ?: new }.withTags(work.tags.distinct().sortedBy { it.lowercase() })
    } else {
        val next = old.withTags((old.tagList + work.tags).distinct().sortedBy { it.lowercase() })
            .copy(score = old.score ?: work.score, startedOn = old.startedOn ?: work.startedOn, finishedOn = old.finishedOn ?: work.finishedOn)
        if (next != old) next.copy(updatedAtMillis = now) else old
    }
    db.tracked().upsert(row)

    val marks = work.marks.map { it.copy(source = key.source, seriesId = key.seriesId) }
    val written = db.pendingProgress().insertIgnore(marks)

    val localKey = LocalKeys.tracked(home.source, home.seriesId)
    val linked = db.externalIds().of(localKey).associate { it.scheme to it.id }
    val recorded = work.records.map { it.service to it.remoteId }.toSet()
    // why: a linked work is pushed (ADR 0005), and with no record of the service's own entry the push would put the state here over it
    val (links, others) = work.ids.filterKeys { it !in linked }.entries.partition { it.toPair() in recorded }
    val seriesKey = LocalKeys.member(MemberKey(key.source, SubscriptionKind.SERIES, key.seriesId))
    val of = if (picked) db.externalIds().of(seriesKey).associateBy { it.scheme } else emptyMap()
    val ids = links.map { (scheme, id) -> ExternalId(localKey, scheme, id, ExternalIdOrigin.USER, confirmed = true, updatedAtMillis = now) } +
        others.filter { picked && of[it.key]?.origin != ExternalIdOrigin.USER }.map { (scheme, id) -> ExternalId(seriesKey, scheme, id, ExternalIdOrigin.USER, confirmed = false, updatedAtMillis = now) }
    ids.forEach { db.externalIds().put(it) }

    // why: a record of another title than the one the work is linked to would be sent to that one
    val known = linked + links.associate { it.key to it.value }
    val records = work.records.filter { r -> home == key || known[r.service].let { it == null || it == r.remoteId } }.map { it.copy(source = home.source, seriesId = home.seriesId, updatedAtMillis = now) }
    val oldRecords = db.trackerRecords().forWork(home.source, home.seriesId)
    db.trackerRecords().upsertAll(records)
    return SavedImport(row, old, marks.filterIndexed { i, _ -> written[i] != NOT_WRITTEN }, ids, ids.filter { it.localKey == seriesKey }.mapNotNull { of[it.scheme] }, oldRecords, records)
}

/** This work without the marks of entries that the work of the series [key] has finished already, on any of its sources, so linking or importing it there counts none twice. */
internal suspend fun ImportedWork.withoutFinished(db: TybaDatabase, key: WorkKey): ImportedWork {
    if (marks.isEmpty()) return this
    val read = db.history().finishedOfAnySource(key.source, key.seriesId).mapNotNull { mark -> numberKey(mark.entry.number)?.let { it to mark.entry.section } }.groupBy({ it.first }, { it.second })
    val waiting = db.pendingProgress().ofAnySource(key.source, key.seriesId).finishedPlaces()
    return copy(marks = marks.notAmong(read, type.readable).notAmong(waiting, type.readable))
}

// why: Mihon keeps a chapter number as a Float, whose 10.1 is not the 10.1 of a source
private const val NUMBER_STEPS = 10_000

private fun numberKey(number: Double?): Long? = number?.takeIf { it.isFinite() }?.let { (it * NUMBER_STEPS).roundToLong() }

/** The sections in which the marks finish an entry, by the key of its number. */
internal fun List<PendingProgress>.finishedPlaces(): Map<Long, List<Int?>> = filter { it.finished }.mapNotNull { mark -> numberKey(mark.number)?.let { it to mark.section } }.groupBy({ it.first }, { it.second })

/** The marks whose entry is not one of [finished] ([finishedPlaces]). A mark with no number always stays, since only its link names its entry. */
internal fun List<PendingProgress>.notAmong(finished: Map<Long, List<Int?>>, readable: Boolean): List<PendingProgress> = filter { mark ->
    numberKey(mark.number)?.let(finished::get).orEmpty().none { section ->
        // why: as matchPending: an episode with no season is of the first, and chapters count on through the volumes, so one with no volume is the one of its number
        if (readable) section == null || mark.section == null || section == mark.section else (section ?: 1) == (mark.section ?: 1)
    }
}

/** Counts the finished entries of [written] again, now that all their marks are, and returns each work once, as it is then. */
internal suspend fun recountImported(db: TybaDatabase, written: List<TrackedWork>): List<TrackedWork> {
    val rows = written.associateBy { WorkKey(it.source, it.seriesId) }.values
    // why: one grouped count per source instead of a history scan per work
    val joined = db.workSources().links().map { WorkKey(it.homeSource, it.homeSeriesId) }.toSet()
    val counts = rows.map { it.source }.distinct().associateWith { source -> db.tracked().finishedEntriesBySeries(source).associate { it.seriesId to it.n } }
    return rows.map { row ->
        val work = WorkKey(row.source, row.seriesId)
        val progress = if (work in joined) finishedEntries(db, work) else counts.getValue(row.source)[row.seriesId] ?: 0
        if (progress == row.progress) row else row.copy(progress = progress).also { db.tracked().upsert(it) }
    }
}

/** What Room gives for a row an insert ignored. */
private const val NOT_WRITTEN = -1L

// why: no chapter has such a link, so the mark finds its chapter by number only

/** The key of a mark that knows only the [number] of its entry, counted from 1. */
internal fun placeLink(number: Int): String = "place|$number"
