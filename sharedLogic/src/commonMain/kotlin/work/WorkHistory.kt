package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryMark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionReads
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

private val HistoryEntry.key get() = EntryKey(source, itemId)

/** The history of a work of any number of sources (ADR 0030), as the page of the source [here] shows it. */
internal class WorkHistory(private val here: WorkKey, private val rows: List<HistoryEntry>, private val places: Map<EntryKey, EntryPlace>, private val video: Boolean) {
    private val byKey = rows.associateBy { it.key }
    private val marks = WorkMarks(rows.mapNotNull { r -> r.entry?.let { HistoryMark(r.source, r.itemId, it, r.title, r.finished) } }, places, video)

    private val HistoryEntry.isHere get() = source == here.source && entry?.seriesId == here.seriesId

    private fun placeOf(row: HistoryEntry) = places[row.key] ?: EntryPlace(row.entry?.section, row.entry?.number)

    /**
     * How far the entry [itemId] of this source is, whose own row is [own]: finished when any source has it finished, and an episode as far as it was last left on any. A
     * page or a place in a text stays with its source, and so does when it was watched: 0 for never here, so the copy watched last is told from the others.
     */
    fun reading(itemId: String, entry: EntryRef, own: HistoryEntry?): HistoryEntry? {
        if (own?.finished == true) return own
        val there = marks.of(here.source, itemId, entry).mapNotNull { byKey[EntryKey(it.source, it.itemId)] }
        val finished = there.filter { it.finished }.maxByOrNull { it.lastWatchedAtMillis }
        val row = when {
            finished != null -> (own ?: finished).copy(finished = true)
            there.any { it.type == ContentType.VIDEO } -> (there + listOfNotNull(own)).maxBy { it.lastWatchedAtMillis }
            else -> own
        }
        return row?.copy(source = here.source, itemId = itemId, entry = entry, lastWatchedAtMillis = own?.lastWatchedAtMillis ?: 0)
    }

    /** [SectionReads] of each of this source's [sections]; an entry read on another source is of the section with its number, or of the only one. */
    fun sectionReads(sections: List<Section>): Map<String, SectionReads> {
        val read = rows.mapNotNull { row ->
            val section = if (row.isHere) row.entry?.sectionId else sectionOf(placeOf(row), sections)
            section?.let { it to row }
        }
        return read.groupBy({ it.first }, { it.second }).mapValues { (_, inside) ->
            // why: an entry read in two languages, or on two sources, is one finished entry (ADR 0019)
            val (finished, begun) = inside.partition { it.finished }
            val done = finished.mapTo(HashSet(), ::entryOf)
            SectionReads(done.size, begun.any { entryOf(it) !in done })
        }
    }

    private fun entryOf(row: HistoryEntry): Any = placeOf(row).number ?: row.itemId

    private fun sectionOf(place: EntryPlace, sections: List<Section>): String? {
        if (place.number == null) return null
        val number = place.section ?: if (video) 1 else null
        return (sections.singleOrNull() ?: sections.singleOrNull { number != null && it.number == number })?.id
    }
}

/** The history of the work that the series [here] is a source of, kept current; of that series alone when it was never joined. */
internal fun observeWork(db: TybaDatabase, here: WorkKey): Flow<WorkHistory> = combine(
    db.history().observeOfWork(here.source, here.seriesId).distinctUntilChanged(),
    db.entryPlaces().observeAll().distinctUntilChanged(),
    db.workSources().observeRead().distinctUntilChanged(),
) { rows, placed, read -> WorkHistory(here, rows, placed.associate { EntryKey(it.source, it.itemId) to EntryPlace(it.section, it.number) }, video = here !in read) }
