package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BROWSE_TYPE_ORDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.searchScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows

/** The type Browse shows: the [stored] one when a source still offers it, else the first of [types]. */
internal fun pickedType(types: List<ContentType>, stored: ContentType?): ContentType? = stored?.takeIf { it in types } ?: types.firstOrNull()

/** Why a source shows nothing. */
internal enum class SourceTrouble { SETUP, FAILED }

/** One source as Browse's list and search show it. */
internal data class SourceRow(val key: String, val name: String, val trouble: SourceTrouble? = null)

/** Browse's list of sources: the [pinned] ones in the user's order, the [others] by name, and how many of them All sources stands for ([count]). */
internal data class SourceRows(val pinned: List<SourceRow>, val others: List<SourceRow>, val count: Int)

/**
 * The [sources] to list while [type] is picked, called by [names]: the ones that offer it and the ones that never say what they offer, so none is out of reach. The [open]
 * one is listed whatever it offers, and is not counted then. A source that has neither feeds nor a search has no page, so it is left out.
 */
internal fun sourceRows(type: ContentType?, sources: List<BrowseSource>, state: CatalogState, names: Map<String, String>, pins: List<String>, open: String?): SourceRows {
    val catalog = state.sources.associateBy { it.key }
    fun offers(s: BrowseSource): Boolean {
        val known = catalog[s.key]
        val types = known?.types ?: s.types
        // why: until its sections load, a source that declares no type may still turn out not to offer this one
        return type == null || type in types || (types.isEmpty() && (known == null || known.error != null || !state.loading))
    }
    val offered = sources.filter { it.hasPage }.filter(::offers)
    val listed = offered + sources.filter { it.key == open && it !in offered }
    val rows = listed.map { SourceRow(it.key, names[it.key] ?: it.name, catalog[it.key]?.trouble) }.sortedBy { it.name.lowercase() }
    val byKey = rows.associateBy { it.key }
    return SourceRows(pins.mapNotNull(byKey::get), rows.filter { it.key !in pins }, offered.size)
}

/** Whether the source has something to open: feeds to browse or a search. */
internal val BrowseSource.hasPage: Boolean get() = Capability.FEED in capabilities || Capability.SEARCH in capabilities

private val CatalogSource.trouble: SourceTrouble?
    get() = when {
        needsSetup -> SourceTrouble.SETUP
        error != null -> SourceTrouble.FAILED
        else -> null
    }

/** The [sources] that [query] may be the name of, best first: those whose name starts with it, then those with a later word that does; the first [GO_TO_ROWS] by name. */
internal fun matchingSources(query: String, sources: List<SourceRow>): List<SourceRow> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val (named, rest) = sources.sortedBy { it.name.lowercase() }.partition { it.name.startsWith(q, ignoreCase = true) }
    return (named + rest.filter { it.name.hasWord(q) }).take(GO_TO_ROWS)
}

private fun String.hasWord(start: String): Boolean = indices.any { i -> startsWord(i) && startsWith(start, i, ignoreCase = true) }

// why: a name can run its words together (MangaDex), and a script without letter case, such as Chinese, puts nothing between them
private fun String.startsWord(at: Int): Boolean = at == 0 || !this[at - 1].isLetterOrDigit() || this[at].category == CharCategory.OTHER_LETTER || (this[at].isUpperCase() && this[at - 1].isLowerCase())

/** How many sources the open search offers to go to. */
private const val GO_TO_ROWS = 4

/** The [SEARCH_PLACES] sources the open search offers to ask alone, of the [searchable] ones: the [open] one, the pinned ones in the order of [pins], then the rest by name. */
internal fun searchPlaces(open: String?, pins: List<String>, searchable: List<SourceRow>): List<SourceRow> {
    if (searchable.size < 2) return emptyList()
    val order = listOfNotNull(open) + pins
    return searchable.sortedWith(compareBy({ s -> order.indexOf(s.key).takeIf { it >= 0 } ?: order.size }, { it.name.lowercase() })).take(SEARCH_PLACES)
}

