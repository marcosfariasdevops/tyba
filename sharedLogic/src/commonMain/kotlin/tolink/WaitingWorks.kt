package io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SAVEPOINT_ROWS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WAITING_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagsText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ExternalRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ImportedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.finishedPlaces
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.notAmong
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.placeLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.recountImported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.saveImported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withoutFinished
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey

private const val ID_LENGTH = 32

// why: each mark is a row that syncs, and no work has more entries than this
private const val MAX_MARKS = 10_000

/** The id of the [PendingWork] that [app] calls [parts]. */
internal fun waitingId(app: String, vararg parts: String): String = sha256Of((listOf(app) + parts).joinToString("\n").encodeToByteArray()).toHexString().take(ID_LENGTH)

/** [PendingWork.externalIds], by scheme. */
internal val PendingWork.ids: Map<String, String> get() = externalIds.lines().mapNotNull(ExternalRef::parse).associate { it.scheme to it.id }

private fun idsText(ids: Map<String, String>): String = ids.map { (scheme, id) -> ExternalRef(scheme, id).toString() }.sorted().joinToString("\n")

/** The line of [PendingWork.refused] for a series. */
internal fun refusedLine(extensionId: String, seriesId: String): String = "$extensionId|$seriesId"

/** A work of [app] with no source here, on its way to the list as [id]. [ids]: its ids in other catalogues. [link]: its page in the other app. [read] is called once, when it is written. */
internal class NewWaiting(val id: String, val app: String, val type: ContentType, val ids: Map<String, String>, val link: String?, val read: () -> ImportedWork)

/** What [placeWorks] did: [filled] are the ids of the works that a saved one took in, with how many [marks] it took, and [added] the works new on the list. */
internal class PlacedWorks(val filled: Set<String>, val marks: Int, val added: Int)

/**
 * Finds a place for the [works] of another app that no source here has, in the caller's transaction: one with a catalogue id of a saved work fills
 * in what that one lacks, and the others go on the list.
 */
internal suspend fun placeWorks(db: TybaDatabase, works: List<NewWaiting>, now: Long): PlacedWorks {
    if (works.isEmpty()) return PlacedWorks(emptySet(), 0, 0)
    val homes = savedByRef(db)
    val placed = works.map { new -> new to homes.of(new.type, new.ids)?.let { WorkKey(it.source, it.seriesId) } }
    val saved = placed.mapNotNull { (new, home) ->
        home?.let {
            val work = new.read()
            // why: the row of an earlier import may hold marks of another file too, and it leaves the list below
            val waited = db.pendingProgress().forWork(WAITING_SOURCE, new.id).newBeside(work.marks, work.type.readable)
            // why: of two marks with one link the first is kept, so one that waited goes before the one only begun in this file
            val marks = waited + (work.marks - work.marks.begunIn(waited, work.type.readable))
            saveImported(db, it, work.copy(marks = marks).withoutFinished(db, it), now, picked = false)
        }
    }
    recountImported(db, saved.map { it.row })
    val (waits, known) = placed.partition { (_, home) -> home == null }
    // why: a work that waited since an earlier import and was saved by hand since
    val filled = known.map { (new, _) -> new.id }
    takeOffList(db, filled)
    return PlacedWorks(filled.toSet(), saved.sumOf { it.marks.size }, addWaiting(db, waits.map { (new, _) -> new }, now))
}

/** The saved works by their ids in catalogues. */
private suspend fun savedByRef(db: TybaDatabase): Map<Pair<Boolean, ExternalRef>, TrackedWork> {
    val linked = db.externalIds().listTracked().groupBy { it.localKey }
    val picked = db.externalIds().listPicked().groupBy { it.localKey }
    val joined = if (picked.isEmpty()) emptyMap() else db.workSources().links().groupBy({ WorkKey(it.homeSource, it.homeSeriesId) }, { WorkKey(it.source, it.seriesId) })

    // why: MyAnimeList numbers anime and manga apart, so one id can be of both
    fun TrackedWork.refs(rows: List<ExternalId>) = rows.map { (type.readable to ExternalRef(it.scheme, it.id)) to this }
    val works = db.tracked().works()
    val byPick = works.flatMap { row ->
        val home = WorkKey(row.source, row.seriesId)
        row.refs((joined[home].orEmpty() + home).flatMap { picked[LocalKeys.member(MemberKey(it.source, SubscriptionKind.SERIES, it.seriesId))].orEmpty() })
    }
    // why: the links go last, so of two works with one id the one linked to the service takes it
    return (byPick + works.flatMap { row -> row.refs(linked[LocalKeys.tracked(row.source, row.seriesId)].orEmpty()) }).toMap()
}

