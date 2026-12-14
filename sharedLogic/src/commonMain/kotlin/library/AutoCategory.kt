package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSourceOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

public const val AUTO_CATEGORY_SETTING: String = "groups.autoCategory"
public const val VIDEO_CATEGORY_SETTING: String = "feed.videoCategories"

internal const val CHANNEL_SAMPLE: Int = 5
internal const val VIDEO_WINDOW_MILLIS: Long = 30L * 24 * 60 * 60 * 1000
internal const val VIDEO_BATCH: Int = 200

// why: a source that is down would otherwise take a failed detail call for every pending video
private const val MAX_FAILURES_IN_A_ROW = 3

public val AutoCategoryPref: Pref<Boolean> = boolPref(AUTO_CATEGORY_SETTING, PrefScope.SYNCED, false)
public val VideoCategoriesPref: Pref<Boolean> = boolPref(VIDEO_CATEGORY_SETTING, PrefScope.SYNCED, false)

public suspend fun Library.setAutoCategory(on: Boolean): Unit = setCategorySwitch(AutoCategoryPref, on)
public suspend fun Library.setVideoCategories(on: Boolean): Unit = setCategorySwitch(VideoCategoriesPref, on)

private suspend fun Library.setCategorySwitch(p: Pref<Boolean>, on: Boolean) {
    set(p, on)
    if (on) categorizeLater()
}

public enum class CategoryMode { OFF, CHANNEL, VIDEO }

// why: kept as the two switches, so settings and backups from before the choice keep working; per video wins when both are on
public fun Library.categoryMode(): Flow<CategoryMode> = combine(pref(AutoCategoryPref), pref(VideoCategoriesPref)) { channel, video ->
    when {
        video -> CategoryMode.VIDEO
        channel -> CategoryMode.CHANNEL
        else -> CategoryMode.OFF
    }
}

public suspend fun Library.setCategoryMode(mode: CategoryMode) {
    setCategorySwitch(AutoCategoryPref, mode == CategoryMode.CHANNEL)
    setCategorySwitch(VideoCategoriesPref, mode == CategoryMode.VIDEO)
}

