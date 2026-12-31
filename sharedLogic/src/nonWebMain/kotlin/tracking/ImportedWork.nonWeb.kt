package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.finishedEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.homeKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.movedTo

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
