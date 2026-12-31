package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagePuller
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagedList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public data class SearchState(
    /** The query the shown results are for; "" before a search and after [SearchSession.clear]. */
    val searched: String = "",
    /** Null: nothing to show (Browse shows Explore) unless [loading] or [error]. With [arriving], what came in so far, which later results only add to. */
    val results: List<SourcedItem>? = null,
    val cursors: Map<String, String> = emptyMap(),
    /** Source key -> error, for sources that failed this round while others answered. */
    val failed: Map<String, String> = emptyMap(),
    val loading: Boolean = false,
    /** Every source asked this round failed and nothing is left to show: their errors joined by "; ". */
    val error: String? = null,
    /** Results fetched so far, before Distractions hide any; the Load more footer counts these. */
    val loaded: Int = 0,
    /** Source key -> typed cause, kept alongside [failed] while in memory. */
    val failedCauses: Map<String, Throwable> = emptyMap(),
    /** Typed cause of [error] while in memory. */
    val errorCause: Throwable? = null,
    /** [loading] first pages, with sources still to answer: [results] grow, and that there are none, or that every source failed, is not known yet. */
    val arriving: Boolean = false,
    /** The sources with results, in the order those first came in: a list grouped by source keeps it, so a late source comes below what is on screen. */
    val groups: List<String> = emptyList(),
)

/** What Browse shows below its search field. [FAILED]: every source failed and nothing is left, so only the error line shows. */
public enum class BrowseView { EXPLORE, EXPLORE_HIDDEN, LOADING, FAILED, NO_RESULTS, RESULTS }

/** Which [BrowseView] shows; with no search under way it is Explore, unless Distractions hide it ([exploreHidden]). */
public fun SearchState.view(exploreHidden: Boolean): BrowseView = when {
    results == null && !loading && error == null -> if (exploreHidden) BrowseView.EXPLORE_HIDDEN else BrowseView.EXPLORE
    results == null -> if (loading) BrowseView.LOADING else BrowseView.FAILED
    loaded == 0 && !loading && error == null -> BrowseView.NO_RESULTS
    else -> BrowseView.RESULTS
}

/** Whether a search is under way or shown, so Browse leaves Explore. */
public val BrowseView.searching: Boolean get() = this != BrowseView.EXPLORE && this != BrowseView.EXPLORE_HIDDEN

