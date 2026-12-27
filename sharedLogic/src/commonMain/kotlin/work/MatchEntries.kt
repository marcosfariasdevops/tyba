package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

/** One entry as a source lists it: its id there, its season or volume when the source says one, and its number. */
public data class WorkEntry(val itemId: String, val section: Int? = null, val number: Double? = null)

/** The entries one source of a work lists. */
public data class SourceEntries(val source: String, val entries: List<WorkEntry>)

/** One entry of one source. */
public data class EntryKey(val source: String, val itemId: String)

/** Where an entry sits in its work. As a place set by hand, a null [number] keeps the entry apart from every other. */
public data class EntryPlace(val section: Int?, val number: Double?)

/** One entry of a work: its [place], null when it has no number, and the item ids each source has for it. */
public data class EntryRow(val place: EntryPlace?, val items: Map<String, List<String>>)

/**
 * The entries of a work's [sources], given in order of preference, each place once (ADR 0030): entries match by section and number, and a
 * place in [byHand] wins over what the source says. An entry with no section joins the row of its number only when one section has that
 * number. Rows go by section then number, those of no section after
 * the sections, and the entries with no number come last, each on its own.
 */
public fun matchEntries(sources: List<SourceEntries>, byHand: Map<EntryKey, EntryPlace> = emptyMap()): List<EntryRow> {
    val listed = sources.flatMap { source ->
        source.entries.map { entry ->
            val key = EntryKey(source.source, entry.itemId)
            key to (byHand[key] ?: EntryPlace(entry.section, entry.number))
        }
    }
    val (numbered, apart) = listed.partition { (_, place) -> place.number != null }
    val sections = numbered.mapNotNull { (_, place) -> place.section?.let { place.number to it } }.groupBy({ it.first }, { it.second })
    val rows = numbered
        .groupBy { (_, place) -> EntryPlace(place.section ?: sections[place.number]?.distinct()?.singleOrNull(), place.number) }
        .map { (place, entries) -> EntryRow(place, itemsBySource(entries.map { it.first })) }
        .sortedWith(compareBy<EntryRow> { it.place?.section ?: Int.MAX_VALUE }.thenBy { it.place?.number })
    return rows + apart.map { (key, _) -> EntryRow(null, itemsBySource(listOf(key))) }
}

private fun itemsBySource(keys: List<EntryKey>): Map<String, List<String>> = keys.groupBy({ it.source }, { it.itemId })
