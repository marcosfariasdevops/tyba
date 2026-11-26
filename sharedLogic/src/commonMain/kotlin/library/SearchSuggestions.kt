package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Settings › Privacy & security: whether submitted searches are kept on the device and offered again. */
public val SearchHistoryPref: Pref<Boolean> = boolPref("privacy.searchHistory", PrefScope.SYNCED, true)

/** Settings › Privacy & security: whether the text typed in the search field is sent to the sources for suggestions. */
public val SourceSuggestionsPref: Pref<Boolean> = boolPref("privacy.searchSuggestions", PrefScope.SYNCED, true)

private val listCodec = ListSerializer(String.serializer())

// why: device-only, so a backup never carries what the user searched for
internal val SearchHistoryListPref: Pref<List<String>> = Pref(
    "${DEVICE_PREFIX}search.history",
    PrefScope.DEVICE,
    emptyList(),
    { Json.encodeToString(listCodec, it) },
) { runCatching { Json.decodeFromString(listCodec, it) }.getOrNull() }

public const val SEARCH_HISTORY_MAX: Int = 50

/** Newest first; empty while [SearchHistoryPref] is off, though the stored entries stay until cleared. */
public fun Library.searchHistory(): Flow<List<String>> =
    combine(pref(SearchHistoryPref), pref(SearchHistoryListPref)) { on, list -> if (on) list else emptyList() }

/** [query] (trimmed) moves to the top; a case-only variant of it is replaced. Ignored while [SearchHistoryPref] is off. */
public suspend fun Library.recordSearch(query: String) {
    val q = query.trim()
    if (q.isEmpty() || !prefValue(SearchHistoryPref)) return
    set(SearchHistoryListPref, withSearch(prefValue(SearchHistoryListPref), q))
}

internal fun withSearch(list: List<String>, q: String): List<String> =
    (listOf(q) + list.filterNot { it.equals(q, ignoreCase = true) }).take(SEARCH_HISTORY_MAX)

public suspend fun Library.removeSearch(query: String) {
    set(SearchHistoryListPref, prefValue(SearchHistoryListPref).filterNot { it == query })
}

public suspend fun Library.clearSearchHistory(): Unit = set(SearchHistoryListPref, emptyList())

/** What the search field offers under it: past searches that match first, then the sources' own suggestions without the repeats. */
public data class SearchSuggestions(val history: List<String> = emptyList(), val sources: List<String> = emptyList()) {
    val isEmpty: Boolean get() = history.isEmpty() && sources.isEmpty()
}

internal const val HISTORY_SHOWN_EMPTY = 8
internal const val HISTORY_SHOWN_TYPING = 4
internal const val SOURCE_SUGGESTIONS_SHOWN = 8
internal const val SUGGEST_DEBOUNCE_MILLIS = 250L
internal const val SUGGEST_TIMEOUT_MILLIS = 3_000L
internal const val SUGGEST_MIN_CHARS = 2

/** An empty query offers the latest searches; text offers the past searches that contain it, never the text itself. */
internal fun historyMatches(history: List<String>, query: String): List<String> {
    val q = query.trim()
    if (q.isEmpty()) return history.take(HISTORY_SHOWN_EMPTY)
    return history.filter { it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true) }.take(HISTORY_SHOWN_TYPING)
}

/** Interleaves each source's list, drops case-only repeats, the query itself and what [shown] already offers. */
internal fun mergeSuggestions(lists: List<List<String>>, query: String, shown: List<String>): List<String> {
    val seen = (shown + query.trim()).map { it.lowercase() }.toMutableSet()
    return interleave(lists).map { it.trim() }.filter { it.isNotEmpty() && seen.add(it.lowercase()) }.take(SOURCE_SUGGESTIONS_SHOWN)
}

/**
 * The search field's suggestions as the user types. Source suggestions wait [SUGGEST_DEBOUNCE_MILLIS] after the last key, are asked
 * only of [sources] that are not busy, and a source that fails or takes over [SUGGEST_TIMEOUT_MILLIS] adds nothing. Not thread-safe: call from the UI's dispatcher.
 */
public class SuggestionsSession internal constructor(
    private val scope: CoroutineScope,
    private val history: Flow<List<String>>,
    private val sourcesOn: Flow<Boolean>,
    private val ask: suspend (source: String, query: String) -> List<String>,
    private val sourceBusy: (String) -> Boolean = { false },
) {
    private val flow = MutableStateFlow(SearchSuggestions())
    public val state: StateFlow<SearchSuggestions> = flow.asStateFlow()
    private var job: Job? = null

    /** The field now reads [query] and would search [sources] (source keys). The last source suggestions stay until new ones arrive, so the list does not flicker while typing. */
    public fun onQuery(query: String, sources: List<String>) {
        job?.cancel()
        val q = query.trim()
        if (q.length < SUGGEST_MIN_CHARS) flow.update { it.copy(sources = emptyList()) }
        job = scope.launch {
            launch { history.collect { past -> flow.update { it.copy(history = historyMatches(past, q)) } } }
            if (q.length < SUGGEST_MIN_CHARS) return@launch
            if (!sourcesOn.first()) return@launch flow.update { it.copy(sources = emptyList()) }
            delay(SUGGEST_DEBOUNCE_MILLIS)
            val lists = coroutineScope { sources.filterNot(sourceBusy).map { s -> async { askQuietly(s, q) } }.awaitAll() }
            flow.update { it.copy(sources = mergeSuggestions(lists, q, it.history)) }
        }
    }

    private suspend fun askQuietly(source: String, q: String): List<String> = try {
        withTimeoutOrNull(SUGGEST_TIMEOUT_MILLIS) { ask(source, q) }.orEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

    /** The field closed: nothing is offered until the next [onQuery]. */
    public fun clear() {
        job?.cancel()
        job = null
        flow.value = SearchSuggestions()
    }
}

/** [source]: a source key. Empty for an extension without `suggestions` (before API 1.20.0). */
public suspend fun Library.suggestions(source: String, query: String): List<String> {
    val (ext, sid) = parseSourceKey(source)
    return callSource(ext, sid) { it.suggestions(query) }
}

public fun Library.suggestionsSession(scope: CoroutineScope): SuggestionsSession =
    SuggestionsSession(scope, searchHistory(), pref(SourceSuggestionsPref), { s, q -> suggestions(s, q) }, ::sourceBusy)
