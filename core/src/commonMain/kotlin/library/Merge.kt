package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection

public data class ImportResult(val added: Int, val existing: Int, val groups: Int, val skipped: Int = 0)

/** Adds [subs] that are not subscribed yet and puts members into groups by name (creating missing groups at the end). */
public suspend fun Library.mergeImport(
    subs: List<Subscription>,
    groups: List<Pair<String, List<SubKey>>> = emptyList(),
    skipped: Int = 0,
): ImportResult = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val now = clock()
        val unique = subs.distinctBy { it.key }
        val added = db.subscriptions().insertIgnore(unique.map { it.copy(addedAtMillis = now) }).count { it != -1L }
        val subscribed = db.subscriptions().list().map { it.key }.toSet()
        var touched = 0
        for ((name, keys) in groups) {
            val members = keys.filter { it in subscribed }.distinct()
            if (members.isEmpty()) continue
            val id = db.groups().byName(name)?.id ?: db.groups().insert(Group(name = name, position = db.groups().nextPosition()))
            db.groups().addMembers(members.map { GroupMember(id, it.source, it.creatorId) })
            touched++
        }
        ImportResult(added, unique.size - added, touched, skipped)
    }
}.also { if (it.added > 0) fetchMissingAvatarsLater() }
