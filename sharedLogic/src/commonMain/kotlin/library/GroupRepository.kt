package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The user's groups and the categories auto-grouping files channels into (docs/library.md): the group, member, ban, exclusion and
 * group media link rows. A category is a group row with an `autoCategory`; the user's groups are the rest.
 */
public interface GroupRepository {
    /** The user's groups, without the categories. */
    public fun userGroups(): Flow<List<Group>>

    /** [GroupedSubscriptions.userGroupsOf], kept up to date. */
    public fun bySubscription(): Flow<Map<SubKey, List<Group>>>

    /**
     * Creates a group: [members] (the channels added by hand), [banned] and [mediaLinks] (the ids of the ticked media links, ADR 0006) are kept
     * for a group that does not hold all channels; [excluded] (the ids of the user groups whose channels the rule leaves out, docs/library.md) only with a rule.
     */
    public suspend fun create(
        name: String,
        types: Set<ContentType> = emptySet(),
        sources: Set<String> = emptySet(),
        allChannels: Boolean = false,
        members: Collection<SubKey> = emptyList(),
        rule: GroupRule? = null,
        banned: Collection<SubKey> = emptyList(),
        excluded: Collection<Long> = emptyList(),
        mediaLinks: Collection<Long> = emptyList(),
    ): Long

    /**
     * Saves [group] (its rule in its columns) with [added], [banned], [excluded] and [mediaLinks] (ticked media link ids) replacing what it had;
     * an all-channels group keeps none, and a group without a rule keeps no exclusions.
     */
    public suspend fun update(
        group: Group,
        added: Collection<SubKey>,
        banned: Collection<SubKey> = emptyList(),
        excluded: Collection<Long> = emptyList(),
        mediaLinks: Collection<Long> = emptyList(),
    )

    public suspend fun rename(id: Long, name: String)

    public suspend fun delete(id: Long)

    public suspend fun move(id: Long, toIndex: Int)

    /** Sets the user groups of [key] as the Groups dialog ticks them; see [setGroupsOfAll]. */
    public suspend fun setGroupsOf(key: SubKey, groupIds: Set<Long>)

    /**
     * The Groups dialog (docs/library.md): for each user group that does not hold all channels, ticked ([groupIds]) lifts a ban on [keys] and adds them
     * unless the rule already matches; unticked drops the add and bans them when the rule matches. Ticking a subscription never pulls in the
     * other members of its media links (ADR 0006). [mediaLinks] (media link ids, the dialog of a media link row) are ticked in the ticked groups
     * and unticked in the others. Categories stay.
     */
    public suspend fun setGroupsOfAll(keys: Collection<SubKey>, groupIds: Set<Long>, mediaLinks: Collection<Long> = emptyList())

    /** Replaces the media links ticked in group [groupId] with [linkIds] (ADR 0006); an all-channels group or a category keeps none. */
    public suspend fun setMediaLinks(groupId: Long, linkIds: Set<Long>)

    /** Hides or shows [category] (its source name) in the chips; see [HiddenCategoriesPref]. */
    public suspend fun setCategoryHidden(category: String, hidden: Boolean)

    /**
     * A new user group with the category's current members, named [baseName] (the category's name unless the screen shows a
     * translated one), "<name> 2" and up when taken; independent afterwards. Returns the new group.
     */
    public suspend fun copyCategoryToGroup(categoryId: Long, baseName: String? = null): Group

    /** Takes [key] out of the category for good: the channel counts as looked at with no category, so auto-grouping never files it again. */
    public suspend fun removeFromCategory(categoryId: Long, key: SubKey)

    /** Deletes every category and forgets each channel's category, so turning auto-grouping on again looks them up afresh. */
    public suspend fun clearCategories()

    /**
     * One-off: a category row (from before categories and user groups were kept apart) stays a category only when untouched:
     * named as the category, no types, sources or all channels, and members exactly the subscriptions with that category.
     * Any other becomes a user group; then every category the subscriptions name and no row holds is rebuilt from them. No network.
     * Returns whether any group was kept as the user's, for the one-time notice.
     */
    public suspend fun splitCategoriesOnce(): Boolean
}

// why: takes Library for what is not a group row yet: the subscriptions, the media links and the prefs
internal class RoomGroupRepository(private val library: Library) : GroupRepository {
    private val db get() = library.db

    override fun userGroups(): Flow<List<Group>> = db.groups().observeUserGroups()

    override fun bySubscription(): Flow<Map<SubKey, List<Group>>> = library.groupedSubscriptions().map { it.userGroupsOf }

