package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private suspend fun Library.cleanName(name: String, exceptId: Long): String {
    val n = name.trim()
    require(n.isNotEmpty()) { "Group name is blank" }
    require(db.groups().nameTaken(n, exceptId) == null) { "Group name taken: $n" }
    return n
}

private fun members(id: Long, keys: Collection<SubKey>) = keys.distinct().map { GroupMember(id, it.source, it.creatorId) }

/** Splits what the user typed into name-match terms: separated by commas, trimmed, blanks and repeats in any case dropped. */
public fun nameTermsOf(text: String): Set<String> =
    text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.toSet()

/** A group whose channels are the ones whose name matches its terms (ADR 0029). */
public val Group.matchesByName: Boolean get() = nameTerms.isNotEmpty()

/** Whether [name] contains any of the group's name terms, ignoring case. */
public fun Group.matchesName(name: String): Boolean = nameTerms.any { name.contains(it, ignoreCase = true) }

/** A chosen-list group, the only kind that stores members. */
internal val Group.listsChannels: Boolean get() = !allChannels && !matchesByName

private fun checkedTerms(allChannels: Boolean, terms: Set<String>): Set<String> {
    val clean = nameTermsOf(terms.joinToString(","))
    require(!(allChannels && clean.isNotEmpty())) { "A group cannot hold all channels and match names" }
    return clean
}

/** Of [groupIds], the chosen-list groups, which alone take members by hand. */
internal suspend fun Library.listingGroups(groupIds: Collection<Long>): List<Long> = groupIds.filter { db.groups().get(it)?.listsChannels == true }

public suspend fun Library.createGroup(
    name: String,
    types: Set<ContentType> = emptySet(),
    sources: Set<String> = emptySet(),
    allChannels: Boolean = false,
    members: Collection<SubKey> = emptyList(),
    nameTerms: Set<String> = emptySet(),
): Long = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val terms = checkedTerms(allChannels, nameTerms)
        val group = Group(name = cleanName(name, 0), position = db.groups().nextPosition(), types = types, sources = sources, allChannels = allChannels, nameTerms = terms)
        val id = db.groups().insert(group)
        if (group.listsChannels) db.groups().addMembers(members(id, members))
        id
    }
}

public suspend fun Library.updateGroup(group: Group, members: Collection<SubKey>) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val current = db.groups().get(group.id) ?: return@immediateTransaction
            val updated = group.copy(name = cleanName(group.name, group.id), position = current.position, nameTerms = checkedTerms(group.allChannels, group.nameTerms))
            db.groups().update(listOf(updated))
            db.groups().clearMembers(group.id)
            if (updated.listsChannels) db.groups().addMembers(members(group.id, members))
        }
    }
}

public suspend fun Library.renameGroup(id: Long, name: String) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val g = db.groups().get(id) ?: return@immediateTransaction
            db.groups().update(listOf(g.copy(name = cleanName(name, id))))
        }
    }
}

public suspend fun Library.deleteGroup(id: Long) { db.groups().delete(id) }

public suspend fun Library.moveGroup(id: Long, toIndex: Int) {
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

/** Sets the chosen-list groups of [key]; its categories stay, and groups that take channels by a rule ignore [groupIds]. */
public suspend fun Library.setGroupsOf(key: SubKey, groupIds: Set<Long>) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            db.groups().clearUserGroupsOf(key.source, key.creatorId)
            db.groups().addMembers(listingGroups(groupIds).map { GroupMember(it, key.source, key.creatorId) })
        }
    }
}

/** [GroupedSubscriptions.userGroupsOf], kept up to date. */
public fun Library.groupsBySubscription(): Flow<Map<SubKey, List<Group>>> = groupedSubscriptions().map { it.userGroupsOf }
