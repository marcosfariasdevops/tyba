package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey

public data class SourcedItem(val source: String, val item: Item, val sourceId: String? = null) {
    val key: String get() = sourceKey(source, sourceId)
}

/** [cursors]: next cursor per source that has more; [failed]: error message per source that failed this round. */
public data class SearchPage(val items: List<SourcedItem>, val cursors: Map<String, String>, val failed: Map<String, String>)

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

internal class SourceResult(val key: String, val source: String, val sourceId: String?, val items: List<Item>, val cursor: String?, val error: String?)

public fun Item.toPlayItem(source: String, sourceId: String? = null): PlayItem = PlayItem(
    source, id, type, title, url, creator?.id, creator?.name, thumbnail, durationSeconds, membersOnly = membersOnly,
    sourceId = sourceId, entry = entry, kind = kind, stats = stats, unavailable = unavailable, thumbnails = thumbnails, creators = creators, thumbnailVariants = thumbnailVariants, contentRating = contentRating,
)
