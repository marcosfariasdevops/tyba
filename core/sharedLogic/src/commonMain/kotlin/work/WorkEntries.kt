package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section

/** One entry as the series [source] lists it. */
public data class WorkCopy(val source: WorkKey, val item: Item)

/** One entry of a work: its [place], null when it has no number, and each source's [copies] of it, the preferred source's first. */
public data class WorkRow(val place: EntryPlace?, val copies: List<WorkCopy>) {
    /** The sources that have the entry, the preferred one first. */
    val sources: List<WorkKey> get() = copies.map { it.source }.distinct()
}

/**
 * How the list of one source of a work came: null [entries] while it loads, else how many it lists. With an [error] they are only the ones
 * kept from before, none at worst.
 */
public data class SourceListing(val source: WorkKey, val entries: Int?, val error: String? = null)

/**
 * The entries of a work's sources, each once and in order, and how the list of each source came, the preferred one first. [sections] are those each source that
 * was read has.
 */
public data class WorkEntries(val rows: List<WorkRow>, val listings: List<SourceListing>, val sections: Map<WorkKey, List<Section>> = emptyMap()) {
    val loading: Boolean get() = listings.any { it.entries == null }
}

/** What a source brings to one [section] of a work: entries that are [matched] there, that are [added], and that have no place ([unplaced]). */
public data class SectionPreview(val section: Int?, val matched: Int, val added: Int, val unplaced: Int)

/** An entry of a source, [item], at the [place] the user gave it; one with no number is kept apart from every other. */
public data class PlacedItem(val item: Item, val place: EntryPlace)

/**
 * The [entries] a work would have with [source] added to it, the last of [sources] or where it already is, over what is [listed] of them and the [places] set by
 * hand. While a listing of [entries] has an error, an entry that source has too can look added.
 */
public class SourcePreview internal constructor(
    public val source: WorkKey,
    private val sources: List<WorkKey>,
    private val listed: Map<WorkKey, Listed>,
    private val places: Map<EntryKey, EntryPlace>,
) {
    private enum class Fit { MATCHED, ADDED, UNPLACED }

    public val entries: WorkEntries = workEntries(sources, listed, places)

    /** The entries of the source that the user placed, as the source lists them. */
    public val byHand: List<PlacedItem> = listed[source]?.items.orEmpty().distinctBy { it.id }.mapNotNull { item -> places[key(item.id)]?.let { PlacedItem(item, it) } }

    private val apart = byHand.filter { it.place.number == null }.mapTo(HashSet()) { it.item.id }

    // why: an entry the user keeps apart has its answer, so it is none that could not be placed
    private val fits: List<Pair<Fit, WorkRow>> = entries.rows.filter { row -> source in row.sources && (row.place != null || row.copies.none { it.source == source && it.item.id in apart }) }.map { row ->
        val fit = when {
            row.place?.number == null -> Fit.UNPLACED
            row.sources.size > 1 -> Fit.MATCHED
            else -> Fit.ADDED
        }
        fit to row
    }

    /** The entries of the source that the work has already. */
    public val matched: List<WorkRow> get() = rows(Fit.MATCHED)

    /** The entries that only the source has. */
    public val added: List<WorkRow> get() = rows(Fit.ADDED)

    /** The entries of the source that cannot be matched, since they have no number. */
    public val unplaced: List<WorkRow> get() = rows(Fit.UNPLACED)

    /** The counts by section, in order, those of no section last. */
    public val sections: List<SectionPreview> get() = fits.groupBy({ (_, row) -> row.section }, { (fit, _) -> fit }).toList().sortedBy { (section, _) -> section ?: Int.MAX_VALUE }
        .map { (section, all) -> SectionPreview(section, all.count { it == Fit.MATCHED }, all.count { it == Fit.ADDED }, all.count { it == Fit.UNPLACED }) }

    private fun key(itemId: String) = EntryKey(source.source, itemId)

    /** The same preview with the entry [itemId] of the source at [place], or where the source says for null. It reads and writes nothing. */
    public fun withPlace(itemId: String, place: EntryPlace?): SourcePreview = SourcePreview(source, sources, listed, if (place == null) places - key(itemId) else places + (key(itemId) to place))

    /** The entry that the source's [itemId] is matched with, the preferred source's; null for one that is alone. */
    public fun sameAs(itemId: String): WorkCopy? {
        fun WorkCopy.asked() = source.source == this@SourcePreview.source.source && item.id == itemId
        return entries.rows.firstOrNull { row -> row.copies.any { it.asked() } }?.copies?.firstOrNull { !it.asked() }
    }

    private fun rows(fit: Fit) = fits.filter { it.first == fit }.map { it.second }

    // why: an entry with no number has no place, but its source may still say its section
    private val WorkRow.section: Int? get() = if (place != null) place.section else copies.first().item.entry?.section
}

/** What a source lists: its [items], the [error] for which they are not all of them, and its [sections]. */
internal data class Listed(val items: List<Item>, val error: String?, val sections: List<Section> = emptyList())

/** The entries of [sources], the preferred one first, over what is [listed] of them so far and the places set by hand ([byHand]). */
internal fun workEntries(sources: List<WorkKey>, listed: Map<WorkKey, Listed>, byHand: Map<EntryKey, EntryPlace>): WorkEntries {
    val copies = sources.flatMap { key -> listed[key]?.items.orEmpty().map { WorkCopy(key, it) } }.groupBy { EntryKey(it.source.source, it.item.id) }
    // why: two series of one source can be in one work, and a list may repeat an entry
    val bySource = copies.entries.groupBy({ it.key.source }) { (key, same) -> same.first().item.entry.let { WorkEntry(key.itemId, it?.section, it?.number) } }
    val rows = matchEntries(bySource.map { (source, entries) -> SourceEntries(source, entries) }, byHand).map { row ->
        val here = row.items.flatMap { (source, ids) -> ids.flatMap { copies.getValue(EntryKey(source, it)) } }.distinct()
        WorkRow(row.place, here.sortedBy { sources.indexOf(it.source) })
    }
    return WorkEntries(rows, sources.map { key -> SourceListing(key, listed[key]?.items?.size, listed[key]?.error) }, sources.mapNotNull { key -> listed[key]?.let { key to it.sections } }.toMap())
}
