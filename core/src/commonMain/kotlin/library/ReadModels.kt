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
    /**
     * Group id -> the subscriptions it shows, in [subscriptions] order: every subscription for an all-channels group, the ones whose name or
     * creator name matches for a name-match group (ADR 0029), else its picked members; with the subscriptions linked with them, and narrowed
     * by the group's sources ([Group.includes]).
     */
    public val membersByGroup: Map<Long, List<Subscription>> by lazy {
        val picked = members.groupBy { it.groupId }.mapValues { (_, ms) -> ms.flatMap { links.siblings(SubKey(it.source, it.creatorId)) }.toSet() }
        groups.associate { g ->
            val keys = if (g.matchesByName) nameMatched(g) else picked[g.id].orEmpty()
            g.id to subscriptions.filter { g.includes(it.source, it.key in keys) }
        }
    }

    private fun nameMatched(g: Group): Set<SubKey> =
        subscriptions.filter { g.matchesName(it.name) || links.of(it.key)?.let { c -> g.matchesName(c.name) } == true }.flatMap { links.siblings(it.key) }.toSet()

    /** Subscription -> the user groups that list it or whose name rule takes it, in group order. */
    public val userGroupsOf: Map<SubKey, List<Group>> by lazy {
        val byId = userGroups.associateBy { it.id }
        val listed = members.mapNotNull { m -> byId[m.groupId]?.let { SubKey(m.source, m.creatorId) to it } }
        val matched = userGroups.filter { it.matchesByName }.flatMap { g -> membersOf(g.id).map { it.key to g } }
        (listed + matched).groupBy({ it.first }, { it.second }).mapValues { (_, gs) -> gs.distinct().sortedBy { it.position } }
    }

    /** Names of the user groups holding [key], except [editingGroupId], in group order. */
    public fun alsoIn(key: SubKey, editingGroupId: Long?): List<String> = userGroupsOf[key].orEmpty().filter { it.id != editingGroupId }.map { it.name }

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
