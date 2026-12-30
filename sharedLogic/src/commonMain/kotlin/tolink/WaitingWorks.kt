package io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SAVEPOINT_ROWS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WAITING_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagsText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ExternalRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ImportedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.placeLink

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

/** A work of [app] on its way to the list as [id]. [link]: its page in the other app. [read] is called once, when it is written. */
internal class NewWaiting(val id: String, val app: String, val link: String?, val read: () -> ImportedWork)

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
        val next = old?.filledFrom(row) ?: row
        keep(if (old != null && next != old) next.copy(updatedAtMillis = now) else next)
        db.pendingProgress().insertIgnore(work.marks.map { it.copy(source = WAITING_SOURCE, seriesId = next.id) })
        db.trackerRecords().upsertAll(work.records.map { it.copy(source = WAITING_SOURCE, seriesId = next.id) })
    }
    byId.values.filter { it != here[it.id] }.chunked(SAVEPOINT_ROWS).forEach { db.pendingWorks().upsertAll(it) }
    return byId.size - here.size
}

private fun NewWaiting.toRow(work: ImportedWork, now: Long) = PendingWork(
    id = id, app = app, type = work.type, title = work.title, link = link, poster = work.poster, externalIds = idsText(work.ids), status = work.status, score = work.score,
    progress = maxOf(work.progress, work.marks.count { it.finished }), total = work.total, repeats = work.repeats, startedOn = work.startedOn, finishedOn = work.finishedOn,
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
    val counted = (progress + 1..minOf(work.progress, MAX_MARKS)).map { n ->
        PendingProgress(WAITING_SOURCE, work.id, placeLink(n), n.toDouble(), "", finished = true, page = 0, addedAtMillis = now)
    }
    return ImportedWork(
        target.type, target.title, target.url, target.poster ?: work.poster, work.status, work.score, work.tags.lines().filter { it.isNotBlank() }, work.startedOn, work.finishedOn, now,
        total = target.entries ?: work.total.takeIf { same }, repeats = work.repeats, notes = work.notes,
        marks = if (same) marks.ifEmpty { counted } else emptyList(),
        ids = if (same) work.ids else emptyMap(),
        records = if (same) records else emptyList(),
    )
}
