package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef

/** Subscribes into [groupIds] (only groups with allChannels = false are written) and creates [newGroups] first, ticking them. The subscription row and memberships exist before the uploads fetch starts. Returns the ids of the created groups. */
public suspend fun Library.subscribe(source: String, creator: CreatorRef, groupIds: Set<Long>, newGroups: List<String> = emptyList()): List<Long> {
    // shortcut: not one transaction, so a bad later name leaves the earlier new groups created
    val created = newGroups.map { createGroup(it) }
    if (db.subscriptions().get(source, creator.id) == null) {
        db.subscriptions().upsert(Subscription(source, creator.id, creator.name, avatar = creator.avatar, addedAtMillis = clock()))
    }
    val explicit = groupIds.filter { id -> db.groups().get(id)?.allChannels == false }
    db.groups().addMembers((explicit + created).distinct().map { GroupMember(it, source, creator.id) })
    subscribe(source, creator)
    return created
}
