package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem

/**
 * [cursors]: next cursor per source that has more; [failed]: error message per source that failed this round; [failedCauses]: their typed causes while in memory;
 * [groups]: the keys of the sources with results, in the order those first came, which a list grouped by source keeps.
 */
public data class SearchPage(
    val items: List<SourcedItem>,
    val cursors: Map<String, String>,
    val failed: Map<String, String>,
    val failedCauses: Map<String, Throwable> = emptyMap(),
    val groups: List<String> = emptyList(),
)

/** Round-robin: the first of each list, then the second of each, ... */
public fun <T> interleave(lists: List<List<T>>): List<T> {
    val out = ArrayList<T>(lists.sumOf { it.size })
    val longest = lists.maxOfOrNull { it.size } ?: 0
    for (i in 0 until longest) for (l in lists) if (i < l.size) out += l[i]
    return out
}

/** Explore's All view: every source's list, newest first by publish or live start time; undated items last, still interleaved by source. */
public fun newestFirst(lists: List<List<SourcedItem>>): List<SourcedItem> = interleave(lists).sortedByDescending { it.item.publishedAtMillis ?: Long.MIN_VALUE }

internal fun <K> dedupe(items: List<SourcedItem>, key: (SourcedItem) -> K): List<SourcedItem> {
    val kept = LinkedHashMap<K, SourcedItem>()
    for (i in items) {
        val k = key(i)
        val seen = kept[k]
        if (seen == null || (seen.item.type == ContentType.VIDEO && i.item.type != ContentType.VIDEO)) kept[k] = i
    }
    return kept.values.toList()
}

internal class SourceResult(
    val key: String,
    val source: String,
    val sourceId: String?,
    val items: List<Item>,
    val cursor: String?,
    val error: String?,
    val errorCause: Throwable? = null,
) {
    fun sourced(): List<SourcedItem> = items.map { SourcedItem(source, it, sourceId) }
}
