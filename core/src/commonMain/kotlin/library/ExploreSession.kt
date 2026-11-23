package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.extension.parseSourceKey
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

public const val EXPLORE_ALL: String = "*"

public data class FeedState(
    val items: List<SourcedItem> = emptyList(),
    val cursor: String? = null,
    val loading: Boolean = true,
    val error: String? = null,
    /** Items fetched so far, before Distractions hide any; the Load more footer counts these. */
    val loaded: Int = items.size,
)

public data class ExploreState(
    /** A source key, or [EXPLORE_ALL]. */
    val source: String,
    /** Loaded, non-empty sections per member source key, in member order; null while none has loaded. */
    val sections: List<Pair<String, List<FeedSection>>>?,
    /** The shown section; null under All. */
    val section: FeedSection?,
    val sectionsError: String?,
    val feed: FeedState?,
    /** Explore feeds are turned off in Settings → Distractions: nothing is loaded or listed. */
    val hidden: Boolean = false,
)

/** Explore's feeds, already filtered by Distractions. Not thread-safe: call from one dispatcher (the UI's). */
public class ExploreSession internal constructor(
    private val scope: CoroutineScope,
    private val loadSections: suspend (sourceKey: String) -> List<FeedSection>,
    private val loadPage: suspend (sourceKey: String, sectionId: String, cursor: String?) -> Page<Item>,
    distractions: Flow<Distractions> = flowOf(Distractions()),
    autoload: Flow<Boolean> = flowOf(true),
    sourceBusy: (String) -> Boolean = { false },
) : PagedList {
    private var hidden: Distractions? = null

    private val flow = MutableStateFlow<ExploreState?>(null)
    private var feedable: List<String> = emptyList()
    private var scopePicked: Set<String> = emptySet()
    /** Per source: its sections, or the error that kept them from loading. */
    private val sections = HashMap<String, Result<List<FeedSection>>>()
    private val sectionsStarted = HashSet<String>()
    private val picked = HashMap<String, String>()
    private val feeds = HashMap<Pair<String, String>, FeedState>()
    private var shownFeeding: Pair<String, List<Pair<String, String>>>? = null

    /** Null until [show] gets a non-empty [feedable]. */
    public val state: StateFlow<ExploreState?> = flow.asStateFlow()

    /** [feedable]: every source key with feeds, in order; [picked]: the search scope. A scope of all of them, or none, is All. Loads missing sections, then the first page of every feed shown. */
    public fun show(feedable: List<String>, picked: Set<String>) {
        this.feedable = feedable
        scopePicked = picked
        update()
    }

    public fun pickSection(source: String, sectionId: String) {
        picked[source] = sectionId
        update()
    }

    // why: Explore All spans many sources, so no single source's load stops it
    private val puller = PagePuller(scope, autoload, { flow.value?.source.let { it != null && it != EXPLORE_ALL && sourceBusy(it) } }, pull = ::fetchMore)

    init {
        scope.launch { distractions.collect { hidden = it; update() } }
    }

    override val end: StateFlow<ListEnd> get() = puller.end
    override val loaded: StateFlow<Int> get() = puller.loaded
    override fun nearEnd(): Unit = puller.nearEnd()

    /** The next page of every feed shown that has one, now even when paused. */
    override fun loadMore(): Unit = puller.loadMore()

    private fun fetchMore() {
        shownFeeding?.second.orEmpty().filter { feeds[it]?.cursor != null }.forEach { load(it, more = true) }
        update()
    }

    private fun startSections(source: String) {
        if (!sectionsStarted.add(source)) return
        scope.launch {
            sections[source] = try {
                Result.success(loadSections(source))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            update()
        }
    }

    private fun load(key: Pair<String, String>, more: Boolean) {
        val prev = feeds[key]
        if (more && (prev == null || prev.loading || prev.cursor == null)) return
        if (!more && prev != null && (prev.loading || prev.error == null)) return
        feeds[key] = (if (more) prev!! else FeedState()).copy(loading = true, error = null)
        val (source, section) = key
        val (ext, sid) = parseSourceKey(source)
        scope.launch {
            feeds[key] = try {
                val page = loadPage(source, section, if (more) prev?.cursor else null)
                val items = page.items.map { SourcedItem(ext, it, sid) }
                val all = if (more) (prev!!.items + items).distinctBy { it.item.id } else items
                FeedState(all, page.nextCursor?.takeIf { items.isNotEmpty() }, loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                (if (more) prev!! else FeedState()).copy(loading = false, error = e.errorText())
            }
            update()
        }
    }

    private fun update() {
        val ids = feedable
        val d = hidden
        // why: nothing is loaded before the first read of the switches, so hidden feeds never hit the network
        if (ids.isEmpty() || d == null) { flow.value = null; puller.update(false, false, 0); return }
        if (d.hideExploreFeeds) { flow.value = ExploreState(EXPLORE_ALL, null, null, null, null, hidden = true); puller.update(false, false, 0); return }
        // why: Explore follows the search scope; a scope of every feeding source (or none of them) is All
        val members = ids.filter { it in scopePicked }.takeIf { it.isNotEmpty() && it.size < ids.size } ?: ids
        val source = if (members.size == 1) members.first() else EXPLORE_ALL
        val all = source == EXPLORE_ALL
        members.forEach(::startSections)
        val loaded = members.mapNotNull { s -> sections[s]?.getOrNull()?.takeIf { it.isNotEmpty() }?.let { s to it } }
        val pending = members.any { it !in sections }
        val sectionsError = members.firstNotNullOfOrNull { sections[it]?.exceptionOrNull() }
            ?.takeIf { loaded.isEmpty() && !pending }?.errorText()
        // why: under All each source shows its first section, so one source's many live categories cannot crowd out the rest
        val section = if (all) null else loaded.firstOrNull()?.second?.let { l -> l.firstOrNull { it.id == picked[source] } ?: l.first() }
        val feeding = if (all) loaded.map { (s, l) -> s to l.first().id } else loaded.map { (s, _) -> s to section!!.id }
        val shown = source to feeding
        if (shown != shownFeeding) {
            shownFeeding = shown
            feeding.forEach { load(it, more = false) }
        }
        val states = feeding.mapNotNull { k -> feeds[k]?.let { k to it } }
        val feed = if (states.isEmpty()) null else FeedState(
            items = (if (all) newestFirst(states.map { it.second.items }) else states.single().second.items).filterNot { d.hides(Surface.EXPLORE, it.item.candidate(it.key)) },
            loaded = states.sumOf { it.second.items.size },
            cursor = states.firstNotNullOfOrNull { it.second.cursor },
            loading = pending || states.size < feeding.size || states.any { it.second.loading },
            error = states.mapNotNull { it.second.error }.takeIf { it.isNotEmpty() }?.joinToString("; "),
        )
        flow.value = ExploreState(source, loaded.takeIf { it.isNotEmpty() }, section, sectionsError, feed)
        puller.update(feed?.cursor != null, feed?.loading == true, feed?.loaded ?: 0)
    }
}

public fun Library.exploreSession(scope: CoroutineScope): ExploreSession = ExploreSession(
    scope,
    // why: a reopened Explore, after a restart or on a synced device, shows what was fetched lately instead of asking the source again (ADR 0062)
    { key -> cachedOrFetch(key, SOURCE_OWNER, "explore:sections", EXPLORE_SECTIONS_FRESH_MILLIS) { parseSourceKey(key).let { (e, s) -> feeds(e, s) } } },
    { key, section, cursor ->
        val fetch = suspend { parseSourceKey(key).let { (e, s) -> feed(e, section, cursor, s) } }
        if (cursor != null) fetch() else cachedOrFetch(key, SOURCE_OWNER, "explore:feed:$section", EXPLORE_FEED_FRESH_MILLIS) { fetch() }
    },
    distractions(),
    autoload(AutoloadList.EXPLORE),
    ::sourceBusy,
)
