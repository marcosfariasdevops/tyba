package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.WriteBatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.newCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref

public const val AUTO_CATEGORY_SETTING: String = "groups.autoCategory"
public const val VIDEO_CATEGORY_SETTING: String = "feed.videoCategories"

internal const val CHANNEL_SAMPLE: Int = 5
internal const val VIDEO_WINDOW_MILLIS: Long = 30L * 24 * 60 * 60 * 1000
internal const val VIDEO_BATCH: Int = 200

public val AutoCategoryPref: Pref<Boolean> = boolPref(AUTO_CATEGORY_SETTING, PrefScope.SYNCED, false)
public val VideoCategoriesPref: Pref<Boolean> = boolPref(VIDEO_CATEGORY_SETTING, PrefScope.SYNCED, false)

public enum class CategoryMode { OFF, CHANNEL, VIDEO }

/** The most common non-blank category in [newestFirst]; a tie goes to the newer one. "" when none has one. */
internal fun channelCategory(newestFirst: List<String>): String {
    val named = newestFirst.filter { it.isNotEmpty() }
    val counts = named.groupingBy { it }.eachCount()
    return named.maxByOrNull { counts.getValue(it) }.orEmpty()
}

// why: categories and filings wait in a write batch and land in one transaction per batch; [cached] covers the ones not written yet
internal class CategoryWrites(private val db: TybaDatabase) {
    private sealed interface CategoryRow {
        data class Category(val entry: ItemCategory) : CategoryRow
        data class Filing(val sub: Subscription, val category: String) : CategoryRow
    }

    private val batch = WriteBatch<CategoryRow>(db, subscriptionOf = { (it as? CategoryRow.Filing)?.sub?.key }) { rows -> write(rows) }
    var filed = 0
        private set

    suspend fun cached(item: FeedItem): String? = (batch.lastPending { it is CategoryRow.Category && it.entry.source == item.source && it.entry.itemId == item.itemId } as CategoryRow.Category?)?.entry?.category

    suspend fun put(entry: ItemCategory) = batch.add(CategoryRow.Category(entry))

    suspend fun file(sub: Subscription, category: String) = batch.add(CategoryRow.Filing(sub, category))

    suspend fun flush() = batch.flush()

    private suspend fun write(rows: List<CategoryRow>) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                db.itemCategories().putAll(rows.filterIsInstance<CategoryRow.Category>().map { it.entry }.associateBy { it.source to it.itemId }.values.toList())
                for (row in rows) {
                    if (row is CategoryRow.Filing && db.fileNow(row.sub, row.category)) filed++
                }
            }
        }
    }
}

/** Pause before each detail call to a source under heavy load. */
public const val HEAVY_CATEGORY_PAUSE_MILLIS: Long = 1_000

// why: a user group named like the category stays the user's; the category is its own row beside it. Runs inside the caller's transaction
private suspend fun TybaDatabase.fileNow(sub: Subscription, category: String): Boolean {
    subscriptions().setCategory(sub.source, sub.creatorId, category)
    if (category.isEmpty()) return false
    val group = groups().byAutoCategory(category) ?: newCategory(category)
    groups().addMembers(listOf(GroupMember(group.id, sub.source, sub.creatorId)))
    return true
}
