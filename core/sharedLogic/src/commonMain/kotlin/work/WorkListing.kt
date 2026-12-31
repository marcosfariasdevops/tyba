package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionReads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesContinue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.entryKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.openable
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private const val GROUP = "work"

/** A part of a work: its [number], or what its sources call one with none. */
private data class Group(val number: Int?, val name: String) {
    val id: String get() = if (number != null) "$GROUP:$number" else listOf(GROUP, name).filter(String::isNotEmpty).joinToString("/")
}

/** The name of an entry's copy in a work: two sources may use one item id for two entries. */
private fun copyId(source: String, itemId: String) = "$source\n$itemId"

/**
 * The merged entries of a work (ADR 0030) as one series, so that a page shows them as it shows any other. [series] is the page's own [header] with the sections of
 * all sources, each once. Every copy of an entry is an item there, under an id of its own, and the copies of one entry share its section and number, those of
 * the preferred source first. [play] gives back the item its source knows.
 */
public class WorkListing(entries: WorkEntries, private val header: Series) {
    private val rows = entries.rows
    private val sections = entries.sections
    private val order = entries.listings.map { it.source }

    // why: what was read on a source that loads or failed is in no row
    private val silent = entries.listings.any { (it.entries ?: 0) == 0 }
    private val sectionOf: Map<Pair<WorkKey, String>, Section> = sections.flatMap { (key, all) -> all.map { (key to it.id) to it } }.toMap()
    private val groupOf: Map<WorkRow, Group> = rows.associateWith { it.group() }
    private val groups: Map<Group, List<WorkRow>> = groupOf.entries.groupBy({ it.value }, { it.key })
        .toList()
        // why: specials are number 0 or have none, and a work starts with its first season
        .sortedWith(compareBy({ (group) -> (group.number ?: 0) <= 0 }, { (group) -> group.number ?: Int.MAX_VALUE }))
        .toMap()
    private val copies: Map<String, WorkCopy> = rows.flatMap { it.copies }.associateBy { copyId(it.source.source, it.item.id) }
    private val rowOf: Map<String, WorkRow> = rows.flatMap { row -> row.ids.map { it to row } }.toMap()

    /** The [Series] to show. */
    public val series: Series = header.copy(sections = groups.map { (group, inside) -> group.section(inside) })

    private val items: Map<String, List<Item>> = groups.map { (group, inside) ->
        group.id to inside.flatMap { row ->
            val ref = EntryRef(header.id, header.title, group.id, group.number, row.place?.number)
            row.copies.distinctBy { copyId(it.source.source, it.item.id) }.map { it.item.copy(id = copyId(it.source.source, it.item.id), entry = ref) }
        }
    }.toMap()
    private val listed: Map<String, Item> = items.values.flatten().associateBy { it.id }

    private val WorkRow.ids: List<String> get() = copies.map { copyId(it.source.source, it.item.id) }.distinct()

    /** The copies of each entry in the work's order, the one it opens first, each as its source knows it. */
    public val entries: List<List<PlayItem>> by lazy { items.values.flatMap { all -> all.groupBy { it.entryKey() }.values.map { same -> same.mapNotNull { play(it.id) } } } }

    /** The id that item [itemId] of [source] has here; null when the work does not list it. */
    public fun idOf(source: String, itemId: String): String? = copyId(source, itemId).takeIf { it in copies }

    /** The source that gives the copy [id]; null for an id that is not of this work. */
    public fun sourceOf(id: String): WorkKey? = copies[id]?.source

    /** The copy [id] as its source knows it; null for an id that is not of this work. */
    public fun play(id: String): PlayItem? = copies[id]?.let { it.item.toPlayItem(it.source.source) }

    /** Where [item] is in [series]; null when the work does not list it. */
    public fun placeOf(item: PlayItem): EntryRef? = listed[copyId(item.source, item.itemId)]?.entry

    /** [real] with the entries of this work in the place of what a source lists. What it goes on with keeps its own source and id when no source lists it now. */
    public fun over(real: SeriesRepository): SeriesRepository = Merged(real)

    override fun equals(other: Any?): Boolean = other is WorkListing && rows == other.rows && sections == other.sections && order == other.order && silent == other.silent && header == other.header

    override fun hashCode(): Int = 31 * rows.hashCode() + header.hashCode()

    private fun WorkCopy.section(): Section? = item.entry?.sectionId?.let { sectionOf[source to it] }

    private fun WorkRow.group(): Group {
        val section = copies.first().section()
        val number = place?.section ?: copies.firstNotNullOfOrNull { it.item.entry?.section } ?: section?.number
        // why: the only section of a source names the whole work, not a part of it
        val name = section?.title.orEmpty().takeIf { number == null && sections[copies.first().source].orEmpty().size > 1 }.orEmpty()
        return Group(number, name.trim())
    }

    private fun Group.section(inside: List<WorkRow>): Section {
        val from = inside.flatMap { it.copies }.sortedBy { order.indexOf(it.source) }.mapNotNull { copy -> copy.section()?.let { copy.source to it } }.distinct()
            .filter { (key, section) -> if (section.number == null) isWhole(key, section) else section.number == number }
            .map { (_, section) -> section }
        return Section(id, from.firstOrNull { it.title.isNotBlank() }?.title ?: name, number, inside.size, from.firstNotNullOfOrNull { it.thumbnail })
    }

