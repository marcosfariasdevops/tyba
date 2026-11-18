package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.openRuntime
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

public const val AUTO_CATEGORY_SETTING: String = "groups.autoCategory"

public fun Library.autoCategory(): Flow<Boolean> = db.settings().observe(AUTO_CATEGORY_SETTING).map { it == "true" }

public suspend fun Library.setAutoCategory(on: Boolean) {
    if (on) db.settings().put(Setting(AUTO_CATEGORY_SETTING, "true")) else db.settings().delete(AUTO_CATEGORY_SETTING)
    if (on) categorizeLater()
}

// why: one detail call per channel; the feed refresh and the subscribe button must not wait for it
internal fun Library.categorizeLater() {
    scope.launch { categorizePending() }
}

/**
 * With auto-grouping on, puts every subscription not looked at yet into the group for its source's category,
 * read from the detail of its newest feed item. A subscription is looked at once, so taking it out of the group sticks.
 * A failed detail call leaves it for the next run. Returns how many subscriptions it filed into a group.
 */
public suspend fun Library.categorizePending(): Int = categorizing.withLock {
    if (db.settings().get(AUTO_CATEGORY_SETTING) != "true") return 0
    var filed = 0
    val pending = db.subscriptions().list().filter { it.category == null && it.source != RSS_SOURCE }
    for ((source, subs) in pending.groupBy { it.source }) {
        val rt = try { openRuntime(source) } catch (e: CancellationException) { throw e } catch (e: Exception) { null } ?: continue
        rt.use {
            for (sub in subs) {
                val newest = db.feed().newest(sub.source, sub.creatorId) ?: continue
                val category = try {
                    rt.detail(newest.itemId).category?.trim().orEmpty()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    continue
                }
                if (file(sub, category)) filed++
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
