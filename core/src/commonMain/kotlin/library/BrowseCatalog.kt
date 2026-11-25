package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** A page of a feed as loaded so far; [items] are already filtered by Distractions when a session hands it out. */
public data class FeedState(
    val items: List<SourcedItem> = emptyList(),
    val cursor: String? = null,
    val loading: Boolean = true,
    val error: String? = null,
    /** Items fetched so far, before Distractions hide any; the Load more footer counts these. */
    val loaded: Int = items.size,
)

/** One section of a source: [type] is what its items are, or null while it cannot be told yet. */
public data class CatalogSection(val id: String, val title: String, val type: ContentType?)

/**
 * One source in Browse: [types] are the ones it declares, else those of its sections; [sections] is null while they load or when they failed, and [error] says why.
 */
public data class CatalogSource(val key: String, val types: Set<ContentType>, val sections: List<CatalogSection>?, val error: String?)

/**
 * What Browse shows. [types]: [BROWSE_TYPE_ORDER] filtered to the types any source has. [pins]: the shelves in order, the stored ones or each source's first section;
 * a pin whose source or section is gone is left out of the view, not of storage. [hidden]: Explore feeds are turned off in Settings → Distractions, so nothing loads
 * and sources are listed by key and declared types only (search still needs them).
 */
public data class CatalogState(
    val sources: List<CatalogSource>,
    val types: List<ContentType>,
    val pins: List<ShelfPin>,
    val hidden: Boolean,
    /** A list of sections or a first page is still asked for or waiting its turn; until it ends, an empty Browse is not yet known to be empty. */
    val loading: Boolean = false,
)

/** One section's feed, already filtered by Distractions, paged in as the list nears its end. */
public interface SectionFeed : PagedList {
    public val state: StateFlow<FeedState>
}

/** How many lists of sections and first pages Browse asks for at once, in all and of one source. */
internal const val CATALOG_LOADS: Int = 4
internal const val CATALOG_LOADS_PER_SOURCE: Int = 2

/**
 * Browse's catalog: the sources' sections, their content types, the pinned shelves and a paged feed per section. Not thread-safe: call from one dispatcher (the UI's).
 * Loads wait their turn: at most [CATALOG_LOADS] at once and [CATALOG_LOADS_PER_SOURCE] of one source, lists of sections and the pages on screen before the pages
 * that only tell a section's type, each group in source order.
 */
