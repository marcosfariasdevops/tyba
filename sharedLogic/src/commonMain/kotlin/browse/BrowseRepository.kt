package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SourceOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.titles.TitlesReload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.toList
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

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

/** Asks each target (source key to cursor) for the query, tells each answer as it comes and returns after the last. */
internal typealias SearchFetch = suspend (query: String, targets: List<Pair<String, String?>>, answer: (SourceResult) -> Unit) -> Unit

/**
 * Makes a search tell its results as they come. [shown] is what is on screen, which keeps its places: the page is only ever added to, in the order the sources come
 * in, and an id two sources list keeps the copy that came first. [tell] gets what there is so far, cached results first, each time sources answer, with the keys
 * of the sources that answered or failed this round. Nothing is told while there is no result, and failures come along with the results.
 */
internal class SearchParts(val shown: MergedSearch, val tell: (page: SearchPage, answered: Set<String>) -> Unit)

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
    // why: a source that keeps nothing is one the person chose on this device, and its key says which (docs/telegram.md)
    private val pins = BrowsePins(prefs, sourceCalls::keepsPages)

    override fun shelfPins(): StateFlow<List<ShelfPin>?> = pins.shelvesState()

    override fun sourcePins(): StateFlow<List<String>> = pins.sourcesState()

    override suspend fun editSourcePins(change: (List<String>) -> List<String>): Unit = pins.editSources(change)

    override suspend fun search(source: String, query: String, cursor: String?, sourceId: String?): Page<Item> = sourceCalls.callSource(source, sourceId) { it.search(query, cursor) }

    override suspend fun sections(source: String, sourceId: String?): List<FeedSection> = sourceCalls.callSource(source, sourceId) { rt -> rt.feeds().ifEmpty { listOf(FeedSection("", "")) } }

    override suspend fun sectionPage(source: String, section: String, cursor: String?, sourceId: String?): Page<Item> = sourceCalls.callSource(source, sourceId) { it.feed(cursor, section.ifEmpty { null }) }

    override suspend fun detail(source: String, itemId: String, sourceId: String?): Detail = sourceCalls.callSource(source, sourceId) { it.detail(itemId) }

    // shortcut: one slow source holds the page until its call timeout; a screen searches through searchScoped, which tells what came in
    override suspend fun searchAll(query: String, sources: List<String>, cursors: Map<String, String>?): SearchPage {
        val targets = if (cursors == null) sources.map { it to null } else sources.filter { it in cursors }.map { it to cursors[it] }
        val answers = coroutineScope { answers(::fetchSearch, query, targets).toList() }.associateBy { it.key }
        val results = targets.mapNotNull { answers[it.first] }
        val merge = SearchMerge(MergedSearch(), ::idSpaceOf).apply { add(results.map { r -> r.key to r.sourced() }) }.merged
        return SearchPage(
            merge.items,
            results.mapNotNull { r -> r.cursor?.let { r.key to it } }.toMap(),
            results.mapNotNull { r -> r.error?.let { r.key to it } }.toMap(),
            results.mapNotNull { r -> r.errorCause?.let { r.key to it } }.toMap(),
            merge.groups,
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
        prefs.pref(autoloadPref(AutoloadList.EXPLORE)),
        channels::sourceBusy,
        mediaLinks.sourceOrder(),
        pins.shelves,
        pins::setShelves,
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

    override fun searchSession(scope: CoroutineScope): SearchSession = SearchSession(scope, SearchCache(clock), { c, q, s, m, parts -> searchScopedWith(::fetchSearch, c, q, s, m, parts) }, channels.distractions(), prefs.pref(autoloadPref(AutoloadList.SEARCH)), channels::sourceBusy, ::recordSearch)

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

    /** One parallel search call per target (source key to cursor), each told to [answer] as it ends; a failure is caught per source. */
    private suspend fun fetchSearch(query: String, targets: List<Pair<String, String?>>, answer: (SourceResult) -> Unit): Unit = coroutineScope {
        for ((s, c) in targets) {
            launch {
                val (ext, sid) = parseSourceKey(s)
                answer(
                    runCatchingExceptions {
                        val page = search(ext, query, c, sid)
                        SourceResult(s, ext, sid, page.items, page.nextCursor, null)
                    }.getOrElse { e ->
                        SourceResult(s, ext, sid, emptyList(), null, e.errorText(), e)
                    },
                )
            }
        }
    }

    private suspend fun idSpaceOf(source: String): String = extensionDao.installed(source)?.manifestOrNull()?.idSpace ?: source

    /** The answers of [fetch] as they come, until it returns. */
    private fun CoroutineScope.answers(fetch: SearchFetch, query: String, targets: List<Pair<String, String?>>): ReceiveChannel<SourceResult> {
        val answers = Channel<SourceResult>(Channel.UNLIMITED)
        launch {
            fetch(query, targets) { answers.trySend(it) }
            answers.close()
        }
        return answers
    }

    /** [searchScoped] with [fetch] in place of the sources, so a test can stand in for them; with [parts] it tells its results as they come. */
    internal suspend fun searchScopedWith(
        fetch: SearchFetch,
        cache: SearchCache,
        query: String,
        sources: List<String>,
        more: Boolean,
        parts: SearchParts? = null,
    ): SearchPage = coroutineScope {
        val round = SearchRound(cache, query, sources, more, parts?.shown, ::idSpaceOf)
        val tell = { round.page().let { if (it.items.isNotEmpty()) parts?.tell(it, round.answered) } }
        if (parts != null && !more && round.targets.isNotEmpty()) {
            round.listHeld()
            tell()
        }
        val answers = answers(fetch, query, round.targets)
        // why: with many sources these reads are the longest part of listing an answer, and nothing has answered yet
        round.prepare()
        for (first in answers) {
            // why: answers that wait together are one step for the screen
            val batch = generateSequence(first) { answers.tryReceive().getOrNull() }.toList()
            batch.forEach(round::store)
            if (parts == null) continue
            round.list(batch)
            tell()
        }
        // why: not only what this round listed, as one that it replaced may have stored an answer it did not get to tell
        round.listHeld()
        round.page()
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
