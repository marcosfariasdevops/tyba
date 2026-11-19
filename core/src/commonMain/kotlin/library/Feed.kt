package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.openRuntime
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

public data class FeedFilter(
    val groupId: Long? = null,
    val types: Set<ContentType> = emptySet(),
    val sources: Set<String> = emptySet(),
    /** Source categories (API 1.6.0) to keep, matched per item or per channel by the [CategoryMode]; an item whose category is not known yet is left out. */
    val categories: Set<String> = emptySet(),
)

public fun Group.includes(source: String, member: Boolean): Boolean =
    (allChannels || member) && (sources.isEmpty() || source in sources)

public fun filterFeed(
    items: List<FeedItem>,
    group: Group?,
    members: Set<SubKey>,
    filter: FeedFilter,
    categoryOf: (FeedItem) -> String? = { null },
): List<FeedItem> =
    items.filter { i ->
        (group == null ||
            (group.includes(i.source, SubKey(i.source, i.creatorId) in members) &&
                (group.types.isEmpty() || i.type in group.types))) &&
            (filter.types.isEmpty() || i.type in filter.types) &&
            (filter.sources.isEmpty() || i.source in filter.sources) &&
            (filter.categories.isEmpty() || categoryOf(i) in filter.categories)
    }

// shortcut: filters in memory over the whole cache; move to SQL if the cache grows past a few thousand rows
public fun Library.feed(filter: FeedFilter): Flow<List<FeedItem>> =
    combine(db.feed().observe(), db.groups().observe(), db.groups().observeMembers(), itemCategoryMap(filter)) { items, groups, members, cats ->
        val group = filter.groupId?.let { id -> groups.firstOrNull { it.id == id } }
        val keys = members.filter { it.groupId == group?.id }.map { SubKey(it.source, it.creatorId) }.toSet()
        filterFeed(items, group, keys, filter, cats)
    }

// why: by channel an item takes its subscription's category, by video its own
private fun Library.itemCategoryMap(filter: FeedFilter): Flow<(FeedItem) -> String?> =
    if (filter.categories.isEmpty()) flowOf { _ -> null }
    else combine(categoryMode(), db.itemCategories().observe(), db.subscriptions().observe()) { mode, cats, subs ->
        if (mode == CategoryMode.CHANNEL) {
            val bySub = subs.associate { it.key to it.category }
            return@combine { i: FeedItem -> bySub[SubKey(i.source, i.creatorId)] }
        }
        val byItem = cats.associate { (it.source to it.itemId) to it.category }
        return@combine { i: FeedItem -> byItem[i.source to i.itemId] }
    }

internal fun Item.toFeedItem(sub: Subscription, now: Long): FeedItem = FeedItem(
    sub.source, id, sub.creatorId, creator?.name ?: sub.name, type, title, url, thumbnail, durationSeconds, publishedAtMillis, now, membersOnly = membersOnly,
)

public data class RefreshResult(val refreshed: Int, val failed: Map<SubKey, String>, val noExtension: Int)

// shortcut: cached items are never pruned; add pruning if the cache grows unbounded
public data class RefreshProgress(val done: Int, val total: Int)

public suspend fun Library.refresh(onProgress: (RefreshProgress) -> Unit = {}): RefreshResult {
    val subs = db.subscriptions().list()
    val failed = HashMap<SubKey, String>()
    var refreshed = 0
    var noExtension = 0
    val gate = Semaphore(4)
    var done = 0
    onProgress(RefreshProgress(0, subs.size))

    // why: the callback runs outside the lock, with the count captured inside it
    fun advance(n: Int) {
        val d = synchronized(failed) { done += n; done }
        onProgress(RefreshProgress(d, subs.size))
    }

    suspend fun attempt(sub: Subscription, block: suspend () -> List<FeedItem>) {
        try {
            db.feed().upsertAll(block())
            db.subscriptions().setRefreshed(sub.source, sub.creatorId, clock(), null)
            synchronized(failed) { refreshed++ }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.errorText()
            db.subscriptions().setRefreshed(sub.source, sub.creatorId, clock(), msg)
            synchronized(failed) { failed[sub.key] = msg }
        }
        advance(1)
    }

    coroutineScope {
        val (rss, ext) = subs.partition { it.source == RSS_SOURCE }
        val jobs = rss.map { sub -> async { gate.withPermit { attempt(sub) { fetchFeed(sub.creatorId).items } } } } +
            ext.groupBy { it.source }.map { (source, group) ->
                async {
                    val rt = try {
                        openRuntime(source)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val msg = e.errorText()
                        group.forEach { sub ->
                            db.subscriptions().setRefreshed(sub.source, sub.creatorId, clock(), msg)
                            synchronized(failed) { failed[sub.key] = msg }
                        }
                        advance(group.size)
                        return@async
                    }
                    if (rt == null) {
                        synchronized(failed) { noExtension += group.size }
                        advance(group.size)
                        return@async
                    }
                    try {
                        for (sub in group) attempt(sub) {
                            rt.uploads(sub.creatorId).items.map { it.toFeedItem(sub, clock()) }
                        }
                    } finally {
                        rt.close()
                    }
                }
            }
        jobs.awaitAll()
    }
    categorizeLater()
    return RefreshResult(refreshed, failed, noExtension)
}

private fun Exception.errorText(): String = message ?: this::class.simpleName ?: "error"

/** Refreshes one subscription like [refresh] does; returns the error message or null on success (which clears lastError). */
public suspend fun Library.refreshSubscription(source: String, creatorId: String): String? {
    val sub = db.subscriptions().get(source, creatorId) ?: return "not subscribed"
    val error = try {
        val items = if (source == RSS_SOURCE) fetchFeed(creatorId).items else {
            val rt = openRuntime(source) ?: throw IllegalStateException("extension not installed: $source")
            try { rt.uploads(creatorId).items.map { it.toFeedItem(sub, clock()) } } finally { rt.close() }
        }
        db.feed().upsertAll(items)
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e.errorText()
    }
    db.subscriptions().setRefreshed(source, creatorId, clock(), error)
    if (error == null) categorizeLater()
    return error
}