public fun Library.subscriptionCategories(mode: CategoryMode): Flow<Map<SubKey, Set<String>>> = when (mode) {
    CategoryMode.OFF -> flowOf(emptyMap())

    CategoryMode.CHANNEL -> db.subscriptions().observe().map { subs ->
        subs.mapNotNull { s -> s.category?.takeIf { it.isNotEmpty() }?.let { s.key to setOf(it) } }.toMap()
    }

    CategoryMode.VIDEO -> db.itemCategories().observeByCreator().map { rows ->
        rows.groupBy({ SubKey(it.source, it.creatorId) }, { it.category }).mapValues { it.value.toSet() }
    }
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
public fun Library.filterCategoriesMostUsedFirst(): Flow<Pair<CategoryMode, List<String>>> = categoryMode().flatMapLatest { mode ->
    when (mode) {
        CategoryMode.VIDEO -> feedCategories()

        CategoryMode.CHANNEL -> combine(subscriptionCategories(mode), pref(HiddenCategoriesPref)) { byKey, hidden ->
            byKey.values.flatten().filter { it !in hidden }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        }

        CategoryMode.OFF -> flowOf(emptyList())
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
public fun Library.feedCategories(): Flow<List<String>> = db.itemCategories().observeMostUsed()

// why: categories and filings wait in a write batch and land in one transaction per batch; [cached] covers the ones not written yet
internal class CategoryWrites(private val lib: Library) {
    private sealed interface CategoryRow {
        data class Category(val entry: ItemCategory) : CategoryRow
        data class Filing(val sub: Subscription, val category: String) : CategoryRow
    }

    private val batch = WriteBatch<CategoryRow>(lib, subscriptionOf = { (it as? CategoryRow.Filing)?.sub?.key }) { rows -> write(rows) }
    var filed = 0
        private set

    suspend fun cached(item: FeedItem): String? = (batch.lastPending { it is CategoryRow.Category && it.entry.source == item.source && it.entry.itemId == item.itemId } as CategoryRow.Category?)?.entry?.category

    suspend fun put(entry: ItemCategory) = batch.add(CategoryRow.Category(entry))

    suspend fun file(sub: Subscription, category: String) = batch.add(CategoryRow.Filing(sub, category))

    suspend fun flush() = batch.flush()

    private suspend fun write(rows: List<CategoryRow>) {
        lib.db.useWriterConnection { tx ->
            tx.immediateTransaction {
                lib.db.itemCategories().putAll(rows.filterIsInstance<CategoryRow.Category>().map { it.entry }.associateBy { it.source to it.itemId }.values.toList())
                for (row in rows) {
                    if (row is CategoryRow.Filing && lib.fileNow(row.sub, row.category)) filed++
                }
            }
        }
    }
}

private suspend fun Library.categoryOf(rt: ExtensionRuntime, item: FeedItem, writes: CategoryWrites, pause: Long = 0): String? {
    writes.cached(item)?.let { return it }
    db.itemCategories().get(item.source, item.itemId)?.let { return it }
    if (pause > 0) delay(pause)
    val category = try {
        rt.detail(item.itemId).category?.trim().orEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: Exception) {
        return null
    }
    writes.put(ItemCategory(item.source, item.itemId, category))
    return category
}

/** Pause before each detail call to a source under heavy load. */
public const val HEAVY_CATEGORY_PAUSE_MILLIS: Long = 1_000

/**
 * Reads the source's category of items through their detail, cached per item, for whichever switch is on:
 * auto-grouping puts every subscription not looked at yet into the group for the most common category of its
 * [CHANNEL_SAMPLE] newest items (looked at once, so taking it out of the group sticks); video categories fills in
 * up to [VIDEO_BATCH] items per source from the last 30 days, newest first. A failed call is retried on the next run.
 * A source under heavy load waits for the refresh round, takes only channels refreshed without error and pauses between calls.
 * Results are written in batches. Returns how many subscriptions it filed into a group.
 */
public suspend fun Library.categorizePending(): Int = categorizing.withLock {
    val channels = prefValue(AutoCategoryPref)
    val videos = prefValue(VideoCategoriesPref)
    if (!channels && !videos) return 0
    val writes = CategoryWrites(this)
    val subs = db.subscriptions().list().filter { it.source != RSS_SOURCE && it.kind == SubscriptionKind.CHANNEL }
    try {
        for ((source, ofSource) in subs.groupBy { it.source }) {
            val heavy = isHeavyLoad(source)
            if (heavy) feed.updates.first { !it.running }
            val pause = if (heavy) HEAVY_CATEGORY_PAUSE_MILLIS else 0
            val pending = if (channels) ofSource.filter { it.category == null && (!heavy || (it.lastRefreshMillis != null && !it.failed)) } else emptyList()
            val items = if (videos) db.feed().uncategorized(source, clock() - VIDEO_WINDOW_MILLIS, VIDEO_BATCH) else emptyList()
            if (pending.isEmpty() && items.isEmpty()) continue
            try {
                callSourceOrNull(source) { rt ->
                    var failures = 0
                    for (sub in pending) {
                        val recent = db.feed().recent(sub.source, sub.creatorId, CHANNEL_SAMPLE)
                        if (recent.isEmpty()) continue
                        val categories = recent.map { categoryOf(rt, it, writes, pause) }
                        if (null in categories) {
                            if (++failures >= MAX_FAILURES_IN_A_ROW) break else continue
                        }
                        failures = 0
                        writes.file(sub, channelCategory(categories.filterNotNull()))
                    }
                    failures = 0
                    for (item in items) {
                        if (categoryOf(rt, item, writes, pause) == null) {
                            if (++failures >= MAX_FAILURES_IN_A_ROW) break
                        } else {
                            failures = 0
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: a background pass must not fail its caller; the error log keeps the cause for the user to export
                CrashReports.error("auto-category", e)
            }
        }
    } finally {
        withContext(NonCancellable) { writes.flush() }
    }
    writes.filed
}

// why: a user group named like the category stays the user's; the category is its own row beside it. Runs inside the caller's transaction
private suspend fun Library.fileNow(sub: Subscription, category: String): Boolean {
    db.subscriptions().setCategory(sub.source, sub.creatorId, category)
    if (category.isEmpty()) return false
    val group = db.groups().byAutoCategory(category) ?: newCategory(category)
    db.groups().addMembers(listOf(GroupMember(group.id, sub.source, sub.creatorId)))
    return true
}

internal suspend fun Library.newCategory(category: String): Group = Group(id = categoryGroupId(category), name = category, position = db.groups().nextPosition(), autoCategory = category).let { it.copy(id = db.groups().insert(it)) }