    override suspend fun create(
        name: String,
        types: Set<ContentType>,
        sources: Set<String>,
        allChannels: Boolean,
        members: Collection<SubKey>,
        rule: GroupRule?,
        banned: Collection<SubKey>,
        excluded: Collection<Long>,
        mediaLinks: Collection<Long>,
    ): Long = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val group = checked(Group(name = db.cleanName(name, 0), position = db.groups().nextPosition(), types = types, sources = sources, allChannels = allChannels).withRule(rule))
            val id = db.groups().insert(group)
            if (!allChannels) {
                db.groups().addMembers(members(id, members))
                db.groups().addBans(bans(id, banned))
                db.storeExclusions(group.copy(id = id), excluded)
                db.storeMediaLinks(id, mediaLinks)
            }
            id
        }
    }

    override suspend fun update(group: Group, added: Collection<SubKey>, banned: Collection<SubKey>, excluded: Collection<Long>, mediaLinks: Collection<Long>) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val current = db.groups().get(group.id) ?: return@immediateTransaction
                val updated = checked(group.copy(name = db.cleanName(group.name, group.id), position = current.position))
                db.groups().update(listOf(updated))
                db.groups().clearMembers(group.id)
                db.groups().clearBans(group.id)
                db.groups().clearExclusions(group.id)
                db.groups().clearMediaLinks(group.id)
                if (!updated.allChannels) {
                    db.groups().addMembers(members(group.id, added))
                    db.groups().addBans(bans(group.id, banned))
                    db.storeExclusions(updated, excluded)
                    db.storeMediaLinks(group.id, mediaLinks)
                }
            }
        }
    }

    override suspend fun rename(id: Long, name: String) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val g = db.groups().get(id) ?: return@immediateTransaction
                db.groups().update(listOf(g.copy(name = db.cleanName(name, id))))
            }
        }
    }

    override suspend fun delete(id: Long) {
        db.groups().delete(id)
    }

    override suspend fun move(id: Long, toIndex: Int) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val list = db.groups().listUserGroups().toMutableList()
                val from = list.indexOfFirst { it.id == id }
                if (from < 0) return@immediateTransaction
                val g = list.removeAt(from)
                list.add(toIndex.coerceIn(0, list.size), g)
                db.groups().update(list.mapIndexed { i, x -> x.copy(position = i) })
            }
        }
    }

    override suspend fun setGroupsOf(key: SubKey, groupIds: Set<Long>): Unit = setGroupsOfAll(listOf(key), groupIds)

    override suspend fun setGroupsOfAll(keys: Collection<SubKey>, groupIds: Set<Long>, mediaLinks: Collection<Long>) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction { library.applyTicks(library.groupModel(), keys, groupIds, mediaLinks) }
        }
    }

    override suspend fun setMediaLinks(groupId: Long, linkIds: Set<Long>) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val g = db.groups().get(groupId) ?: return@immediateTransaction
                db.groups().clearMediaLinks(groupId)
                if (!g.allChannels && !g.isCategory) db.storeMediaLinks(groupId, linkIds)
            }
        }
    }

    override suspend fun setCategoryHidden(category: String, hidden: Boolean) {
        val now = library.prefValue(HiddenCategoriesPref)
        library.set(HiddenCategoriesPref, if (hidden) now + category else now - category)
    }

    override suspend fun copyCategoryToGroup(categoryId: Long, baseName: String?): Group = db.useWriterConnection { tx ->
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

    override suspend fun removeFromCategory(categoryId: Long, key: SubKey) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                db.groups().removeMember(categoryId, key.source, key.creatorId)
                db.subscriptions().setCategory(key.source, key.creatorId, "")
            }
        }
    }

    override suspend fun clearCategories() {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                db.groups().deleteCategories()
                db.subscriptions().clearCategories()
            }
        }
        library.set(HiddenCategoriesPref, emptySet())
    }

    override suspend fun splitCategoriesOnce(): Boolean {
        if (library.prefValue(CategoriesSplitPref)) return false
        val kept = db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val subs = db.subscriptions().list()
                var kept = false
                for (g in db.groups().list()) {
                    val category = g.autoCategory ?: continue
                    val expected = subs.filter { it.category == category }.map { it.key }.toSet()
                    val members = db.groups().membersOf(g.id).map { SubKey(it.source, it.creatorId) }.toSet()
                    val untouched = g.name == category && g.types.isEmpty() && g.sources.isEmpty() && !g.allChannels && g.rule == null && members == expected
                    if (untouched) continue
                    kept = true
                    db.groups().update(listOf(g.copy(autoCategory = null)))
                }
                for ((category, ofCategory) in subs.mapNotNull { s -> s.category?.takeIf { it.isNotEmpty() }?.let { it to s } }.groupBy({ it.first }, { it.second })) {
                    if (db.groups().byAutoCategory(category) != null) continue
                    val rebuilt = library.newCategory(category)
                    db.groups().addMembers(ofCategory.map { GroupMember(rebuilt.id, it.source, it.creatorId) })
                }
                kept
            }
        }
        library.set(CategoriesSplitPref, true)
        return kept
    }
}

