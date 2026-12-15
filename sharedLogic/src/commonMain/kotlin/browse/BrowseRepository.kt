package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExtensionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SettingsDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionIdFromSettingKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.hasUnsetServerSetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifestOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseCatalog
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseShelfLabelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseShelvesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SEARCH_KEY_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchCache
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchHistoryListPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchHistoryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceSuggestionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SuggestionsSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TitlesReload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.dedupe
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.interleave
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searchKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searchKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.withSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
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

/** [BrowseRepository] over the source calls and their page cache, the channels' distractions and autoload, the source order, the titles reload and the extension settings. */
public class RoomBrowseRepository(
    private val settings: SettingsDao,
    private val extensionDao: ExtensionDao,
    private val prefs: PrefStore,
    private val sourceCalls: SourceCalls,
    private val channels: ChannelRepository,
    private val mediaLinks: MediaLinkRepository,
    private val extensions: ExtensionRepository,
    private val titles: TitlesReload,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : BrowseRepository {

    override suspend fun search(source: String, query: String, cursor: String?, sourceId: String?): Page<Item> = sourceCalls.callSource(source, sourceId) { it.search(query, cursor) }

    override suspend fun sections(source: String, sourceId: String?): List<FeedSection> = sourceCalls.callSource(source, sourceId) { rt -> rt.feeds().ifEmpty { listOf(FeedSection("", "")) } }

    override suspend fun sectionPage(source: String, section: String, cursor: String?, sourceId: String?): Page<Item> = sourceCalls.callSource(source, sourceId) { it.feed(cursor, section.ifEmpty { null }) }

    // shortcut: results are not streamed, so one slow source holds the page until its call timeout
    override suspend fun searchAll(query: String, sources: List<String>, cursors: Map<String, String>?): SearchPage {
        val targets = if (cursors == null) sources.map { it to null } else sources.filter { it in cursors }.map { it to cursors[it] }
        val results = fetchSearch(query, targets)
        val items = mergeSearch(results.map { r -> r.key to r.items.map { SourcedItem(r.source, it, r.sourceId) } })
        return SearchPage(
            items,
            results.mapNotNull { r -> r.cursor?.let { r.key to it } }.toMap(),
            results.mapNotNull { r -> r.error?.let { r.key to it } }.toMap(),
        )
    }

    override suspend fun searchScoped(cache: SearchCache, query: String, sources: List<String>, more: Boolean): SearchPage = searchScopedWith(::fetchSearch, cache, query, sources, more)

    override fun catalog(scope: CoroutineScope): BrowseCatalog = BrowseCatalog(
        scope,
        // why: a reopened Browse, after a restart or on a synced device, shows what was fetched lately instead of asking the source again (docs/network.md)
        { key -> sourceCalls.cachedOrFetch(CacheEntry.exploreSections(key)) { parseSourceKey(key).let { (e, s) -> sections(e, s) } } },
        { key, section, cursor ->
            val fetch = suspend { parseSourceKey(key).let { (e, s) -> sectionPage(e, section, cursor, s) } }
            if (cursor != null) fetch() else sourceCalls.cachedOrFetch(CacheEntry.explorePage(key, section)) { fetch() }
        },
        channels.distractions(),
        channels.autoload(AutoloadList.EXPLORE),
        channels::sourceBusy,
        mediaLinks.sourceOrder(),
        prefs.pref(BrowseShelvesPref),
        { prefs.set(BrowseShelvesPref, it) },
        prefs.pref(BrowseShelfLabelsPref),
        { prefs.set(BrowseShelfLabelsPref, it) },
        titles.changed,
        combine(extensions.installed(), prefs.prefRows.filterNotNull()) { exts, rows ->
            exts.mapNotNull { ext ->
                val m = runCatching { ext.parsedManifest() }.getOrNull() ?: return@mapNotNull null
                ext.id.takeIf { hasUnsetServerSetting(m, rows) }
            }.toSet()
        }.distinctUntilChanged(),
        extensionSettingsChanged(),
    )

    override fun searchSession(scope: CoroutineScope): SearchSession = SearchSession(scope, SearchCache(clock), { c, q, s, m -> searchScoped(c, q, s, m) }, channels.distractions(), channels.autoload(AutoloadList.SEARCH), channels::sourceBusy, ::recordSearch)

    override suspend fun suggestions(source: String, query: String): List<String> {
        val (ext, sid) = parseSourceKey(source)
        return sourceCalls.callSource(ext, sid) { it.suggestions(query) }
    }

    override fun suggestionsSession(scope: CoroutineScope): SuggestionsSession = SuggestionsSession(scope, searchHistory(), prefs.pref(SourceSuggestionsPref), { s, q -> suggestions(s, q) }, channels::sourceBusy)

    override fun searchHistory(): Flow<List<String>> = combine(prefs.pref(SearchHistoryPref), prefs.pref(SearchHistoryListPref)) { on, list -> if (on) list else emptyList() }

    override suspend fun recordSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty() || !prefs.prefValue(SearchHistoryPref)) return
        prefs.set(SearchHistoryListPref, withSearch(prefs.prefValue(SearchHistoryListPref), q))
    }

    override suspend fun removeSearch(query: String) {
        prefs.set(SearchHistoryListPref, prefs.prefValue(SearchHistoryListPref).filterNot { it == query })
    }

    override suspend fun clearSearchHistory(): Unit = prefs.set(SearchHistoryListPref, emptyList())

    override fun searchKeyOverrides(): Flow<Map<String, String>> = settings.observePrefix(SEARCH_KEY_PREFIX).map { rows ->
        rows.filter { it.key.startsWith(SEARCH_KEY_PREFIX) }.associate { it.key.removePrefix(SEARCH_KEY_PREFIX) to it.value }
    }

    /** One parallel search call per target (source key to cursor); a failure is caught per source. */
    private suspend fun fetchSearch(query: String, targets: List<Pair<String, String?>>): List<SourceResult> = coroutineScope {
        targets.map { (s, c) ->
            async {
                val (ext, sid) = parseSourceKey(s)
                try {
                    val page = search(ext, query, c, sid)
                    SourceResult(s, ext, sid, page.items, page.nextCursor, null)
                } catch (e: CancellationException) {
                    throw e
                } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                    // why: the failure is reported, never fatal here; CancellationException is rethrown above
                    SourceResult(s, ext, sid, emptyList(), null, e.errorText())
                }
            }
        }.awaitAll()
    }

    /**
     * Interleaves the lists (source key to items) in the given order and de-duplicates by (id space, id).
     * With [shown], the merge only adds to it: [shown] keeps its order and the items it lacks follow.
     */
    private suspend fun mergeSearch(lists: List<Pair<String, List<SourcedItem>>>, shown: List<SourcedItem> = emptyList()): List<SourcedItem> {
        val spaces = lists.map { parseSourceKey(it.first).first }.distinct().associateWith { extensionDao.installed(it)?.manifestOrNull()?.idSpace ?: it }
        val id = { i: SourcedItem -> (spaces[i.source] ?: i.source) to i.item.id }
        val merged = dedupe(interleave(lists.map { it.second }), id)
        if (shown.isEmpty()) return merged
        val known = shown.mapTo(HashSet(), id)
        return shown + merged.filter { id(it) !in known }
    }

    /** [searchScoped] with [fetch] in place of the sources, so a test can stand in for them. */
    internal suspend fun searchScopedWith(
        fetch: suspend (query: String, targets: List<Pair<String, String?>>) -> List<SourceResult>,
        cache: SearchCache,
        query: String,
        sources: List<String>,
        more: Boolean,
    ): SearchPage {
        val results = if (more) {
            fetch(query, sources.mapNotNull { s -> cache.entry(query, s)?.nextCursor?.let { s to it } })
        } else {
            val stale = sources.filter { !cache.isFresh(query, it) }
            stale.forEach { cache.remove(query, it) }
            fetch(query, stale.map { it to null })
        }
        for (r in results) {
            if (r.error != null) continue
            val items = r.items.map { SourcedItem(r.source, it, r.sourceId) }
            val e = cache.entry(query, r.key)
            if (more && e != null) {
                e.items += items
                e.nextCursor = r.cursor
            } else {
                cache.put(query, r.key, items, r.cursor)
            }
        }
        val held = sources.mapNotNull { s -> cache.entry(query, s)?.let { s to it } }
        val items = mergeSearch(held.map { (s, e) -> s to e.items }, if (more) cache.merged(query, sources) else emptyList())
        cache.putMerged(query, sources, items)
        return SearchPage(
            items,
            held.mapNotNull { (s, e) -> e.nextCursor?.let { s to it } }.toMap(),
            results.mapNotNull { r -> r.error?.let { r.key to it } }.toMap(),
        )
    }

    /** Emits an extension id whenever any of its extension settings, secrets, or user grants change after the initial state. */
    internal fun extensionSettingsChanged(): Flow<String> = flow {
        var previous: Map<String, Map<String, String>>? = null
        combine(prefs.prefRows.filterNotNull(), extensions.grants()) { rows, grantList ->
            val byExtension = mutableMapOf<String, MutableMap<String, String>>()
            rows.forEach { (key, value) ->
                val ext = extensionIdFromSettingKey(key) ?: return@forEach
                byExtension.getOrPut(ext) { mutableMapOf() }[key] = value
            }
            grantList.groupBy { it.extensionId }.forEach { (ext, list) ->
                byExtension.getOrPut(ext) { mutableMapOf() }["grants"] = list.map { it.domain }.sorted().joinToString("\n")
            }
            byExtension.toMap()
        }.collect { current ->
            val prev = previous
            previous = current
            if (prev == null) return@collect
            (prev.keys + current.keys).forEach { ext ->
                if (prev[ext] != current[ext]) emit(ext)
            }
        }
    }
}