private const val SEARCH_PLACES = 3

/** The sources that failed to load and belong to [type] (or whose type is unknown because loading failed before any type was known). */
internal fun typeFailedSources(type: ContentType?, sources: List<CatalogSource>): List<CatalogSource> = sources.filter { it.error != null && (type == null || it.types.isEmpty() || type in it.types) }

/** The section [pin] points at, or null while its source's sections load. */
internal fun CatalogState.sectionOf(pin: ShelfPin): CatalogSection? = sources.firstOrNull { it.key == pin.sourceKey }?.sections?.firstOrNull { it.id == pin.sectionId }

internal fun CatalogState.shelfType(pin: ShelfPin, labels: Map<ShelfPin, ShelfLabel>): ContentType? = sectionOf(pin)?.type ?: labels[pin]?.type

/** The pins that show as shelves on [type]'s home, in order; a pin whose type is not known yet (not even from [labels]) is left out. */
internal fun CatalogState.shelvesOf(type: ContentType?, labels: Map<ShelfPin, ShelfLabel> = emptyMap()): List<ShelfPin> = pins.filter { shelfType(it, labels) == type }

// why: null pins means never edited, so the shelves last shown (labels) stand; sections are unlisted (null) and the state is loading.
internal fun provisionalCatalog(sources: List<BrowseSource>, pins: List<ShelfPin>?, labels: List<ShelfLabel>, hidden: Boolean): CatalogState {
    val keys = sources.map { it.key }.toSet()
    val shown = if (hidden) emptyList() else (pins ?: labels.map { it.pin }).filter { it.sourceKey in keys }
    val labelTypes = labels.filter { it.pin in shown }.groupBy({ it.pin.sourceKey }, { it.type })
    val catalog = sources.map { s -> CatalogSource(s.key, s.types + labelTypes[s.key].orEmpty().filterNotNull(), null, null) }
    val have = catalog.flatMap { it.types }.toSet()
    return CatalogState(catalog, BROWSE_TYPE_ORDER.filter { it in have }, shown, hidden, loading = true)
}

/** Every section of [type] across the sources, as pins: the ones to pin or manage. */
internal fun CatalogState.pinsOfType(type: ContentType): List<ShelfPin> = sources.flatMap { s -> s.sections.orEmpty().filter { it.type == type }.map { ShelfPin(s.key, it.id) } }

/**
 * The source keys a search from a type's home asks: [searchable] sources that offer [type] ([searchScope]); a source that is also in the catalog
 * is judged by the types its sections show, one that only searches by what it declares.
 */
internal fun homeScope(type: ContentType?, searchable: List<BrowseSource>, state: CatalogState?): List<String> = searchScope(type, searchable.map { s -> s.key to (state?.sources?.firstOrNull { it.key == s.key }?.types?.takeIf { it.isNotEmpty() } ?: s.types) })

/** How many rows of each source the grouped results show: all of them when one source is in scope, else the first few. */
internal fun rowsPerSource(sources: Int): Int = if (sources <= 1) Int.MAX_VALUE else 3

/**
 * The one change that turns [global] (every stored pin) into an order where [reordered] (the pins on screen, such as those of one type) is in its new order:
 * which pin moved and by how many places in [global], for `movePin`. Null when nothing moved.
 */
internal fun <T : Any> reorderBy(global: List<T>, reordered: List<T>): Pair<T, Int>? {
    val old = global.filter { it in reordered }
    val moved = old.firstOrNull { x -> old != reordered && old - x == reordered - x && old.indexOf(x) != reordered.indexOf(x) } ?: return null
    val rest = global - moved
    val to = reordered.indexOf(moved)
    val next = reordered.getOrNull(to + 1)
    val at = if (next != null) rest.indexOf(next) else rest.indexOf(reordered[to - 1]) + 1
    return moved to at - global.indexOf(moved)
}
