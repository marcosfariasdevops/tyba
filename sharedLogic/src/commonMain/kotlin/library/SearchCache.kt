package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

public const val SEARCH_CACHE_TTL_MILLIS: Long = 10 * 60 * 1000L

/** Result lists kept per (query, source), and merges kept; the ones used last stay (#134). */
public const val SEARCH_CACHE_ENTRIES: Int = 64
public const val SEARCH_CACHE_MERGES: Int = 16

internal class SearchEntry(val fetchedAtMillis: Long, var items: List<SourcedItem>, var nextCursor: String?)

/** Search results per (query, source key). Not thread-safe: use it from one coroutine context (the UI's). */
public class SearchCache(private val now: () -> Long, private val ttlMillis: Long = SEARCH_CACHE_TTL_MILLIS) {
    private val entries = lruMap<Pair<String, String>, SearchEntry>(SEARCH_CACHE_ENTRIES)
    private val merged = lruMap<Pair<String, List<String>>, List<SourcedItem>>(SEARCH_CACHE_MERGES)

    public fun isFresh(query: String, source: String): Boolean =
        entries[query to source]?.let { isFresh(it.fetchedAtMillis, now(), ttlMillis) } == true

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

/**
 * [more] false: fetches the first page only for [sources] not fresh in [cache], stores the successes, and returns every
 * source's cached items merged (interleaved in [sources] order, de-duplicated like searchAll), their cursors, and this round's failures.
 * [more] true: fetches the next page of each source in [sources] whose entry has a cursor, appends it to that entry (its time stays), and returns
 * the last merge with the new items after it, so the results already on screen keep their places.
 */
public suspend fun Library.searchScoped(cache: SearchCache, query: String, sources: List<String>, more: Boolean = false): SearchPage =
    searchScopedWith(::fetchSearch, cache, query, sources, more)

internal suspend fun Library.searchScopedWith(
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
