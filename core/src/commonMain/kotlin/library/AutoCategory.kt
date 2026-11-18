package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.core.extension.openRuntime
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

public const val AUTO_CATEGORY_SETTING: String = "groups.autoCategory"
public const val VIDEO_CATEGORY_SETTING: String = "feed.videoCategories"

internal const val CHANNEL_SAMPLE: Int = 5
internal const val VIDEO_WINDOW_MILLIS: Long = 30L * 24 * 60 * 60 * 1000
internal const val VIDEO_BATCH: Int = 200
// why: a source that is down would otherwise take a failed detail call for every pending video
private const val MAX_FAILURES_IN_A_ROW = 3

public fun Library.autoCategory(): Flow<Boolean> = db.settings().observe(AUTO_CATEGORY_SETTING).map { it == "true" }
public fun Library.videoCategories(): Flow<Boolean> = db.settings().observe(VIDEO_CATEGORY_SETTING).map { it == "true" }

public suspend fun Library.setAutoCategory(on: Boolean): Unit = setCategorySwitch(AUTO_CATEGORY_SETTING, on)
public suspend fun Library.setVideoCategories(on: Boolean): Unit = setCategorySwitch(VIDEO_CATEGORY_SETTING, on)

private suspend fun Library.setCategorySwitch(key: String, on: Boolean) {
    if (on) db.settings().put(Setting(key, "true")) else db.settings().delete(key)
    if (on) categorizeLater()
}

/** How the feed and the subscriptions are sorted into categories: off, one per channel, or per video (a channel can be in several). */
public enum class CategoryMode { OFF, CHANNEL, VIDEO }

// why: kept as the two switches, so settings and backups from before the choice keep working; per video wins when both are on
public fun Library.categoryMode(): Flow<CategoryMode> = combine(autoCategory(), videoCategories()) { channel, video ->
    when { video -> CategoryMode.VIDEO; channel -> CategoryMode.CHANNEL; else -> CategoryMode.OFF }
}

public suspend fun Library.setCategoryMode(mode: CategoryMode) {
    setCategorySwitch(AUTO_CATEGORY_SETTING, mode == CategoryMode.CHANNEL)
    setCategorySwitch(VIDEO_CATEGORY_SETTING, mode == CategoryMode.VIDEO)
}

/** Each subscription's categories for [mode]: its own (by channel) or those of its cached items (by video). Empty when off. */
public fun Library.subscriptionCategories(mode: CategoryMode): Flow<Map<SubKey, Set<String>>> = when (mode) {
    CategoryMode.OFF -> flowOf(emptyMap())
    CategoryMode.CHANNEL -> db.subscriptions().observe().map { subs ->
        subs.filter { !it.category.isNullOrEmpty() }.associate { it.key to setOf(it.category!!) }
    }
    CategoryMode.VIDEO -> db.itemCategories().observeByCreator().map { rows ->
        rows.groupBy({ SubKey(it.source, it.creatorId) }, { it.category }).mapValues { it.value.toSet() }
    }
}

/** The categories to offer as filters for [mode]: by channel, most channels first; by video, most items first. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
public fun Library.categoryChoices(): Flow<Pair<CategoryMode, List<String>>> = categoryMode().flatMapLatest { mode ->
    when (mode) {
        CategoryMode.VIDEO -> feedCategories()
        else -> subscriptionCategories(mode).map { byKey -> byKey.values.flatten().groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    }.map { mode to it }
}

// why: one detail call per item; the feed refresh and the subscribe button must not wait for it
internal fun Library.categorizeLater() {
    scope.launch { categorizePending() }
}

/** The most common non-blank category in [newestFirst]; a tie goes to the newer one. "" when none has one. */
internal fun channelCategory(newestFirst: List<String>): String {
    val named = newestFirst.filter { it.isNotEmpty() }
    val counts = named.groupingBy { it }.eachCount()
    return named.maxByOrNull { counts.getValue(it) }.orEmpty()
}

/** Feed categories with at least one item, most items first. */
public fun Library.feedCategories(): Flow<List<String>> = db.itemCategories().observe().map { all ->
    all.map { it.category }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
}

private suspend fun Library.categoryOf(rt: ExtensionRuntime, item: FeedItem): String? {
    db.itemCategories().get(item.source, item.itemId)?.let { return it }
    val category = try {
        rt.detail(item.itemId).category?.trim().orEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        return null
    }
    db.itemCategories().put(ItemCategory(item.source, item.itemId, category))
    return category
}

/**
 * Reads the source's category of items through their detail, cached per item, for whichever switch is on:
 * auto-grouping puts every subscription not looked at yet into the group for the most common category of its
 * [CHANNEL_SAMPLE] newest items (looked at once, so taking it out of the group sticks); video categories fills in
 * up to [VIDEO_BATCH] items per source from the last 30 days, newest first. A failed call is retried on the next run.
 * Returns how many subscriptions it filed into a group.
 */
public suspend fun Library.categorizePending(): Int = categorizing.withLock {
    val channels = db.settings().get(AUTO_CATEGORY_SETTING) == "true"
    val videos = db.settings().get(VIDEO_CATEGORY_SETTING) == "true"
    if (!channels && !videos) return 0
    var filed = 0
    val subs = db.subscriptions().list().filter { it.source != RSS_SOURCE }
    for ((source, ofSource) in subs.groupBy { it.source }) {
        val pending = if (channels) ofSource.filter { it.category == null } else emptyList()
        val items = if (videos) db.feed().uncategorized(source, clock() - VIDEO_WINDOW_MILLIS, VIDEO_BATCH) else emptyList()
        if (pending.isEmpty() && items.isEmpty()) continue
        val rt = try { openRuntime(source) } catch (e: CancellationException) { throw e } catch (e: Exception) { null } ?: continue
        rt.use {
            var failures = 0
            for (sub in pending) {
                val recent = db.feed().recent(sub.source, sub.creatorId, CHANNEL_SAMPLE)
                if (recent.isEmpty()) continue
                val categories = recent.map { categoryOf(rt, it) }
                if (null in categories) { if (++failures >= MAX_FAILURES_IN_A_ROW) break else continue }
                failures = 0
                if (file(sub, channelCategory(categories.filterNotNull()))) filed++
            }
            failures = 0
            for (item in items) {
                if (categoryOf(rt, item) == null) { if (++failures >= MAX_FAILURES_IN_A_ROW) break } else failures = 0
            }
        }
    }
    filed
}

// why: a group the user already named like the category (any case) is adopted rather than duplicated
private suspend fun Library.file(sub: Subscription, category: String): Boolean = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        db.subscriptions().setCategory(sub.source, sub.creatorId, category)
        if (category.isEmpty()) return@immediateTransaction false
        val group = db.groups().byAutoCategory(category)
            ?: db.groups().nameTaken(category, 0)?.copy(autoCategory = category)?.also { db.groups().update(listOf(it)) }
            ?: Group(name = category, position = db.groups().nextPosition(), autoCategory = category).let { it.copy(id = db.groups().insert(it)) }
        if (group.allChannels) return@immediateTransaction false
        db.groups().addMembers(listOf(GroupMember(group.id, sub.source, sub.creatorId)))
        true
    }
}