    /** Every entry that [key] has in [section] is in one group, so the section's name is the group's. */
    private fun isWhole(key: WorkKey, section: Section): Boolean = sections[key].orEmpty().size > 1 &&
        rows.filter { row -> row.copies.any { it.source == key && it.item.entry?.sectionId == section.id } }.mapTo(HashSet()) { groupOf.getValue(it) }.size == 1

    @OptIn(ExperimentalCoroutinesApi::class)
    private inner class Merged(private val real: SeriesRepository) : SeriesRepository by real {
        override suspend fun sectionEntries(source: String, seriesId: String, sectionId: String, cursor: String?, series: Series?): Page<Item> = Page(items[sectionId].orEmpty())

        override suspend fun cachedSectionEntries(source: String, seriesId: String, sectionId: String, series: Series?): Page<Item>? = items[sectionId]?.let { Page(it) }

        override suspend fun allChapters(source: String, series: Series): List<Item> = items.values.flatten()

        // why: the copies come in the order of the sources, and the ones of a source in its own language order
        override suspend fun languageOrder(source: String, seriesId: String, seriesLanguages: List<String>?): List<String> = emptyList()

        override suspend fun forgetPages(source: String, seriesId: String): Unit = order.forEach { real.forgetPages(it.source, it.seriesId) }

        override fun progress(source: String, itemIds: List<String>): Flow<Map<String, HistoryEntry>> {
            val bySource = itemIds.mapNotNull { copies[it] }.groupBy({ it.source.source }, { it.item.id })
            if (bySource.isEmpty()) return flowOf(emptyMap())
            return combine(bySource.map { (key, ids) -> real.progress(key, ids.distinct()) }) { all ->
                all.flatMap { it.values }.associate { h -> copyId(h.source, h.itemId).let { it to h.copy(itemId = it) } }
            }
        }

        private val history: Flow<Map<String, HistoryEntry>> get() = progress("", copies.keys.toList()).distinctUntilChanged()

        override fun sectionReads(source: String, seriesId: String): Flow<Map<String, SectionReads>> = history.map { read ->
            groups.map { (group, inside) ->
                val reads = inside.map { row -> row.ids.mapNotNull { read[it] } }
                group.id to SectionReads(reads.count { row -> row.any { it.finished } }, reads.any { row -> row.isNotEmpty() && row.none { it.finished } })
            }.toMap()
        }

        override fun seriesContinue(source: String, seriesId: String): Flow<SeriesContinue?> = lastRead.flatMapLatest { last ->
            if (last != null) flowOf(goOn(last, source)?.let { SeriesContinue(it, resume = true) }) else real.seriesContinue(source, seriesId).map { next -> next?.copy(item = next.item.here(source)) }
        }.distinctUntilChanged()

        /**
         * The copy watched last; null when nothing listed was, or when a source lists nothing now or not an entry that was read there, as while it loads: only the
         * history of the whole work tells then what was read last.
         */
        private val lastRead: Flow<HistoryEntry?> get() = history.map { read ->
            // why: a copy never watched on its own source has no time, and only goes by another
            val watched = read.values.filter { it.lastWatchedAtMillis > 0 }
            val told = watched.mapTo(HashSet()) { rowOf[it.itemId] }
            watched.maxByOrNull { it.lastWatchedAtMillis }?.takeIf { !silent && read.keys.all { id -> rowOf[id] in told } }
        }.distinctUntilChanged()

        private fun goOn(last: HistoryEntry, source: String): PlayItem? = (if (last.finished) after(last.itemId) else last.itemId)?.let { listed[it] }?.toPlayItem(source)

        /** This item under its id here; itself when no source lists it now. */
        private fun PlayItem.here(page: String): PlayItem = idOf(source, itemId)?.let { listed[it] }?.toPlayItem(page) ?: this

        private fun after(id: String): String? {
            val all = groups.values.flatten()
            return all.drop(all.indexOf(rowOf[id]) + 1).firstNotNullOfOrNull { row -> row.ids.firstOrNull { listed[it]?.openable == true } }
        }

        override suspend fun entryToContinue(source: String, seriesId: String): PlayItem? {
            val last = lastRead.first() ?: return real.entryToContinue(source, seriesId)?.here(source)
            return goOn(last, source)
        }

        override fun customVolumes(source: String, seriesId: String): Flow<List<CustomVolume>> = real.customVolumes(source, seriesId).map { all -> all.map { v -> v.copy(itemIds = v.itemIds.flatMap { v.here(it) }.distinct()) } }

        // why: a volume keeps the item ids alone, and one that no source lists now must still be there when its source is back
        private fun CustomVolume.here(itemId: String): List<String> = (rowOf[copyId(source, itemId)]?.let(::listOf) ?: rows.filter { row -> row.copies.any { it.item.id == itemId } }).flatMap { it.ids }.ifEmpty { listOf(itemId) }

        private fun atSources(ids: List<String>) = ids.map { copies[it]?.item?.id ?: it }.distinct()

        override suspend fun addCustomVolume(source: String, seriesId: String, title: String, fromNumber: Double?, toNumber: Double?, itemIds: List<String>): CustomVolume = real.addCustomVolume(source, seriesId, title, fromNumber, toNumber, atSources(itemIds))

        override suspend fun updateCustomVolume(volume: CustomVolume): Unit = real.updateCustomVolume(volume.copy(itemIds = atSources(volume.itemIds)))

        override suspend fun moveToCustomVolume(source: String, seriesId: String, volumeId: String, itemIds: List<String>): Unit = real.moveToCustomVolume(source, seriesId, volumeId, atSources(itemIds))
    }
}
