package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

public suspend fun Library.search(source: String, query: String, cursor: String? = null, sourceId: String? = null): Page<Item> = callSource(source, sourceId) { it.search(query, cursor) }

/** The source's feed sections; one unnamed section (id "") for an extension without them (API 1.0-1.4). */
public suspend fun Library.feeds(source: String, sourceId: String? = null): List<FeedSection> = callSource(source, sourceId) { rt -> rt.feeds().ifEmpty { listOf(FeedSection("", "")) } }

public suspend fun Library.feed(source: String, section: String, cursor: String? = null, sourceId: String? = null): Page<Item> = callSource(source, sourceId) { it.feed(cursor, section.ifEmpty { null }) }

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

/** One parallel search call per target (source key to cursor); a failure is caught per source. */
internal suspend fun Library.fetchSearch(query: String, targets: List<Pair<String, String?>>): List<SourceResult> = coroutineScope {
    targets.map { (s, c) ->
        async {
            val (ext, sid) = parseSourceKey(s)
            try {
                val page = search(ext, query, c, sid)
                SourceResult(s, ext, sid, page.items, page.nextCursor, null)
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: the failure is reported, never fatal here; CancellationException is rethrown above
                SourceResult(s, ext, sid, emptyList(), null, e.errorText())
            }
        }
    }.awaitAll()
}

/**
 * Interleaves the lists (source key to items) in the given order and de-duplicates by (id space, id).
 * With [shown], the merge only adds to it: [shown] keeps its order and the items it lacks follow.
 */
internal suspend fun Library.mergeSearch(lists: List<Pair<String, List<SourcedItem>>>, shown: List<SourcedItem> = emptyList()): List<SourcedItem> {
    val spaces = lists.map { parseSourceKey(it.first).first }.distinct().associateWith { db.extensions().installed(it)?.parsedManifest()?.idSpace ?: it }
    val id = { i: SourcedItem -> (spaces[i.source] ?: i.source) to i.item.id }
    val merged = dedupe(interleave(lists.map { it.second }), id)
    if (shown.isEmpty()) return merged
    val known = shown.mapTo(HashSet(), id)
    return shown + merged.filter { id(it) !in known }
}

/**
 * Searches [sources] (source keys; a plain extension id is one) in parallel. [cursors] null = first page from every source; otherwise only the sources in [cursors], each from its cursor.
 * Results are interleaved in [sources] order and de-duplicated by (id space, id): the first source to list an id keeps the spot,
 * and a more specific type (e.g. music) from a later one replaces a plain video.
 */
// shortcut: results are not streamed, so one slow source holds the page until its call timeout
public suspend fun Library.searchAll(query: String, sources: List<String>, cursors: Map<String, String>? = null): SearchPage {
    val targets = if (cursors == null) sources.map { it to null } else sources.filter { it in cursors }.map { it to cursors[it] }
    val results = fetchSearch(query, targets)
    val items = mergeSearch(results.map { r -> r.key to r.items.map { SourcedItem(r.source, it, r.sourceId) } })
    return SearchPage(
        items,
        results.mapNotNull { r -> r.cursor?.let { r.key to it } }.toMap(),
        results.mapNotNull { r -> r.error?.let { r.key to it } }.toMap(),
    )
}

public fun Item.toPlayItem(source: String, sourceId: String? = null): PlayItem = PlayItem(
    source, id, type, title, url, creator?.id, creator?.name, thumbnail, durationSeconds, membersOnly = membersOnly,
    sourceId = sourceId, entry = entry, kind = kind, stats = stats, unavailable = unavailable, thumbnails = thumbnails, creators = creators, thumbnailVariants = thumbnailVariants, contentRating = contentRating,
)

// why: without fetching uploads now, a new subscription shows nothing in the feed until the next full refresh
public suspend fun Library.subscribe(source: String, creator: CreatorRef) {
    val now = clock()
    val sub = db.subscriptions().get(source, creator.id)
        ?: Subscription(source, creator.id, creator.name, avatar = creator.avatar, addedAtMillis = now).also { db.subscriptions().upsert(it) }
    val details = supportsCreator(source)
    val error = try {
        callSource(source) { rt ->
            storeFeed(rt.uploads(creator.id).items.map { it.toFeedItem(sub, now) })
            if (details) fetchDetails(rt, source, creator.id)
        }
        null
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the failure is reported, never fatal here; CancellationException is rethrown above
        e.errorText()
    }
    db.subscriptions().setRefreshed(source, creator.id, now, error)
    if (error == null) categorizeLater()
}

// why: the description and tags only feed group rules; failing to get them must not fail the subscribe, and the avatar sweep retries
private suspend fun Library.fetchDetails(rt: ExtensionRuntime, source: String, creatorId: String) {
    try {
        storeDetails(source, creatorId, rt.creator(creatorId))
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: Exception) {
        return
    }
}