private fun Map<Pair<Boolean, ExternalRef>, TrackedWork>.of(type: ContentType, ids: Map<String, String>): TrackedWork? = ids.firstNotNullOfOrNull { (scheme, id) -> get(type.readable to ExternalRef(scheme, id)) }

/** Takes the works off the list that have a catalogue id of a saved one, which they fill in, in the caller's transaction: an import can save a work that waits since another app's file. */
internal suspend fun takeInSaved(db: TybaDatabase, now: Long) {
    val works = db.pendingWorks().listAll()
    if (works.isEmpty()) return
    val homes = savedByRef(db)
    val known = works.mapNotNull { work -> homes.of(work.type, work.ids)?.let { work.id to WorkKey(it.source, it.seriesId) } }.toMap()
    val written = waitingRows(db, known.keys).mapNotNull { rows ->
        val key = known.getValue(rows.work.id)
        val home = db.tracked().get(key.source, key.seriesId) ?: return@mapNotNull null
        val target = LinkTarget(home.source, home.seriesId, home.type, home.title, home.url, home.poster, home.total)
        val work = rows.importedAs(target, home.progress, now).withoutFinished(db, key)
        // why: a record the saved work has came with it now, after the one that waited
        val kept = db.trackerRecords().forWork(key.source, key.seriesId).map { it.service }.toSet()
        saveImported(db, key, work.copy(records = work.records.filter { it.service !in kept }), now, picked = false).row
    }
    recountImported(db, written)
    takeOffList(db, known.keys)
}

/**
 * Puts [works] on the list, in the caller's transaction, and returns how many are new there. One that waits already, by its id or by an id in a
 * catalogue that both have, keeps what it has and is filled in with what it lacks.
 */
internal suspend fun addWaiting(db: TybaDatabase, works: List<NewWaiting>, now: Long): Int {
    val byId = HashMap<String, PendingWork>()
    val byRef = HashMap<Pair<Boolean, ExternalRef>, String>()

    // why: MyAnimeList numbers anime and manga apart, so one id can be of both
    fun PendingWork.keys() = ids.map { (scheme, id) -> type.readable to ExternalRef(scheme, id) }

    fun keep(row: PendingWork) {
        byId[row.id] = row
        row.keys().forEach { byRef.getOrPut(it) { row.id } }
    }
    db.pendingWorks().listAll().forEach(::keep)
    val here = byId.toMap()
    for (new in works) {
        val work = new.read()
        val row = new.toRow(work, now)
        val old = byId[new.id] ?: row.keys().firstNotNullOfOrNull { byRef[it] }?.let(byId::get)
        val here = if (old == null) emptyList() else db.pendingProgress().forWork(WAITING_SOURCE, old.id)
        val marks = work.marks.map { it.copy(source = WAITING_SOURCE, seriesId = old?.id ?: row.id) }.newBeside(here, work.type.readable)
        // why: once one file has marks, the entries that the other only counts are marked beside them, so a row has either marks or a count
        val counted = if (old == null || here.isEmpty() == marks.isEmpty()) {
            emptyList()
        } else {
            countedMarks(old.id, 1..(if (marks.isEmpty()) work.progress else old.progress), now).notAmong((here + marks).finishedPlaces(), work.type.readable)
        }
        val added = marks - marks.begunIn(counted, work.type.readable) + counted
        val next = old?.filledFrom(row)?.countedWith(here, added, work.progress) ?: row
        keep(if (old != null && next != old) next.copy(updatedAtMillis = now) else next)
        // why: the one begun would take the entry from the one that finished it
        db.pendingProgress().delete(here.begunIn(added, work.type.readable).toList())
        db.pendingProgress().insertAll(added)
        db.trackerRecords().upsertAll(work.records.map { it.copy(source = WAITING_SOURCE, seriesId = next.id) })
    }
    byId.values.filter { it != here[it.id] }.chunked(SAVEPOINT_ROWS).forEach { db.pendingWorks().upsertAll(it) }
    return byId.size - here.size
}

/** The marks that say more than those [here], so an entry two files have is there once: a new one, or a finished one in the place of one begun. */
private fun List<PendingProgress>.newBeside(here: List<PendingProgress>, readable: Boolean): List<PendingProgress> {
    val byLink = here.associateBy { it.chapterUrl }
    return notAmong(here.finishedPlaces(), readable).filter { mark -> byLink[mark.chapterUrl]?.let { mark.finished && !it.finished } ?: true }
}