public class BrowseCatalog internal constructor(
    private val scope: CoroutineScope,
    private val loadSections: suspend (sourceKey: String) -> List<FeedSection>,
    private val loadPage: suspend (sourceKey: String, sectionId: String, cursor: String?) -> Page<Item>,
    distractions: Flow<Distractions> = flowOf(Distractions()),
    private val autoload: Flow<Boolean> = flowOf(true),
    private val sourceBusy: (String) -> Boolean = { false },
    order: Flow<List<String>> = flowOf(emptyList()),
    pins: Flow<List<ShelfPin>?> = flowOf(null),
    private val savePins: suspend (List<ShelfPin>) -> Unit = {},
) {
    private var given: List<BrowseSource> = emptyList()
    private var rank: List<String> = emptyList()
    private var shown: List<BrowseSource> = emptyList()
    private var dist: Distractions? = null
    private var pinsRead = false
    private var stored: List<ShelfPin>? = null

    private val sections = HashMap<String, Result<List<FeedSection>>>()
    private val sectionsStarted = HashSet<String>()
    private val sectionsQueued = LinkedHashSet<String>()
    private val pagesQueued = LinkedHashSet<Pair<String, String>>()
    private val inFlight = HashMap<String, Int>()
    private var shownPins: Set<Pair<String, String>> = emptySet()
    private val firsts = HashMap<Pair<String, String>, FeedState>()
    private val wanted = LinkedHashSet<Pair<String, String>>()
    private val shelfFlows = HashMap<Pair<String, String>, MutableStateFlow<FeedState>>()
    private val feedsOpen = HashMap<Pair<String, String>, OpenFeed>()
    private val flow = MutableStateFlow<CatalogState?>(null)

    /** Null until [show] gets sources and Distractions and the stored pins have been read. */
    public val state: StateFlow<CatalogState?> = flow.asStateFlow()

    init {
        // why: first, so the first loads already follow the user's source order
        scope.launch { order.collect { rank = it; reorder() } }
        scope.launch { distractions.collect { dist = it; publishAll(); update() } }
        scope.launch { pins.collect { stored = it; pinsRead = true; update() } }
    }

    /** [sources]: the sources with feeds; they are listed and loaded in the source order (extension ids) the catalog was given, the rest after in this order. Loads each one's sections once; a section whose type cannot be told without items loads its first page. */
    public fun show(sources: List<BrowseSource>) {
        given = sources
        reorder()
    }

    private fun reorder() {
        shown = given.sortedBy { s -> rank.indexOf(s.extensionId).takeIf { it >= 0 } ?: Int.MAX_VALUE }
        update()
    }

    /** [pin]'s section: its first page, loaded when first asked (the page that told its type is not fetched again). */
    public fun shelf(pin: ShelfPin): StateFlow<FeedState> {
        val key = pin.sourceKey to pin.sectionId
        val f = shelfFlows.getOrPut(key) { MutableStateFlow(view(firsts[key])) }
        if (wanted.add(key)) update()
        return f.asStateFlow()
    }

    /** The paged feed of section [sectionId] of [sourceKey]; the same one on every call. */
    public fun section(sourceKey: String, sectionId: String): SectionFeed {
        val key = sourceKey to sectionId
        feedsOpen[key]?.let { return it }
        val feed = OpenFeed(key)
        feedsOpen[key] = feed
        wanted.add(key)
        update()
        return feed
    }

    /** Pins [pin], or unpins it. The first edit stores the pins in effect (each source's first section) plus the change. */
    public suspend fun togglePin(pin: ShelfPin): Unit = edit { it.togglePin(pin) }

    /** Moves [pin] by [by] places in the stored order (negative: earlier). */
    public suspend fun movePin(pin: ShelfPin, by: Int): Unit = edit { it.movePin(pin, by) }

    private suspend fun edit(change: (List<ShelfPin>) -> List<ShelfPin>) {
        val next = change(stored ?: defaults())
        stored = next
        savePins(next)
        update()
    }

    private fun loadedSections(): List<Pair<String, List<FeedSection>>> =
        shown.mapNotNull { s -> sections[s.key]?.getOrNull()?.let { s.key to it } }

    private fun defaults(): List<ShelfPin> = defaultPins(loadedSections())

    private fun startSections(source: String) {
        if (sectionsStarted.add(source)) sectionsQueued += source
    }

    // why: update() runs after every load ends; asking a failed page again from there retried it at once, forever, and kept every other load waiting
    private fun loadFirst(key: Pair<String, String>, retry: Boolean = false) {
        val prev = firsts[key]
        if (prev != null && (prev.loading || prev.error == null || !retry)) return
        firsts[key] = FeedState()
        pagesQueued += key
    }

    // why: every untyped section is asked for its first page, dozens at once with a few sources; unbounded they starved the pages on screen and left Browse blank
    private fun pump() {
        while (inFlight.values.sum() < CATALOG_LOADS) {
            val order = shown.map { it.key }.filter { (inFlight[it] ?: 0) < CATALOG_LOADS_PER_SOURCE }
            val urgent = wanted + shownPins
            val source = order.firstOrNull { it in sectionsQueued }
            val page = if (source != null) null else order.firstNotNullOfOrNull { s -> pagesQueued.firstOrNull { it.first == s && it in urgent } }
                ?: order.firstNotNullOfOrNull { s -> pagesQueued.firstOrNull { it.first == s } }
            when {
                source != null -> { sectionsQueued -= source; launchLoad(source) { fetchSections(source) } }
                page != null -> { pagesQueued -= page; launchLoad(page.first) { fetchFirst(page) } }
                else -> return
            }
        }
    }

    private fun launchLoad(source: String, load: suspend () -> Unit) {
        inFlight[source] = (inFlight[source] ?: 0) + 1
        scope.launch {
            try {
                load()
            } finally {
                inFlight[source] = inFlight.getValue(source) - 1
            }
            update()
        }
    }

    private suspend fun fetchSections(source: String) {
        sections[source] = try {
            Result.success(loadSections(source))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun fetchFirst(key: Pair<String, String>) {
        val (source, section) = key
        val (ext, sid) = parseSourceKey(source)
        firsts[key] = try {
            val page = loadPage(source, section, null)
            val items = page.items.map { SourcedItem(ext, it, sid) }
            FeedState(items, page.nextCursor?.takeIf { items.isNotEmpty() }, loading = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FeedState(loading = false, error = e.errorText())
        }
        publish(key)
    }

    private fun view(f: FeedState?): FeedState {
        val d = dist
        return when {
            d?.hideExploreFeeds == true -> FeedState(loading = false)
            f == null || d == null -> FeedState()
            else -> f.copy(items = f.items.filterNot { d.hides(Surface.EXPLORE, it.item.candidate(it.key)) }, loaded = f.items.size)
        }
    }

    private fun publish(key: Pair<String, String>) {
        shelfFlows[key]?.value = view(firsts[key])
        feedsOpen[key]?.sync()
    }

    private fun publishAll() {
        shelfFlows.keys.forEach { shelfFlows[it]!!.value = view(firsts[it]) }
        feedsOpen.values.forEach { it.publish() }
    }

    private fun update() {
        val d = dist
        if (shown.isEmpty() || d == null || !pinsRead) { flow.value = null; return }
        if (d.hideExploreFeeds) {
            flow.value = CatalogState(shown.map { CatalogSource(it.key, it.types, null, null) }, typesOf(shown.map { it.types }), emptyList(), hidden = true)
            return
        }
        shown.forEach { startSections(it.key) }
        // why: a section whose type no declaration tells is told by its first page, the same page its shelf shows
        shown.forEach { s ->
            sections[s.key]?.getOrNull()?.forEach { sec -> if (sectionType(sec.type, s.types, null) == null) loadFirst(s.key to sec.id) }
        }
        wanted.forEach(::loadFirst)
        val catalog = shown.map { s ->
            val res = sections[s.key]
            val list = res?.getOrNull()?.map { sec ->
                val page = firsts[s.key to sec.id]?.takeIf { !it.loading && it.error == null }?.items?.map { it.item }
                CatalogSection(sec.id, sec.title, sectionType(sec.type, s.types, page))
            }
            CatalogSource(s.key, sourceTypes(s.types, list.orEmpty().map { it.type }), list, res?.exceptionOrNull()?.errorText())
        }
        val byKey = catalog.associateBy { it.key }
        val pins = (stored ?: defaults()).filter { p ->
            val src = byKey[p.sourceKey] ?: return@filter false
            src.sections == null || src.sections.any { it.id == p.sectionId }
        }
        shownPins = pins.mapTo(HashSet()) { it.sourceKey to it.sectionId }
        pump()
        val keys = shown.map { it.key }.toSet()
        val loading = sectionsQueued.any { it in keys } || pagesQueued.any { it.first in keys } || inFlight.any { it.key in keys && it.value > 0 }
        flow.value = CatalogState(catalog, typesOf(catalog.map { it.types }), pins, hidden = false, loading = loading)
        feedsOpen.values.forEach { it.publish() }
    }

    private fun typesOf(sets: List<Set<ContentType>>): List<ContentType> = BROWSE_TYPE_ORDER.filter { t -> sets.any { t in it } }

    private inner class OpenFeed(private val key: Pair<String, String>) : SectionFeed {
        private var raw: FeedState? = null
        private var paged = false
        private val flow = MutableStateFlow(view(null))
        private val puller = PagePuller(scope, autoload, { sourceBusy(key.first) }, pull = ::more)

        override val state: StateFlow<FeedState> = flow.asStateFlow()
        override val end: StateFlow<ListEnd> get() = puller.end
        override val loaded: StateFlow<Int> get() = puller.loaded
        override fun nearEnd(): Unit = puller.nearEnd()
        override fun loadMore(): Unit = puller.loadMore()

        init { sync() }

        fun sync() {
            if (!paged) raw = firsts[key]
            publish()
        }

        fun publish() {
            flow.value = view(raw)
            val r = raw
            val off = dist?.hideExploreFeeds != false || r == null
            puller.update(!off && r?.cursor != null, !off && r?.loading == true, if (off) 0 else r?.items?.size ?: 0)
        }

        private fun more() {
            val r = raw
            if (r == null || (!paged && r.error != null && r.items.isEmpty())) { loadFirst(key, retry = true); update(); return }
            if (r.loading || r.cursor == null) return
            paged = true
            raw = r.copy(loading = true, error = null)
            publish()
            val (source, section) = key
            val (ext, sid) = parseSourceKey(source)
            scope.launch {
                raw = try {
                    val page = loadPage(source, section, r.cursor)
                    val items = page.items.map { SourcedItem(ext, it, sid) }
                    FeedState((r.items + items).distinctBy { it.item.id }, page.nextCursor?.takeIf { items.isNotEmpty() }, loading = false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    r.copy(loading = false, error = e.errorText())
                }
                publish()
            }
        }
    }
}

/** A [BrowseCatalog] over the library's sources in [SourceOrderPref]'s order, caching sections and first pages as Explore did (ADR 0062) and keeping the pins in [BrowseShelvesPref]. */
public fun Library.browseCatalog(scope: CoroutineScope): BrowseCatalog = BrowseCatalog(
    scope,
    // why: a reopened Browse, after a restart or on a synced device, shows what was fetched lately instead of asking the source again (ADR 0062)
    { key -> cachedOrFetch(CacheEntry.exploreSections(key)) { parseSourceKey(key).let { (e, s) -> feeds(e, s) } } },
    { key, section, cursor ->
        val fetch = suspend { parseSourceKey(key).let { (e, s) -> feed(e, section, cursor, s) } }
        if (cursor != null) fetch() else cachedOrFetch(CacheEntry.explorePage(key, section)) { fetch() }
    },
    distractions(),
    autoload(AutoloadList.EXPLORE),
    ::sourceBusy,
    sourceOrder(),
    pref(BrowseShelvesPref),
    { set(BrowseShelvesPref, it) },
)
