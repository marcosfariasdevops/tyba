package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BROWSE_TYPE_ORDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CatalogSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CatalogSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CatalogState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searchScope
import io.gitlab.marcosfariasdev.tyba.sharedui.key
import io.gitlab.marcosfariasdev.tyba.sharedui.show
import io.gitlab.marcosfariasdev.tyba.sharedui.shows

/** Where Browse's content and search are: a type's home, or one source's page (docs/library.md). */
internal sealed interface BrowsePlace {
    data object Home : BrowsePlace
    data class Source(val key: String) : BrowsePlace
}

/** The type Browse shows: the [stored] one when a source still offers it, else the first of [types]. */
internal fun pickedType(types: List<ContentType>, stored: ContentType?): ContentType? = stored?.takeIf { it in types } ?: types.firstOrNull()

/** The sources a type's home lists as tiles: those that offer [type]. */
internal fun typeSources(type: ContentType?, sources: List<CatalogSource>): List<CatalogSource> = if (type == null) emptyList() else sources.filter { type in it.types }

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

/** The keys the search asks: the one a typed key prefix chose ([only]), else every searchable source after "Search everywhere" ([widened]), else the place's own. */
internal fun searchedKeys(only: String?, widened: Boolean, place: List<String>, everything: List<String>): List<String> = only?.let(::listOf) ?: if (widened) everything else place

/** How many rows of each source the grouped results show: all of them when one source is in scope, else the first few. */
internal fun rowsPerSource(sources: Int): Int = if (sources <= 1) Int.MAX_VALUE else 3

// why: a page with a single pinned section shows two rows so it fills the page; else one each.
internal fun shelfRows(pinCount: Int): Int = if (pinCount == 1) 2 else 1

/**
 * The one change that turns [global] (every stored pin) into an order where [reordered] (the pins of one type) is in its new order:
 * which pin moved and by how many places in [global], for the catalog's `movePin`. Null when nothing moved.
 */
internal fun reorderBy(global: List<ShelfPin>, reordered: List<ShelfPin>): Pair<ShelfPin, Int>? {
    val old = global.filter { it in reordered }
    val moved = old.firstOrNull { x -> old != reordered && old - x == reordered - x && old.indexOf(x) != reordered.indexOf(x) } ?: return null
    val rest = global - moved
    val to = reordered.indexOf(moved)
    val next = reordered.getOrNull(to + 1)
    val at = if (next != null) rest.indexOf(next) else rest.indexOf(reordered[to - 1]) + 1
    return moved to at - global.indexOf(moved)
}
