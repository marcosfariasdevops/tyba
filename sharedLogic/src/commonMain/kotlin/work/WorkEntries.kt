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

/** The [entries] a work would have with [source] added to it. While a listing of [entries] has an error, an entry that source has too can look added. */
public data class SourcePreview(val source: WorkKey, val entries: WorkEntries) {
    private enum class Fit { MATCHED, ADDED, UNPLACED }

    private val fits: List<Pair<Fit, WorkRow>> = entries.rows.filter { source in it.sources }.map { row ->
        val fit = when {
            row.place?.number == null -> Fit.UNPLACED
            row.sources.size > 1 -> Fit.MATCHED
            else -> Fit.ADDED
        }
        fit to row
    }

    /** The entries of the source that the work has already. */
    val matched: List<WorkRow> get() = rows(Fit.MATCHED)

    /** The entries that only the source has. */
    val added: List<WorkRow> get() = rows(Fit.ADDED)

    /** The entries of the source that cannot be matched, since they have no number. */
    val unplaced: List<WorkRow> get() = rows(Fit.UNPLACED)

    /** The counts by section, in order, those of no section last. */
    val sections: List<SectionPreview> get() = fits.groupBy({ (_, row) -> row.section }, { (fit, _) -> fit }).toList().sortedBy { (section, _) -> section ?: Int.MAX_VALUE }
        .map { (section, all) -> SectionPreview(section, all.count { it == Fit.MATCHED }, all.count { it == Fit.ADDED }, all.count { it == Fit.UNPLACED }) }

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
