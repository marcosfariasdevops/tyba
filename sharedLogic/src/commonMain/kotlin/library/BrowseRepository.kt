package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.hasUnsetServerSetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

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

    /** A [BrowseCatalog] over the library's sources in [SourceOrderPref]'s order, caching sections and first pages as Explore did (docs/network.md) and keeping the pins in [BrowseShelvesPref]. */
    public fun catalog(scope: CoroutineScope): BrowseCatalog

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

// why: takes Library for what is not Browse's own: the extension calls, the page cache, the distractions, autoload and source order prefs, and the titles queue
internal class RoomBrowseRepository(private val library: Library) : BrowseRepository {
    private val db get() = library.db

    override suspend fun search(source: String, query: String, cursor: String?, sourceId: String?): Page<Item> = library.callSource(source, sourceId) { it.search(query, cursor) }

    override suspend fun sections(source: String, sourceId: String?): List<FeedSection> = library.callSource(source, sourceId) { rt -> rt.feeds().ifEmpty { listOf(FeedSection("", "")) } }

    override suspend fun sectionPage(source: String, section: String, cursor: String?, sourceId: String?): Page<Item> = library.callSource(source, sourceId) { it.feed(cursor, section.ifEmpty { null }) }

    // shortcut: results are not streamed, so one slow source holds the page until its call timeout
    override suspend fun searchAll(query: String, sources: List<String>, cursors: Map<String, String>?): SearchPage {
        val targets = if (cursors == null) sources.map { it to null } else sources.filter { it in cursors }.map { it to cursors[it] }
        val results = library.fetchSearch(query, targets)
        val items = library.mergeSearch(results.map { r -> r.key to r.items.map { SourcedItem(r.source, it, r.sourceId) } })
        return SearchPage(
            items,
            results.mapNotNull { r -> r.cursor?.let { r.key to it } }.toMap(),
            results.mapNotNull { r -> r.error?.let { r.key to it } }.toMap(),
        )
    }

    override suspend fun searchScoped(cache: SearchCache, query: String, sources: List<String>, more: Boolean): SearchPage = library.searchScopedWith(library::fetchSearch, cache, query, sources, more)

    override fun catalog(scope: CoroutineScope): BrowseCatalog = BrowseCatalog(
        scope,
        // why: a reopened Browse, after a restart or on a synced device, shows what was fetched lately instead of asking the source again (docs/network.md)
        { key -> library.cachedOrFetch(CacheEntry.exploreSections(key)) { parseSourceKey(key).let { (e, s) -> sections(e, s) } } },
        { key, section, cursor ->
            val fetch = suspend { parseSourceKey(key).let { (e, s) -> sectionPage(e, section, cursor, s) } }
            if (cursor != null) fetch() else library.cachedOrFetch(CacheEntry.explorePage(key, section)) { fetch() }
        },
        library.channels.distractions(),
        library.channels.autoload(AutoloadList.EXPLORE),
        library.channels::sourceBusy,
        library.mediaLinkRepository.sourceOrder(),
        library.pref(BrowseShelvesPref),
        { library.set(BrowseShelvesPref, it) },
        library.pref(BrowseShelfLabelsPref),
        { library.set(BrowseShelfLabelsPref, it) },
        library.titlesChanged,
        combine(library.extensions.installed(), library.prefRows.filterNotNull()) { exts, rows ->
            exts.mapNotNull { ext ->
                val m = runCatching { ext.parsedManifest() }.getOrNull() ?: return@mapNotNull null
                ext.id.takeIf { hasUnsetServerSetting(m, rows) }
            }.toSet()
        }.distinctUntilChanged(),
        library.extensionSettingsChanged(),
    )

    override fun searchSession(scope: CoroutineScope): SearchSession = SearchSession(scope, SearchCache(library.clock), { c, q, s, m -> searchScoped(c, q, s, m) }, library.channels.distractions(), library.channels.autoload(AutoloadList.SEARCH), library.channels::sourceBusy, ::recordSearch)

    override suspend fun suggestions(source: String, query: String): List<String> {
        val (ext, sid) = parseSourceKey(source)
        return library.callSource(ext, sid) { it.suggestions(query) }
    }

    override fun suggestionsSession(scope: CoroutineScope): SuggestionsSession = SuggestionsSession(scope, searchHistory(), library.pref(SourceSuggestionsPref), { s, q -> suggestions(s, q) }, library.channels::sourceBusy)

    override fun searchHistory(): Flow<List<String>> = combine(library.pref(SearchHistoryPref), library.pref(SearchHistoryListPref)) { on, list -> if (on) list else emptyList() }

    override suspend fun recordSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty() || !library.prefValue(SearchHistoryPref)) return
        library.set(SearchHistoryListPref, withSearch(library.prefValue(SearchHistoryListPref), q))
    }

    override suspend fun removeSearch(query: String) {
        library.set(SearchHistoryListPref, library.prefValue(SearchHistoryListPref).filterNot { it == query })
    }

    override suspend fun clearSearchHistory(): Unit = library.set(SearchHistoryListPref, emptyList())

    override fun searchKeyOverrides(): Flow<Map<String, String>> = db.settings().observePrefix(SEARCH_KEY_PREFIX).map { rows ->
        rows.filter { it.key.startsWith(SEARCH_KEY_PREFIX) }.associate { it.key.removePrefix(SEARCH_KEY_PREFIX) to it.value }
    }
}
