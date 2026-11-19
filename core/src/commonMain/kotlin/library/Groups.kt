package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

private suspend fun Library.cleanName(name: String, exceptId: Long): String {
    val n = name.trim()
    require(n.isNotEmpty()) { "Group name is blank" }
    require(db.groups().nameTaken(n, exceptId) == null) { "Group name taken: $n" }
    return n
}

private fun members(id: Long, keys: Collection<SubKey>) = keys.distinct().map { GroupMember(id, it.source, it.creatorId) }

public suspend fun Library.createGroup(
    name: String,
    types: Set<ContentType> = emptySet(),
    sources: Set<String> = emptySet(),
    allChannels: Boolean = false,
    members: Collection<SubKey> = emptyList(),
): Long = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val id = db.groups().insert(Group(name = cleanName(name, 0), position = db.groups().nextPosition(), types = types, sources = sources, allChannels = allChannels))
        if (!allChannels) db.groups().addMembers(members(id, members))
        id
    }
}

public suspend fun Library.updateGroup(group: Group, members: Collection<SubKey>) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val current = db.groups().get(group.id) ?: return@immediateTransaction
            db.groups().update(listOf(group.copy(name = cleanName(group.name, group.id), position = current.position)))
            db.groups().clearMembers(group.id)
            if (!group.allChannels) db.groups().addMembers(members(group.id, members))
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

/** Sets the user groups of [key]; its categories stay. */
public suspend fun Library.setGroupsOf(key: SubKey, groupIds: Set<Long>) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            db.groups().clearUserGroupsOf(key.source, key.creatorId)
            db.groups().addMembers(groupIds.map { GroupMember(it, key.source, key.creatorId) })
        }
    }
}

/** Names of the user groups holding [key], except [editingGroupId], in [groups] order. */
public fun alsoIn(key: SubKey, editingGroupId: Long?, groups: List<Group>, members: List<GroupMember>): List<String> {
    val ids = members.filter { it.source == key.source && it.creatorId == key.creatorId }.map { it.groupId }.toSet()
    return groups.filter { it.id in ids && it.id != editingGroupId && !it.isCategory }.map { it.name }
}

public fun Library.groupsBySubscription(): Flow<Map<SubKey, List<Group>>> =
    combine(db.groups().observe(), db.groups().observeMembers()) { groups, members ->
        val byId = groups.associateBy { it.id }
        members.groupBy({ SubKey(it.source, it.creatorId) }, { byId[it.groupId] })
            .mapValues { (_, gs) -> gs.filterNotNull().filter { !it.isCategory }.sortedBy { it.position } }
    }