/**
 * The import path, inside the caller's transaction: adds [keys] by hand to the user group named [name] (trimmed, found in any case), creating it
 * at the end when missing. A blank name does nothing; an all-channels group keeps no members. Returns whether a group took the call.
 */
internal suspend fun Library.addToGroupNamed(name: String, keys: Collection<SubKey>): Boolean {
    val n = name.trim()
    if (n.isEmpty()) return false
    val group = db.groups().nameTaken(n, 0)
    val id = group?.id ?: db.groups().insert(Group(name = n, position = db.groups().nextPosition()))
    if (group?.allChannels != true) db.groups().addMembers(members(id, keys))
    return true
}

/** Creates an empty group at the end inside the caller's transaction, with the name rules of [GroupRepository.create]. */
internal suspend fun Library.createGroupNamed(name: String): Long = db.groups().insert(Group(name = db.cleanName(name, 0), position = db.groups().nextPosition()))

/** [GroupRepository.setGroupsOfAll] against [model], inside the caller's transaction. */
internal suspend fun Library.applyTicks(model: GroupedSubscriptions, keys: Collection<SubKey>, ticked: Set<Long>, mediaLinks: Collection<Long> = emptyList()) {
    val all = keys.toSet()
    for (g in model.userGroups) {
        if (g.allChannels) continue
        val matched = model.matchedOf(g.id)
        val isMatched = all.any { it in matched && g.includes(it.source, true) }
        if (g.id in ticked) {
            all.forEach { db.groups().removeBan(g.id, it.source, it.creatorId) }
            if (!isMatched) db.groups().addMembers(members(g.id, all))
            db.storeMediaLinks(g.id, mediaLinks)
        } else {
            all.forEach { db.groups().removeMember(g.id, it.source, it.creatorId) }
            if (isMatched) db.groups().addBans(bans(g.id, all))
            mediaLinks.forEach { db.groups().removeMediaLink(g.id, it) }
        }
    }
}

private suspend fun TybaDatabase.cleanName(name: String, exceptId: Long): String {
    val n = name.trim()
    require(n.isNotEmpty()) { "Group name is blank" }
    require(groups().nameTaken(n, exceptId) == null) { "Group name taken: $n" }
    return n
}

private fun members(id: Long, keys: Collection<SubKey>) = keys.distinct().map { GroupMember(id, it.source, it.creatorId) }
private fun bans(id: Long, keys: Collection<SubKey>) = keys.distinct().map { GroupBan(id, it.source, it.creatorId) }
private fun ticks(id: Long, linkIds: Collection<Long>) = linkIds.distinct().map { GroupMediaLink(id, it) }

// why: a stale id (a media link removed meanwhile) would fail the foreign key
private suspend fun TybaDatabase.storeMediaLinks(groupId: Long, linkIds: Collection<Long>) {
    if (linkIds.isEmpty()) return
    val known = mediaLinks().list().mapTo(HashSet()) { it.id }
    groups().addMediaLinks(ticks(groupId, linkIds.filter { it in known }))
}

// why: only a rule has matches to leave out, and an all-channels group or a category is never left out (docs/library.md)
private suspend fun TybaDatabase.storeExclusions(group: Group, excluded: Collection<Long>) {
    if (group.rule == null) return
    val allowed = groups().listUserGroups().filter { !it.allChannels && it.id != group.id }.mapTo(HashSet()) { it.id }
    groups().addExclusions(excluded.distinct().filter { it in allowed }.map { GroupExclusion(group.id, it) })
}

private fun checked(group: Group): Group {
    require(!(group.allChannels && GroupRule(group.ruleFields, group.ruleText, group.ruleRegex).isActive)) { "A group cannot hold all channels and have a rule" }
    return group.withRule(group.rule)
}
