package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.flow.Flow

/** Categories the user hid from the chips (by their source name); backed up. */
public val HiddenCategoriesPref: Pref<Set<String>> = Pref(
    "groups.hiddenCategories", PrefScope.SYNCED, emptySet(),
    { it.sorted().joinToString("\n") },
    { v -> v.split("\n").filter { it.isNotEmpty() }.toSet() },
)

// why: synced, so a backup from before the split carries no flag and the restored groups are split on the next start
internal val CategoriesSplitPref: Pref<Boolean> = boolPref("groups.categoriesSplit", PrefScope.SYNCED, false)

public fun Library.hiddenCategories(): Flow<Set<String>> = pref(HiddenCategoriesPref)

public suspend fun Library.setCategoryHidden(category: String, hidden: Boolean) {
    val now = prefValue(HiddenCategoriesPref)
    set(HiddenCategoriesPref, if (hidden) now + category else now - category)
}

/**
 * A new user group with the category's current members, named [baseName] (the category's name unless the screen shows a
 * translated one), "<name> 2" and up when taken; independent afterwards. Returns the new group.
 */
public suspend fun Library.copyCategoryToGroup(categoryId: Long, baseName: String? = null): Group = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val category = db.groups().get(categoryId)?.takeIf { it.isCategory } ?: throw IllegalArgumentException("Not a category: $categoryId")
        val base = baseName?.trim()?.takeIf { it.isNotEmpty() } ?: category.name
        val name = generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base $it" }
            .first { db.groups().nameTaken(it, 0) == null }
        val group = Group(name = name, position = db.groups().nextPosition()).let { it.copy(id = db.groups().insert(it)) }
        db.groups().addMembers(db.groups().membersOf(categoryId).map { it.copy(groupId = group.id) })
        group
    }
}

/** Takes [key] out of the category for good: the channel counts as looked at with no category, so auto-grouping never files it again. */
public suspend fun Library.removeFromCategory(categoryId: Long, key: SubKey) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            db.groups().removeMember(categoryId, key.source, key.creatorId)
            db.subscriptions().setCategory(key.source, key.creatorId, "")
        }
    }
}

/** Deletes every category and forgets each channel's category, so turning auto-grouping on again looks them up afresh. */
public suspend fun Library.clearCategories() {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            db.groups().deleteCategories()
            db.subscriptions().clearCategories()
        }
    }
    set(HiddenCategoriesPref, emptySet())
}

/**
 * One-off: a category row (from before categories and user groups were kept apart) stays a category only when untouched:
 * named as the category, no types, sources or all channels, and members exactly the subscriptions with that category.
 * Any other becomes a user group; then every category the subscriptions name and no row holds is rebuilt from them. No network.
 * Returns whether any group was kept as the user's, for the one-time notice.
 */
public suspend fun Library.splitCategoriesOnce(): Boolean {
    if (prefValue(CategoriesSplitPref)) return false
    val kept = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val subs = db.subscriptions().list()
            var kept = false
            for (g in db.groups().list().filter { it.isCategory }) {
                val category = g.autoCategory!!
                val expected = subs.filter { it.category == category }.map { it.key }.toSet()
                val members = db.groups().membersOf(g.id).map { SubKey(it.source, it.creatorId) }.toSet()
                val untouched = g.name == category && g.types.isEmpty() && g.sources.isEmpty() && !g.allChannels && members == expected
                if (untouched) continue
                kept = true
                db.groups().update(listOf(g.copy(autoCategory = null)))
            }
            for ((category, ofCategory) in subs.filter { !it.category.isNullOrEmpty() }.groupBy { it.category!! }) {
                if (db.groups().byAutoCategory(category) != null) continue
                val rebuilt = newCategory(category)
                db.groups().addMembers(ofCategory.map { GroupMember(rebuilt.id, it.source, it.creatorId) })
            }
            kept
        }
    }
    set(CategoriesSplitPref, true)
    return kept
}
