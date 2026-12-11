package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionIdFromSettingKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.hasUnsetServerSetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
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

private val SETUP_ERROR_MARKERS = listOf("extension's settings", "extension settings", "not configured")

/** Whether a source error message asks the user to configure the extension in its settings. */
public fun looksLikeSetupError(error: String): Boolean {
    val lower = error.lowercase()
    return SETUP_ERROR_MARKERS.any { it in lower }
}

/**
 * One source in Browse: [types] are the ones it declares, else those of its sections; [sections] is null while they load or when they failed, and [error] says why.
 * [needsSetup] is true when the failure indicates missing extension settings (such as a server address or token).
 */
public data class CatalogSource(
    val key: String,
    val types: Set<ContentType>,
    val sections: List<CatalogSection>?,
    val error: String?,
    val needsSetup: Boolean = false,
)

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
    labels: Flow<List<ShelfLabel>> = flowOf(emptyList()),
    private val saveLabels: suspend (List<ShelfLabel>) -> Unit = {},
    titlesChanged: Flow<String> = flowOf(),
    unconfiguredExtensions: Flow<Set<String>> = flowOf(emptySet()),
    settingsChanged: Flow<String> = flowOf(),
) {
    private var given: List<BrowseSource> = emptyList()
    private var rank: List<String> = emptyList()
    private var shown: List<BrowseSource> = emptyList()
    private var dist: Distractions? = null
    private var pinsRead = false
    private var stored: List<ShelfPin>? = null
    private var known: List<ShelfLabel> = emptyList()
    private var unconfigured: Set<String> = emptySet()

    /** A section of a source: what a shelf, a feed and a first page are keyed by. */
    private data class ShelfKey(val sourceKey: String, val sectionId: String)

    /** One source's loads. Its sections are asked once: [sectionsAsked] turns true when they are queued and never back. */
    private class SourceLoads {
        var sections: Result<List<FeedSection>>? = null
        var sectionsAsked = false
        var sectionsQueued = false

        /** Loads of this source running now; never above [CATALOG_LOADS_PER_SOURCE]. */
        var inFlight = 0
    }

    /** One section's first page and who waits for it. A queued page has a pending [first] (loading, no error). */
    private class ShelfLoads {
        var first: FeedState? = null

        /** Place in the page queue: smaller runs first within its source; null when not queued. */
        var queuedAt: Long? = null

        /** When a shelf or a feed first asked for it; null when nobody did. Wanted pages load in this order. */
        var wantedAt: Long? = null

        /** A pin shown in the catalog now. */
        var pinned = false
        var shelfFlow: MutableStateFlow<FeedState>? = null
        var feed: OpenFeed? = null
        val urgent: Boolean get() = wantedAt != null || pinned
    }

    private val sources = HashMap<String, SourceLoads>()
    private val shelves = HashMap<ShelfKey, ShelfLoads>()
    private var ticket = 0L

    private fun source(key: String) = sources.getOrPut(key) { SourceLoads() }
    private fun loads(key: ShelfKey) = shelves.getOrPut(key) { ShelfLoads() }

    /** Marks [key] as asked for by a shelf or a feed; true the first time. */
    private fun want(key: ShelfKey): Boolean {
        val l = loads(key)
        if (l.wantedAt != null) return false
        l.wantedAt = ticket++
        return true
    }

    private val flow = MutableStateFlow<CatalogState?>(null)

    /** Null until [show] gets sources and Distractions and the stored pins have been read. */
    public val state: StateFlow<CatalogState?> = flow.asStateFlow()

    init {
        // why: first, so the first loads already follow the user's source order
        scope.launch {
            order.collect {
                rank = it
                reorder()
            }
        }
        scope.launch {
            distractions.collect {
                dist = it
                publishAll()
                update()
            }
        }
        scope.launch {
            pins.collect {
                stored = it
                pinsRead = true
                update()
            }
        }
        scope.launch { labels.collect { known = it } }
        scope.launch { titlesChanged.collect(::reloadTitles) }
        scope.launch {
            unconfiguredExtensions.collect {
                unconfigured = it
                update()
            }
        }
        scope.launch { settingsChanged.collect(::reloadExtension) }
    }

    /** Retries loading the sections of a failed [sourceKey]. */
    public fun retrySource(sourceKey: String) {
        val src = sources[sourceKey] ?: return
        if (src.inFlight > 0 || src.sections?.isFailure != true) return
        src.sections = null
        src.sectionsAsked = true
        src.sectionsQueued = true
        update()
    }

    /** Retries loading the first page of a failed shelf [pin]. */
    public fun retryShelf(pin: ShelfPin) {
        val key = ShelfKey(pin.sourceKey, pin.sectionId)
        val l = shelves[key] ?: return
        if (l.first?.error == null) return
        loadFirst(key, retry = true)
        publish(key)
        update()
    }

    private fun reloadExtension(extensionId: String) {
        shown.forEach { s ->
            if (parseSourceKey(s.key).first != extensionId) return@forEach
            val src = sources[s.key] ?: return@forEach
            if (src.inFlight == 0 && src.sections?.isFailure == true) {
                src.sections = null
                src.sectionsAsked = true
                src.sectionsQueued = true
            }
        }
        shelves.entries
            .filter { (k, l) -> parseSourceKey(k.sourceKey).first == extensionId && l.first?.error != null }
            .forEach { (k, _) ->
                loadFirst(k, retry = true)
                publish(k)
            }
        update()
    }

    // why: the pages shelves and feeds asked for load again in the new titles language, in the order they were asked; their old items stay until the new page arrives (docs/library.md)
    private fun reloadTitles(extensionId: String) {
        shelves.entries.filter { (k, l) -> parseSourceKey(k.sourceKey).first == extensionId && l.wantedAt != null && l.queuedAt == null }
            .sortedBy { it.value.wantedAt }
            .forEach { (_, l) -> if (l.first?.let { !it.loading && it.error == null } == true) l.queuedAt = ticket++ }
        update()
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
        val key = ShelfKey(pin.sourceKey, pin.sectionId)
        val l = loads(key)
        val f = l.shelfFlow ?: MutableStateFlow(view(l.first)).also { l.shelfFlow = it }
        if (want(key)) update()
        return f.asStateFlow()
    }

    /** The paged feed of section [sectionId] of [sourceKey]; the same one on every call. */
    public fun section(sourceKey: String, sectionId: String): SectionFeed {
        val key = ShelfKey(sourceKey, sectionId)
        loads(key).feed?.let { return it }
        val feed = OpenFeed(key)
        loads(key).feed = feed
        want(key)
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

    private fun loadedSections(): List<Pair<String, List<FeedSection>>> = shown.mapNotNull { s -> source(s.key).sections?.getOrNull()?.let { s.key to it } }

    private fun defaults(): List<ShelfPin> = defaultPins(loadedSections())

    private fun startSections(key: String) {
        val src = source(key)
        if (!src.sectionsAsked) {
            src.sectionsAsked = true
            src.sectionsQueued = true
        }
    }

    // why: update() runs after every load ends; asking a failed page again from there retried it at once, forever, and kept every other load waiting
    private fun loadFirst(key: ShelfKey, retry: Boolean = false) {
        val l = loads(key)
        val prev = l.first
        if (prev != null && (prev.loading || prev.error == null || !retry)) return
        l.first = FeedState()
        l.queuedAt = ticket++
    }

    /**
     * Starts queued loads while there is room: at most [CATALOG_LOADS] at once, [CATALOG_LOADS_PER_SOURCE] of one source. Sources go in shown order; a source's list of
     * sections goes first, then the queued pages that are urgent, then any queued page, each in the order they were queued.
     */
    // why: every untyped section is asked for its first page, dozens at once with a few sources; unbounded they starved the pages on screen and left Browse blank
    private fun pump() {
        while (sources.values.sumOf { it.inFlight } < CATALOG_LOADS) {
            val order = shown.map { it.key }.filter { source(it).inFlight < CATALOG_LOADS_PER_SOURCE }
            val sectionsOf = order.firstOrNull { source(it).sectionsQueued }
            if (sectionsOf != null) {
                source(sectionsOf).sectionsQueued = false
                launchLoad(sectionsOf) { fetchSections(sectionsOf) }
                continue
            }
            val page = nextPage(order, urgentOnly = true) ?: nextPage(order, urgentOnly = false) ?: return
            loads(page).queuedAt = null
            launchLoad(page.sourceKey) { fetchFirst(page) }
        }
    }

    private fun nextPage(order: List<String>, urgentOnly: Boolean): ShelfKey? = order.firstNotNullOfOrNull { s ->
        shelves.entries
            .filter { (k, l) -> k.sourceKey == s && (!urgentOnly || l.urgent) }
            .mapNotNull { (k, l) -> l.queuedAt?.let { k to it } }
            .minByOrNull { it.second }?.first
    }

    private fun launchLoad(source: String, load: suspend () -> Unit) {
        source(source).inFlight++
        scope.launch {
            try {
                load()
            } finally {
                source(source).inFlight--
            }
            update()
        }
    }

    private suspend fun fetchSections(source: String) {
        source(source).sections = try {
            Result.success(loadSections(source))
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            Result.failure(e)
        }
    }

    private suspend fun fetchFirst(key: ShelfKey) {
        val (source, section) = key
        val (ext, sid) = parseSourceKey(source)
        loads(key).first = try {
            val page = loadPage(source, section, null)
            val items = page.items.map { SourcedItem(ext, it, sid) }.distinctBy { it.item.id }
            FeedState(items, page.nextCursor?.takeIf { items.isNotEmpty() }, loading = false)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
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

    private fun publish(key: ShelfKey) {
        val l = loads(key)
        l.shelfFlow?.value = view(l.first)
        l.feed?.sync()
    }

    private fun publishAll() {
        shelves.values.forEach { l -> l.shelfFlow?.value = view(l.first) }
        shelves.values.forEach { it.feed?.publish() }
    }

    private fun update() {
        val d = dist
        if (shown.isEmpty() || d == null || !pinsRead) {
            flow.value = null
            return
        }
        if (d.hideExploreFeeds) {
            flow.value = CatalogState(shown.map { CatalogSource(it.key, it.types, null, null) }, typesOf(shown.map { it.types }), emptyList(), hidden = true)
            return
        }
        shown.forEach { startSections(it.key) }
        // why: a section whose type no declaration tells is told by its first page, the same page its shelf shows
        shown.forEach { s ->
            source(s.key).sections?.getOrNull()?.forEach { sec -> if (sectionType(sec.type, s.types, null) == null) loadFirst(ShelfKey(s.key, sec.id)) }
        }
        shelves.entries.filter { it.value.wantedAt != null }.sortedBy { it.value.wantedAt }.forEach { loadFirst(it.key) }
        val catalog = shown.map { s ->
            val res = source(s.key).sections
            val list = res?.getOrNull()?.map { sec ->
                val page = loads(ShelfKey(s.key, sec.id)).first?.takeIf { !it.loading && it.error == null }?.items?.map { it.item }
                CatalogSection(sec.id, sec.title, sectionType(sec.type, s.types, page))
            }
            val err = res?.exceptionOrNull()?.errorText()
            val extId = parseSourceKey(s.key).first
            val needsSetup = err != null && (extId in unconfigured || looksLikeSetupError(err))
            CatalogSource(s.key, sourceTypes(s.types, list.orEmpty().map { it.type }), list, err, needsSetup = needsSetup)
        }
        val byKey = catalog.associateBy { it.key }
        val pins = (stored ?: defaults()).filter { p ->
            val src = byKey[p.sourceKey] ?: return@filter false
            src.sections == null || src.sections.any { it.id == p.sectionId }
        }
        shelves.values.forEach { it.pinned = false }
        pins.forEach { loads(ShelfKey(it.sourceKey, it.sectionId)).pinned = true }
        remember(pins, byKey)
        pump()
        val keys = shown.map { it.key }.toSet()
        val loading = keys.any { source(it).sectionsQueued || source(it).inFlight > 0 } || shelves.any { (k, l) -> k.sourceKey in keys && l.queuedAt != null }
        flow.value = CatalogState(catalog, typesOf(catalog.map { it.types }), pins, hidden = false, loading = loading)
        shelves.values.forEach { it.feed?.publish() }
    }

    private fun remember(pins: List<ShelfPin>, byKey: Map<String, CatalogSource>) {
        // why: save titles and types only once every source of a pin has answered, and only on change; default pins only list sources whose sections arrived, so with no stored pins every shown source must have answered
        val unanswered = { src: CatalogSource? -> src == null || (src.sections == null && src.error == null) }
        if (pins.any { unanswered(byKey[it.sourceKey]) } || (stored == null && byKey.values.any(unanswered))) return
        val next = pins.mapNotNull { p ->
            byKey[p.sourceKey]?.sections?.firstOrNull { it.id == p.sectionId }?.let { ShelfLabel(p, it.title, it.type) } ?: known.firstOrNull { it.pin == p }
        }
        if (next == known) return
        known = next
        scope.launch { saveLabels(next) }
    }

    private fun typesOf(sets: List<Set<ContentType>>): List<ContentType> = BROWSE_TYPE_ORDER.filter { t -> sets.any { t in it } }

    private inner class OpenFeed(private val key: ShelfKey) : SectionFeed {
        private var raw: FeedState? = null
        private var paged = false
        private val flow = MutableStateFlow(view(null))
        private val puller = PagePuller(scope, autoload, { sourceBusy(key.sourceKey) }, pull = ::more)

        override val state: StateFlow<FeedState> = flow.asStateFlow()
        override val end: StateFlow<ListEnd> get() = puller.end
        override val loaded: StateFlow<Int> get() = puller.loaded
        override val more: StateFlow<Boolean> get() = puller.more
        override fun nearEnd(): Unit = puller.nearEnd()
        override fun loadMore(): Unit = puller.loadMore()

        init {
            sync()
        }

        fun sync() {
            if (!paged) raw = loads(key).first
            publish()
        }

        fun publish() {
            flow.value = view(raw)
            val r = raw
            val off = dist?.hideExploreFeeds != false || r == null
            puller.update(!off && r.cursor != null, !off && r.loading, if (off) 0 else r.items.size)
        }

        private fun more() {
            val r = raw
            if (r == null || (!paged && r.error != null && r.items.isEmpty())) {
                loadFirst(key, retry = true)
                update()
                return
            }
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
                } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                    // why: the failure is reported, never fatal here; CancellationException is rethrown above
                    r.copy(loading = false, error = e.errorText())
                }
                publish()
            }
        }
    }
}

/** Emits an extension id whenever any of its extension settings, secrets, or user grants change after the initial state. */
internal fun Library.extensionSettingsChanged(): Flow<String> = flow {
    var previous: Map<String, Map<String, String>>? = null
    combine(prefRows.filterNotNull(), grants()) { rows, grantList ->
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

/** A [BrowseCatalog] over the library's sources in [SourceOrderPref]'s order, caching sections and first pages as Explore did (docs/network.md) and keeping the pins in [BrowseShelvesPref]. */
public fun Library.browseCatalog(scope: CoroutineScope): BrowseCatalog = BrowseCatalog(
    scope,
    // why: a reopened Browse, after a restart or on a synced device, shows what was fetched lately instead of asking the source again (docs/network.md)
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
    pref(BrowseShelfLabelsPref),
    { set(BrowseShelfLabelsPref, it) },
    titlesChanged,
    combine(installedExtensions(), prefRows.filterNotNull()) { exts, rows ->
        exts.mapNotNull { ext ->
            val m = runCatching { ext.parsedManifest() }.getOrNull() ?: return@mapNotNull null
            ext.id.takeIf { hasUnsetServerSetting(m, rows) }
        }.toSet()
    }.distinctUntilChanged(),
    extensionSettingsChanged(),
)
