package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public data class SearchState(
    /** The query the shown results are for; "" before a search and after [SearchSession.clear]. */
    val searched: String = "",
    /** Null: nothing to show (Browse shows Explore) unless [loading] or [error]. */
    val results: List<SourcedItem>? = null,
    val cursors: Map<String, String> = emptyMap(),
    /** Source key -> error, for sources that failed this round while others answered. */
    val failed: Map<String, String> = emptyMap(),
    val loading: Boolean = false,
    /** Every source asked this round failed and nothing is left to show: their errors joined by "; ". */
    val error: String? = null,
)

/** Browse's search. Outlives the Browse destination (App holds it). Not thread-safe: call from one dispatcher (the UI's). */
public class SearchSession internal constructor(
    private val scope: CoroutineScope,
    private val cache: SearchCache,
    private val run: suspend (cache: SearchCache, query: String, sources: List<String>, more: Boolean) -> SearchPage,
) {
    private val flow = MutableStateFlow(SearchState())
    private var sources: List<String> = emptyList()
    private var pending: String? = null
    /** The scope the shown results were fetched for. */
    private var ranScope: Set<String> = emptySet()
    private var generation = 0

    public val state: StateFlow<SearchState> = flow.asStateFlow()

    /** Source keys in scope, in order. Shrinking filters what is shown; growing fetches only added sources that are not fresh in the cache. A query submitted before the first non-empty scope runs when it arrives. */
    public fun setScope(sources: List<String>) {
        this.sources = sources
        if (sources.isEmpty()) return
        pending?.let { pending = null; return start(it) }
        val now = sources.toSet()
        val st = flow.value
        val shown = st.results != null || st.error != null || st.loading
        if (!shown || st.searched.isEmpty() || now == ranScope) { if (!shown) ranScope = now; return }
        val had = if (st.results == null) emptySet() else ranScope
        ranScope = now
        // why: removing a source filters what is shown; adding one fetches only that source (the rest come from the cache)
        if (had.any { it !in now }) flow.update { it.copy(results = it.results?.filter { i -> i.key in now }, cursors = it.cursors.filterKeys { k -> k in now }, failed = it.failed.filterKeys { k -> k in now }) }
        val added = now - had
        if (added.isEmpty()) return
        val stale = sources.count { it in added && !cache.isFresh(st.searched, it) }
        flow.update { it.copy(loading = it.loading || stale > 0, error = null) }
        fetch(st.searched, sources, false, stale, ++generation)
    }

    /** A new search for [query] (trimmed) over the scope; blank is ignored; supersedes a running one. */
    public fun submit(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        if (sources.isEmpty()) pending = q else start(q)
    }

    /** Next page of every source in scope with a cursor; ignored while loading or without cursors. */
    public fun loadMore() {
        val st = flow.value
        if (st.loading || st.cursors.isEmpty() || st.searched.isEmpty()) return
        // why: set before the next frame, so the skeletons show at once
        flow.update { it.copy(loading = true, error = null) }
        fetch(st.searched, sources, true, sources.count { it in st.cursors }, ++generation)
    }

    /** Drops a running search and the results; the scope stays. */
    public fun clear() {
        generation++
        pending = null
        flow.value = SearchState()
    }

    private fun start(query: String) {
        val asked = sources.count { !cache.isFresh(query, it) }
        ranScope = sources.toSet()
        // why: set before the next frame, so the skeletons show at once and not "use the search field" first
        flow.value = SearchState(searched = query, loading = true)
        fetch(query, sources, false, asked, ++generation)
    }

    /** [asked]: how many sources this round queried; the error shows only when all of them failed and nothing is left to show. */
    private fun fetch(query: String, sources: List<String>, more: Boolean, asked: Int, gen: Int) {
        scope.launch {
            try {
                val page = run(cache, query, sources, more)
                if (gen == generation) flow.update {
                    if (page.items.isEmpty() && asked > 0 && page.failed.size >= asked) {
                        it.copy(results = page.items, cursors = page.cursors, error = page.failed.values.joinToString("; "), failed = emptyMap())
                    } else it.copy(results = page.items, cursors = page.cursors, failed = page.failed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == generation) flow.update { it.copy(error = e.errorText()) }
            } finally {
                if (gen == generation) flow.update { it.copy(loading = false) }
            }
        }
    }
}

public fun Library.searchSession(scope: CoroutineScope): SearchSession =
    SearchSession(scope, SearchCache(clock)) { c, q, s, m -> searchScoped(c, q, s, m) }
