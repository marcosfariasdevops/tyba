package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase

/** What history or an import says of one entry of the source [series]. */
private class ReadMark(val series: WorkKey, val entry: WorkEntry, val title: String, val finished: Boolean) {
    val key get() = EntryKey(series.source, entry.itemId)
}

/** What is known of one entry of a work: its number there, and the [marks] each source has for it. */
private class ReadRow(val place: EntryPlace?, val marks: List<ReadMark>) {
    val finished get() = marks.filter { it.finished }
}

/**
 * The finished entries of the work saved under [home], each once whichever sources it was read on (ADR 0030). A source that lists one entry
 * twice, as two translations of a chapter, counts it as often as it did alone, so a join never lowers the count of a source.
 */
internal suspend fun finishedEntries(db: TybaDatabase, home: WorkKey): Int {
    if (db.workSources().linksOf(home.source, home.seriesId).size < 2) return db.tracked().finishedEntries(home.source, home.seriesId)
    return readRows(db, home).sumOf { row -> row.finished.groupingBy { it.series }.eachCount().values.maxOrNull() ?: 0 }
}

// why: the entries begun are matched too, since an entry with no section finds its row by the sections the others have

/** What is known of the entries of the work saved under [home]. */
private suspend fun readRows(db: TybaDatabase, home: WorkKey): List<ReadRow> {
    val read = db.history().marksOfWork(home.source, home.seriesId).map { ReadMark(WorkKey(it.source, it.entry.seriesId), WorkEntry(it.itemId, it.entry.section, it.entry.number), it.title, it.finished) }
    val pending = db.pendingProgress().ofWork(home.source, home.seriesId).map { ReadMark(WorkKey(it.source, it.seriesId), WorkEntry("pending|${it.seriesId}|${it.chapterUrl}", it.section, it.number), it.title, it.finished) }
    val marks = (read + pending).associateBy { it.key }
    val places = placesOf(db, home)
    val sources = marks.values.groupBy({ it.series.source }, { it.entry }).map { (source, entries) -> SourceEntries(source, entries) }
    return matchKnown(sources, places, video = !db.workSources().isRead(home.source, home.seriesId)).map { row ->
        ReadRow(row.place, row.items.flatMap { (source, ids) -> ids.map { marks.getValue(EntryKey(source, it)) } })
    }
}

/**
 * Before [leaving] is taken out of the work of [home]: what was finished on it alone waits as an imported mark for the chapters of [next], so the
 * work keeps its progress. A mark finds its entry by section and number, so an entry with no number stays behind, and so does one with no section whose number two sections have.
 */
internal suspend fun handOnMarks(db: TybaDatabase, home: WorkKey, leaving: WorkKey, next: WorkKey, now: Long) {
    val rows = readRows(db, home)
    // why: with no section, a number that starts again in each volume would mark the chapter of another one
    val single = rows.groupingBy { it.place?.number }.eachCount().filterValues { it == 1 }.keys
    val alone = rows.filter { row -> row.place?.number != null && (row.place.section != null || row.place.number in single) && row.finished.isNotEmpty() && row.finished.all { it.series == leaving } }
    // why: a key that is no path, so only the number can match a chapter, and the same mark handed on again takes the place of the first
    val waiting = alone.map { row ->
        val mark = row.finished.first()
        PendingProgress(next.source, next.seriesId, "work|${leaving.source}|${mark.entry.itemId}", row.place?.number, mark.title, finished = true, page = 0, addedAtMillis = now, section = row.place?.section)
    }
    db.pendingProgress().insertAll(waiting)
}
