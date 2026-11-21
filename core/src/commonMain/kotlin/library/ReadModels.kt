package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** What the groups screens, the group editor and the feed filter all combine. */
public data class GroupedSubscriptions(
    val groups: List<Group>,
    val members: List<GroupMember>,
    val subscriptions: List<Subscription>,
    val extensions: List<InstalledExtension>,
    val links: CreatorLinks = CreatorLinks.EMPTY,
) {
    /** Group id -> the subscriptions it shows, in [subscriptions] order: every subscription for an all-channels group, else its picked members and the subscriptions linked with them; both narrowed by the group's sources ([Group.includes]). */
    public val membersByGroup: Map<Long, List<Subscription>> by lazy {
        val picked = members.groupBy { it.groupId }.mapValues { (_, ms) -> ms.flatMap { links.siblings(SubKey(it.source, it.creatorId)) }.toSet() }
        groups.associate { g ->
            val keys = picked[g.id].orEmpty()
            g.id to subscriptions.filter { g.includes(it.source, it.key in keys) }
        }
    }

    /** The groups the user made, in their order. */
    public val userGroups: List<Group> by lazy { groups.filter { !it.isCategory } }

    /** The categories auto-grouping made, most members first. */
    public val categories: List<Group> by lazy { groups.filter { it.isCategory }.sortedByDescending { countOf(it.id) } }

    /** Empty for an unknown id. */
    public fun membersOf(groupId: Long): List<Subscription> = membersByGroup[groupId].orEmpty()
    public fun countOf(groupId: Long): Int = membersOf(groupId).size
}

/** The name to show for [source]: [rssLabel] for RSS, else the installed extension's name, else [missing] (the id unless the screen has its own "missing" text). */
public fun sourceName(source: String, extensions: List<InstalledExtension>, rssLabel: String, missing: String = source): String =
    if (source == RSS_SOURCE) rssLabel else extensions.firstOrNull { it.id == source }?.name ?: missing

public fun Library.groupedSubscriptions(): Flow<GroupedSubscriptions> =
    combine(db.groups().observe(), db.groups().observeMembers(), db.subscriptions().observe(), db.extensions().observeInstalled(), linkRows()) { g, m, s, e, (c, l) ->
        GroupedSubscriptions(g, m, s, e, creatorLinks(c, l, s))
    }

public fun Library.installedExtensions(): Flow<List<InstalledExtension>> = db.extensions().observeInstalled()
/** The user's groups, without the categories. */
public fun Library.groups(): Flow<List<Group>> = db.groups().observeUserGroups()
public fun Library.extensionRepos(): Flow<List<Repo>> = db.extensions().observeRepos()
public fun Library.grants(): Flow<List<Grant>> = db.extensions().observeGrants()
