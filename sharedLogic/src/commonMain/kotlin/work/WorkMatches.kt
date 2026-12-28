package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSourceLink

// why: a source with two releases of an entry gives only its newest to a group, as in a media link
internal val newestRelease: Comparator<FeedItem> = compareBy({ it.publishedAtMillis ?: Long.MIN_VALUE }, { it.fetchedAtMillis }, { it.itemId })

/**
 * The entries that several of a work's [sources], given in order of preference with their feed items, have: one item for each source, the preferred one's
 * first. Matched as the work's page matches them ([matchEntries]), from what the feed holds ([matchKnown]).
 */
internal fun workCopies(sources: List<Pair<WorkKey, List<FeedItem>>>, byHand: Map<EntryKey, EntryPlace>, video: Boolean): List<List<FeedItem>> {
    val listed = sources.map { (key, items) -> key.source to items.filter { it.entry != null }.associateBy { it.itemId } }
    // why: two series of one source can be in one work
    val bySource = listed.groupBy({ it.first }, { it.second }).map { (source, series) ->
        SourceEntries(source, series.flatMap { it.values }.distinctBy { it.itemId }.map { WorkEntry(it.itemId, it.entry?.section, it.entry?.number) })
    }
    return matchKnown(bySource, byHand, video).filter { it.place?.number != null }.map { row ->
        listed.mapNotNull { (source, items) -> row.items[source].orEmpty().mapNotNull(items::get).maxWithOrNull(newestRelease) }.distinctBy { ItemKey(it.source, it.itemId) }
    }.filter { it.size > 1 }
}

/** Builds the match groups of the work saved under [home] again, from the feed items of its followed sources; runs inside the caller's transaction. */
internal suspend fun rematchWork(db: TybaDatabase, home: WorkKey, sources: List<WorkSourceLink>) {
    sources.forEach { db.matches().deleteInWork(it.source, it.seriesId) }
    if (sources.size < 2) return
    val items = sources.map { WorkKey(it.source, it.seriesId) to db.feed().entryItemsOf(it.source, it.seriesId) }
    if (items.count { it.second.isNotEmpty() } < 2) return
    val rows = workCopies(items, placesOf(db, home), video = !db.workSources().isRead(home.source, home.seriesId)).flatMap { copies ->
        val shown = copies.first()
        val group = listOf("work:" + home.source, home.seriesId, shown.source, shown.itemId).joinToString(Char(31).toString())
        copies.map { FeedMatch(it.source, it.itemId, null, group, it === shown, shown.source, shown.itemId) }
    }
    db.matches().insertAll(rows)
}

/**
 * The entries in the feed that the other sources of its work have for the entry [itemId] of [source], every release of each: also for an entry that is in
 * no feed itself, as one opened from the page of a source that is not followed.
 */
internal suspend fun copiesInWork(db: TybaDatabase, source: String, itemId: String, entry: EntryRef, entriesOf: suspend (source: String, creatorId: String, number: Double) -> List<FeedEntry>): List<FeedEntry> {
    val home = db.workSources().homeOf(source, entry.seriesId) ?: return emptyList()
    val others = db.workSources().linksOf(home.source, home.seriesId).filter { it.source != source || it.seriesId != entry.seriesId }
    if (others.isEmpty()) return emptyList()
    val places = placesOf(db, home)
    val key = EntryKey(source, itemId)
    val number = (if (key in places) places[key]?.number else entry.number) ?: return emptyList()
    val near = others.flatMap { o ->
        val placed = places.filter { (at, place) -> at.source == o.source && place.number == number }.keys.map { it.itemId }
        entriesOf(o.source, o.seriesId, number) + db.feed().rowsIn(o.source, placed).filter { it.creatorId == o.seriesId }.map { FeedEntry(it.source, it.itemId, it.entry) }
    }.distinctBy { ItemKey(it.source, it.itemId) }
    if (near.isEmpty()) return emptyList()
    val entries = near.map { it.source to WorkEntry(it.itemId, it.entry?.section, it.entry?.number) } + (source to WorkEntry(itemId, entry.section, entry.number))
    val rows = matchKnown(entries.groupBy({ it.first }, { it.second }).map { (name, all) -> SourceEntries(name, all) }, places, video = !db.workSources().isRead(home.source, home.seriesId))
    val row = rows.firstOrNull { itemId in it.items[source].orEmpty() }
    return near.filter { it.itemId in row?.items?.get(it.source).orEmpty() }
}
