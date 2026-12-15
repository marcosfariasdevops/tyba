package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.lruMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem

public const val SEARCH_CACHE_TTL_MILLIS: Long = 10 * 60 * 1000L

/** Result lists kept per (query, source), and merges kept; the ones used last stay (#134). */
public const val SEARCH_CACHE_ENTRIES: Int = 64
public const val SEARCH_CACHE_MERGES: Int = 16

internal class SearchEntry(val fetchedAtMillis: Long, var items: List<SourcedItem>, var nextCursor: String?)

/** Search results per (query, source key). Not thread-safe: use it from one coroutine context (the UI's). */
public class SearchCache(private val now: () -> Long, private val ttlMillis: Long = SEARCH_CACHE_TTL_MILLIS) {
    private val entries = lruMap<Pair<String, String>, SearchEntry>(SEARCH_CACHE_ENTRIES)
    private val merged = lruMap<Pair<String, List<String>>, List<SourcedItem>>(SEARCH_CACHE_MERGES)

    public fun isFresh(query: String, source: String): Boolean = entries[query to source]?.let { isFresh(it.fetchedAtMillis, now(), ttlMillis) } == true

    public fun clear() {
        entries.clear()
        merged.clear()
    }

    internal fun entry(query: String, source: String): SearchEntry? = entries[query to source]
    internal fun put(query: String, source: String, items: List<SourcedItem>, cursor: String?) {
        entries[query to source] = SearchEntry(now(), items, cursor)
    }
    internal fun remove(query: String, source: String) {
        entries.remove(query to source)
    }
    internal fun merged(query: String, sources: List<String>): List<SourcedItem> = merged[query to sources].orEmpty()
    internal fun putMerged(query: String, sources: List<String>, items: List<SourcedItem>) {
        merged[query to sources] = items
    }
}