/** The marks of entries only begun here that [finishing] has finished. */
private fun List<PendingProgress>.begunIn(finishing: List<PendingProgress>, readable: Boolean): Set<PendingProgress> = filter { !it.finished }.let { begun -> begun.toSet() - begun.notAmong(finishing.finishedPlaces(), readable).toSet() }

private fun PendingWork.countedWith(here: List<PendingProgress>, marks: List<PendingProgress>, counted: Int) = copy(progress = maxOf(progress, counted, (here + marks).finishedLinks()))

/** The [entries] that a file only counts, each marked as finished by its number. */
private fun countedMarks(id: String, entries: IntRange, now: Long): List<PendingProgress> = (entries.first..minOf(entries.last, MAX_MARKS)).map { n ->
    PendingProgress(WAITING_SOURCE, id, placeLink(n), n.toDouble(), "", finished = true, page = 0, addedAtMillis = now)
}

private fun List<PendingProgress>.finishedLinks(): Int = filter { it.finished }.distinctBy { it.chapterUrl }.size

private fun NewWaiting.toRow(work: ImportedWork, now: Long) = PendingWork(
    id = id, app = app, type = work.type, title = work.title, link = link, poster = work.poster, externalIds = idsText(work.ids), status = work.status, score = work.score,
    progress = maxOf(work.progress, work.marks.finishedLinks()), total = work.total, repeats = work.repeats, startedOn = work.startedOn, finishedOn = work.finishedOn,
    notes = work.notes, tags = tagsText(work.tags.distinct().sortedBy { it.lowercase() }), addedAtMillis = now, updatedAtMillis = now,
)

private fun PendingWork.filledFrom(other: PendingWork) = copy(
    link = link ?: other.link,
    poster = poster ?: other.poster,
    externalIds = idsText(other.ids + ids),
    score = score ?: other.score,
    total = total ?: other.total,
    startedOn = startedOn ?: other.startedOn,
    finishedOn = finishedOn ?: other.finishedOn,
)

/** Everything kept of the works [ids]; those not on the list are left out. */
internal suspend fun waitingRows(db: TybaDatabase, ids: Collection<String>): List<WaitingRows> = ids.chunked(SAVEPOINT_ROWS).flatMap { chunk ->
    val finds = db.pendingFinds().ofWorks(chunk).groupBy { it.workId }
    db.pendingWorks().among(chunk).map { WaitingRows(it, db.pendingProgress().forWork(WAITING_SOURCE, it.id), db.trackerRecords().forWork(WAITING_SOURCE, it.id), finds[it.id].orEmpty()) }
}

internal suspend fun takeOffList(db: TybaDatabase, ids: Collection<String>) {
    for (id in ids) {
        db.pendingProgress().deleteForWork(WAITING_SOURCE, id)
        db.trackerRecords().deleteForWork(WAITING_SOURCE, id)
    }
    ids.chunked(SAVEPOINT_ROWS).forEach { chunk ->
        db.pendingFinds().deleteForWorks(chunk)
        db.pendingWorks().delete(chunk)
    }
}

internal suspend fun putBackOnList(db: TybaDatabase, rows: List<WaitingRows>) {
    db.pendingWorks().upsertAll(rows.map { it.work })
    for (row in rows) {
        db.pendingProgress().insertAll(row.marks)
        db.trackerRecords().upsertAll(row.records)
        db.pendingFinds().insertAll(row.finds)
    }
}

/**
 * The work as it is saved under [target], whose own title, page and cover it takes. [progress]: how far the series is here already, for a file
 * that only counts the entries. A series of the other kind, watched and not read or the other way round, takes neither the marks nor the ids, which are of another thing there.
 */
internal fun WaitingRows.importedAs(target: LinkTarget, progress: Int, now: Long): ImportedWork {
    val same = target.type.readable == work.type.readable
    return ImportedWork(
        target.type, target.title, target.url, target.poster ?: work.poster, work.status, work.score, work.tags.lines().filter { it.isNotBlank() }, work.startedOn, work.finishedOn, now,
        total = target.entries ?: work.total.takeIf { same }, repeats = work.repeats, notes = work.notes,
        marks = if (same) marks.ifEmpty { countedMarks(work.id, progress + 1..work.progress, now) } else emptyList(),
        ids = if (same) work.ids else emptyMap(),
        records = if (same) records else emptyList(),
    )
}
