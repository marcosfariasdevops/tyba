package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryMark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** What history holds of the entries of a work of several sources (ADR 0030), to find what one of them has of an entry of another. */
internal class WorkMarks(marks: List<HistoryMark>, private val places: Map<EntryKey, EntryPlace>, private val video: Boolean) {
    private val byNumber = marks.groupBy { numberOf(EntryKey(it.source, it.itemId), it.entry) }

    private fun numberOf(key: EntryKey, entry: EntryRef): Double? = places[key].let { if (it != null) it.number else entry.number }

    /** The marks of the entry [itemId] of [source] on the other sources of the work, those of its other releases there included. */
    fun of(source: String, itemId: String, entry: EntryRef): List<HistoryMark> {
        val key = EntryKey(source, itemId)
        val number = numberOf(key, entry) ?: return emptyList()
        val near = byNumber[number].orEmpty().filter { EntryKey(it.source, it.itemId) != key }
        if (near.isEmpty()) return emptyList()
        val entries = near.map { it.source to WorkEntry(it.itemId, it.entry.section, it.entry.number) } + (source to WorkEntry(itemId, entry.section, entry.number))
        val row = matchKnown(entries.groupBy({ it.first }, { it.second }).map { (name, all) -> SourceEntries(name, all) }, places, video).firstOrNull { itemId in it.items[source].orEmpty() }
        return near.filter { it.itemId in row?.items?.get(it.source).orEmpty() && (it.source != source || it.entry.seriesId != entry.seriesId) }
    }

    /** Whether another source of the work has the entry finished. */
    fun finished(source: String, itemId: String, entry: EntryRef): Boolean = of(source, itemId, entry).any { it.finished }
}

/** The [WorkMarks] of the work that the series [seriesId] of [source] is of; null for a work of one source. */
internal suspend fun workMarks(db: TybaDatabase, source: String, seriesId: String): WorkMarks? {
    val home = db.workSources().homeOf(source, seriesId) ?: return null
    if (db.workSources().linksOf(home.source, home.seriesId).size < 2) return null
    val marks = db.history().marksOfWork(home.source, home.seriesId)
    return WorkMarks(marks, placesOf(db, home), video = !db.workSources().isRead(home.source, home.seriesId))
}

/** Whether two series are sources of one work. */
internal suspend fun inOneWork(db: TybaDatabase, a: WorkKey, b: WorkKey): Boolean = db.workSources().homeOf(a.source, a.seriesId).let { it != null && it == db.workSources().homeOf(b.source, b.seriesId) }

/** The places set by hand in the work saved under [home]. */
internal suspend fun placesOf(db: TybaDatabase, home: WorkKey): Map<EntryKey, EntryPlace> = db.entryPlaces().ofWork(home.source, home.seriesId).associate { EntryKey(it.source, it.itemId) to EntryPlace(it.section, it.number) }

/** The entries in the feed, or [listed] by a source, that are finished on another source of their work, whatever history says of them. */
internal fun finishedElsewhere(db: TybaDatabase, listed: ListedEntries): Flow<Set<ItemKey>> {
    val works = combine(db.workSources().observeLinks().distinctUntilChanged(), db.workSources().observeRead().distinctUntilChanged(), db.entryPlaces().observeAll().distinctUntilChanged(), ::Triple)
    val listedOfWorks = combine(db.workSources().observeLinks().distinctUntilChanged(), listed.series) { links, all ->
        links.flatMap { link -> all[WorkKey(link.source, link.seriesId)].orEmpty().map { (id, entry) -> FeedEntry(link.source, id, entry) } }
    }.distinctUntilChanged()
    val entriesOfWorks = combine(db.feed().observeEntriesOfWorks().distinctUntilChanged(), listedOfWorks) { fed, shown -> (fed + shown).distinct() }
    return combine(works, entriesOfWorks, db.history().observeFinishedOfWorks().distinctUntilChanged()) { (links, read, places), entries, finished ->
        val homes = links.associate { WorkKey(it.source, it.seriesId) to WorkKey(it.homeSource, it.homeSeriesId) }
        val byHand = places.associate { EntryKey(it.source, it.itemId) to EntryPlace(it.section, it.number) }
        val marks = finished.groupBy { homes[WorkKey(it.source, it.entry.seriesId)] }.mapValues { (home, all) -> WorkMarks(all, byHand, video = home !in read) }
        entries.mapNotNullTo(HashSet()) { e ->
            val entry = e.entry ?: return@mapNotNullTo null
            val home = homes[WorkKey(e.source, entry.seriesId)] ?: return@mapNotNullTo null
            ItemKey(e.source, e.itemId).takeIf { marks[home]?.finished(e.source, e.itemId, entry) == true }
        }
    }.distinctUntilChanged()
}