/** Browse's search; [state] holds only the results Distractions leave visible. Outlives the Browse destination (App holds it). Not thread-safe: call from one dispatcher (the UI's). */
public class SearchSession internal constructor(
    private val scope: CoroutineScope,
    private val cache: SearchCache,
    private val run: suspend (cache: SearchCache, query: String, sources: List<String>, more: Boolean, parts: SearchParts) -> SearchPage,
    distractions: Flow<Distractions> = flowOf(Distractions()),
    autoload: Flow<Boolean> = flowOf(true),
    sourceBusy: (String) -> Boolean = { false },
    private val record: suspend (String) -> Unit = {},
) : PagedList {
    private val flow = MutableStateFlow(SearchState())
    private val visible = MutableStateFlow(SearchState())
    private var hidden = Distractions()
    private var filtered = Filtered(emptyList(), hidden, emptyList())

    /** The results fetched when the last round ended. */
    private var landed = 0

    // why: search counts as busy only when every source it would ask next is
    private val puller = PagePuller(scope, autoload, { flow.value.cursors.keys.all(sourceBusy) }, pull = ::fetchMore)

    override val end: StateFlow<ListEnd> get() = puller.end
    override val loaded: StateFlow<Int> get() = puller.loaded
    override val more: StateFlow<Boolean> get() = puller.more
    override fun nearEnd(): Unit = puller.nearEnd()

    private fun publish() {
        val raw = flow.value
        val results = raw.results?.let(::filter)
        val count = raw.results?.size ?: 0
        // why: while sources are still out, that Distractions hide everything so far is not yet an empty result
        visible.value = raw.copy(results = results.takeUnless { raw.arriving && it.isNullOrEmpty() }, loaded = count)
        // why: a list whose end is in view asks for the next page when the count changes, and asked during the round it would be refused
        if (!raw.loading || raw.results == null) landed = count
        puller.update((raw.cursors.isNotEmpty() || raw.arriving) && raw.searched.isNotEmpty(), raw.loading, landed)
    }

    /** What [hidden] leaves of [raw]. The results before the new ones are not judged again: each source that answers adds to the end. */
    private fun filter(raw: List<SourcedItem>): List<SourcedItem> {
        val last = filtered.takeIf { f -> f.by == hidden && f.raw.size <= raw.size && f.raw.indices.all { f.raw[it] === raw[it] } }
        val new = if (last == null) raw else raw.subList(last.raw.size, raw.size)
        val left = last?.left.orEmpty() + new.filterNot { hidden.hides(Surface.SEARCH, it.item.candidate(it.key)) }
        filtered = Filtered(raw, hidden, left)
        return left
    }

    private class Filtered(val raw: List<SourcedItem>, val by: Distractions, val left: List<SourcedItem>)

    private fun edit(transform: (SearchState) -> SearchState) {
        flow.update(transform)
        publish()
    }
    private var sources: List<String> = emptyList()
    private var pending: String? = null

    /** The scope the shown results were fetched for. */
    private var ranScope: Set<String> = emptySet()
    private var generation = 0
    private var round: Job? = null

    init {
        scope.launch {
            distractions.collect {
                hidden = it
                publish()
            }
        }
    }

    public val state: StateFlow<SearchState> = visible.asStateFlow()

    /** Source keys in scope, in order. Shrinking filters what is shown; growing fetches only added sources that are not fresh in the cache. A query submitted before the first non-empty scope runs when it arrives. */
    public fun setScope(sources: List<String>) {
        this.sources = sources
        if (sources.isEmpty()) return
        pending?.let {
            pending = null
            return start(it)
        }
        val now = sources.toSet()
        val st = flow.value
        val shown = st.results != null || st.error != null || st.loading
        if (!shown || st.searched.isEmpty() || now == ranScope) {
            if (!shown) ranScope = now
            return
        }
        val had = if (st.results == null) emptySet() else ranScope
        ranScope = now
        // why: removing a source filters what is shown; adding one fetches only that source (the rest come from the cache)
        if (had.any { it !in now }) {
            edit {
                it.copy(
                    results = it.results?.filter { i -> i.key in now },
                    cursors = it.cursors.filterKeys { k -> k in now },
                    failed = it.failed.filterKeys { k -> k in now },
                    failedCauses = it.failedCauses.filterKeys { k -> k in now },
                    groups = it.groups.filter { k -> k in now },
                )
            }
        }
        // why: a round still running asks the old scope, so a changed one replaces it; what its sources answered is in the cache
        if ((now - had).isEmpty() && !st.loading) return
        val stale = sources.count { !cache.isFresh(st.searched, it) }
        edit { it.copy(loading = it.loading || stale > 0, arriving = stale > 0, error = null, errorCause = null) }
        fetch(st.searched, sources, false, stale, ++generation)
    }

    /** A new search for [query] (trimmed) over the scope; blank is ignored; supersedes a running one. [remember] false keeps one the user did not ask for out of the search history. */
    public fun submit(query: String, remember: Boolean = true) {
        val q = query.trim()
        if (q.isEmpty()) return
        if (remember) scope.launch { record(q) }
        if (sources.isEmpty()) pending = q else start(q)
    }

    /** Next page of every source in scope with a cursor, now even when paused; ignored while loading or without cursors. */
    override fun loadMore(): Unit = puller.loadMore()

    private fun fetchMore() {
        val st = flow.value
        if (st.loading || st.cursors.isEmpty() || st.searched.isEmpty()) return
        // why: set before the next frame, so the skeletons show at once
        edit { it.copy(loading = true, error = null, errorCause = null) }
        fetch(st.searched, sources, true, sources.count { it in st.cursors }, ++generation)
    }

    /** Drops a running search and the results; the scope stays. */
    public fun clear() {
        generation++
        round?.cancel()
        pending = null
        flow.value = SearchState()
        publish()
    }

    private fun start(query: String) {
        val asked = sources.count { !cache.isFresh(query, it) }
        ranScope = sources.toSet()
        // why: set before the next frame, so the skeletons show at once and not "use the search field" first
        flow.value = SearchState(searched = query, loading = true, arriving = true)
        publish()
        fetch(query, sources, false, asked, ++generation)
    }

    /** [asked]: how many sources this round queried; the error shows only when all of them failed and nothing is left to show. */
    private fun fetch(query: String, sources: List<String>, more: Boolean, asked: Int, gen: Int) {
        // why: the calls of a replaced round would run beside the same calls of this one, for answers nobody sees
        round?.cancel()
        val shown = flow.value.let { st -> st.results?.let { MergedSearch(it, st.groups) } } ?: cache.listed(query, sources)
        val parts = SearchParts(shown) { part, answered ->
            // why: a notice of the last round stays until its source answers, as one that goes and comes back would move the list
            if (gen == generation) {
                edit {
                    it.copy(
                        results = part.items,
                        cursors = part.cursors,
                        groups = part.groups,
                        failed = it.failed.filterKeys { k -> k !in answered } + part.failed,
                        failedCauses = it.failedCauses.filterKeys { k -> k !in answered } + part.failedCauses,
                    )
                }
            }
        }
        round = scope.launch {
            try {
                runCatchingExceptions {
                    val page = run(cache, query, sources, more, parts)
                    if (gen == generation) {
                        edit {
                            if (page.items.isEmpty() && asked > 0 && page.failed.size >= asked) {
                                val cause = page.failedCauses.values.firstOrNull { diagnoseSourceError(it) != SourceErrorKind.OTHER } ?: page.failedCauses.values.firstOrNull()
                                it.copy(results = page.items, cursors = page.cursors, error = page.failed.values.joinToString("; "), errorCause = cause, failed = emptyMap(), failedCauses = page.failedCauses)
                            } else {
                                it.copy(results = page.items, cursors = page.cursors, error = null, errorCause = null, failed = page.failed, failedCauses = page.failedCauses, groups = page.groups)
                            }
                        }
                    }
                }.onFailure { e ->
                    if (gen == generation) edit { it.copy(error = e.errorText(), errorCause = e, failed = emptyMap(), failedCauses = emptyMap()) }
                }
            } finally {
                if (gen == generation) edit { it.copy(loading = false, arriving = false) }
            }
        }
    }
}
