package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SourceOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.page
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Browse and search (docs/ui.md): the sources' own pages (search results, feed sections, search suggestions) as Browse and the
 * media link picker read them, the Browse catalog and its pinned shelves, and the search history and search keys kept on the device.
 */
public interface BrowseRepository {
    /** One page of [source]'s search results for [query]; [sourceId] picks one of the extension's sources. */
    public suspend fun search(source: String, query: String, cursor: String? = null, sourceId: String? = null): Page<Item>

    /** The source's feed sections; one unnamed section (id "") for an extension without them (API 1.0-1.4). */
    public suspend fun sections(source: String, sourceId: String? = null): List<FeedSection>

    /** One page of the feed section [section] of [source] (one of [sections]); an empty [section] is an extension's only feed. */
    public suspend fun sectionPage(source: String, section: String, cursor: String? = null, sourceId: String? = null): Page<Item>

    /** What [source] says of its item [itemId], for a page of the item's own; throws when the source fails. */
    public suspend fun detail(source: String, itemId: String, sourceId: String? = null): Detail

    /**
     * Searches [sources] (source keys; a plain extension id is one) in parallel. [cursors] null = first page from every source; otherwise only the sources in [cursors], each from its cursor.
     * Results are interleaved in [sources] order and de-duplicated by (id space, id): the first source to list an id keeps the spot,
     * and a more specific type (e.g. music) from a later one replaces a plain video.
     */
    public suspend fun searchAll(query: String, sources: List<String>, cursors: Map<String, String>? = null): SearchPage

    /**
     * [searchAll] through [cache]. [more] false: fetches the first page only for [sources] not fresh in [cache], stores the successes, and returns every
     * source's cached items merged (interleaved in [sources] order, de-duplicated like searchAll), their cursors, and this round's failures.
     * [more] true: fetches the next page of each source in [sources] whose entry has a cursor, appends it to that entry (its time stays), and returns
     * the last merge with the new items after it, so the results already on screen keep their places.
     */
    public suspend fun searchScoped(cache: SearchCache, query: String, sources: List<String>, more: Boolean = false): SearchPage

    /** A [BrowseCatalog] over the library's sources in [SourceOrderPref]'s order, caching sections and first pages as Explore did (docs/network.md) and keeping the pins ([shelfPins]). */
    public fun catalog(scope: CoroutineScope): BrowseCatalog

    /** The pinned shelves, those of sources that sync and those that stay on this device; null until the user first edits them ([BrowseShelvesPref]). */
    public fun shelfPins(): StateFlow<List<ShelfPin>?>

    /** The keys of the pinned sources, those that sync and those that stay on this device ([BrowseSourcePinsPref]). */
    public fun sourcePins(): StateFlow<List<String>>

    /** Changes [sourcePins] from what is stored now. */
    public suspend fun editSourcePins(change: (List<String>) -> List<String>)

    /** A search over [searchScoped] with its own cache, recording each submitted query in the search history. */
    public fun searchSession(scope: CoroutineScope): SearchSession

    /** [source]: a source key. Empty for an extension without `suggestions` (before API 1.20.0). */
    public suspend fun suggestions(source: String, query: String): List<String>

    /** The search field's suggestions: the search history and, while [SourceSuggestionsPref] is on, the sources' [suggestions]. */
    public fun suggestionsSession(scope: CoroutineScope): SuggestionsSession

    /** Newest first; empty while [SearchHistoryPref] is off, though the stored entries stay until cleared. */
    public fun searchHistory(): Flow<List<String>>

    /** [query] (trimmed) moves to the top; a case-only variant of it is replaced. Ignored while [SearchHistoryPref] is off. */
    public suspend fun recordSearch(query: String)

    public suspend fun removeSearch(query: String)

    public suspend fun clearSearchHistory()

    /** The search keys the user set (source key to key), from [searchKeyPref]'s rows; [searchKeys] fills in the rest. */
    public fun searchKeyOverrides(): Flow<Map<String, String>>
}

/**
 * Makes a search tell its results as they come. [shown] is what is on screen, which keeps its places: the page is only ever added to, in the order the sources come
 * in, and an id two sources list keeps the copy that came first. [tell] gets what there is so far, cached results first, each time sources answer, with the keys
 * of the sources that answered or failed this round. Nothing is told while there is no result, and failures come along with the results.
 */
internal class SearchParts(val shown: MergedSearch, val tell: (page: SearchPage, answered: Set<String>) -> Unit)
