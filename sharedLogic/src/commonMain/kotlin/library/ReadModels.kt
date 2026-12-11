package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** What the groups screens, the group editor and the feed filter all combine. [channelCategories]: each channel's item categories, for rules on Categories. */
public data class GroupedSubscriptions(
    val groups: List<Group>,
    val members: List<GroupMember>,
    val subscriptions: List<Subscription>,
    val extensions: List<InstalledExtension>,
    val links: MediaLinks = MediaLinks.EMPTY,
    val bans: List<GroupBan> = emptyList(),
    val channelCategories: Map<SubKey, Set<String>> = emptyMap(),
    val exclusions: List<GroupExclusion> = emptyList(),
    val groupLinks: List<GroupMediaLink> = emptyList(),
) {
    private val added: Map<Long, Set<SubKey>> by lazy { members.groupBy({ it.groupId }, { SubKey(it.source, it.creatorId) }).mapValues { (_, ks) -> ks.toSet() } }
    private val banned: Map<Long, Set<SubKey>> by lazy { bans.groupBy({ it.groupId }, { SubKey(it.source, it.creatorId) }).mapValues { (_, ks) -> ks.toSet() } }
    private val ticked: Map<Long, Set<Long>> by lazy { groupLinks.groupBy({ it.groupId }, { it.linkId }).mapValues { (_, ids) -> ids.toSet() } }
    private val linked: Map<Long, Set<SubKey>> by lazy { ticked.mapValues { (_, ids) -> followedOf(ids) } }
    private val ruled: Map<Long, Set<SubKey>> by lazy { groups.associate { g -> g.id to (g.rule?.let(::matching) ?: emptySet()) } }
    private val excludes: Map<Long, Set<Long>> by lazy { exclusions.groupBy({ it.groupId }, { it.excludedGroupId }).mapValues { (_, ids) -> ids.toSet() } }
    private val base: Map<Long, Set<SubKey>> by lazy {
        groups.filter { !it.allChannels }.associate { g ->
            val keys = (ruled[g.id].orEmpty() + addedOf(g.id) + linkedOf(g.id)) - bannedOf(g.id)
            g.id to subscriptions.filter { g.includes(it.source, it.key in keys) }.mapTo(HashSet()) { it.key }
        }
    }
    private val leftOut: Map<Long, Set<SubKey>> by lazy { excludes.mapValues { (_, ids) -> ids.flatMapTo(HashSet()) { baseOf(it) } } }

    /** The followed members of the media links [ids], each once. */
    public fun followedOf(ids: Collection<Long>): Set<SubKey> = ids.mapNotNull(links::byId).flatMapTo(LinkedHashSet()) { l -> l.followed.map { it.key } }

    /** What a rule looks at for [sub]: its own name, description, tags and item categories; never a media link's (ADR 0006). */
    public fun factsOf(sub: Subscription): ChannelFacts = ChannelFacts(listOf(sub.name), sub.description, sub.tagList, channelCategories[sub.key].orEmpty())

    /** The subscriptions [rule] matches, before any source narrowing. */
    public fun matching(rule: GroupRule): Set<SubKey> = subscriptions.filter { rule.matches(factsOf(it)) }.mapTo(HashSet()) { it.key }

    /**
     * Whether [group]'s rule takes a channel not subscribed yet, on [source] with [facts]: it matches, within the group's sources, and the rule
     * of no group it leaves out (docs/library.md) takes it too.
     */
    public fun ruleTakesNew(group: Group, source: String, facts: ChannelFacts): Boolean {
        fun takes(g: Group) = g.includes(source, g.rule?.matches(facts) == true)
        return takes(group) && excludesOf(group.id).none { id -> groups.firstOrNull { it.id == id }?.takeIf { !it.allChannels }?.let(::takes) == true }
    }

    /** The channels the group's rule takes: its matches, less the ones it leaves out ([leftOutOf]); empty without a rule. */
    public fun matchedOf(groupId: Long): Set<SubKey> = ruled[groupId].orEmpty() - leftOutOf(groupId)

    /**
     * The group's channels before its own exclusions (docs/library.md): (matches + added + its media links' followed members) - banned, narrowed by its sources. Empty for an all-channels
     * group, which no group can leave out.
     */
    public fun baseOf(groupId: Long): Set<SubKey> = base[groupId].orEmpty()

    /** The ids of the groups whose channels [groupId]'s rule leaves out (docs/library.md). */
    public fun excludesOf(groupId: Long): Set<Long> = excludes[groupId].orEmpty()

    /** The channels [groupId]'s rule leaves out: the [baseOf] of each group it excludes. */
    public fun leftOutOf(groupId: Long): Set<SubKey> = leftOut[groupId].orEmpty()

    /** The channels added to the group by hand (for a category, the ones it holds). */
    public fun addedOf(groupId: Long): Set<SubKey> = added[groupId].orEmpty()

    /** The channels banned from the group; a ban wins over a match, an add and a ticked media link. */
    public fun bannedOf(groupId: Long): Set<SubKey> = banned[groupId].orEmpty()

    /** The ids of the media links ticked in the group (ADR 0006). */
    public fun groupMediaLinks(groupId: Long): Set<Long> = ticked[groupId].orEmpty()

    /** The followed members of the media links ticked in the group, before bans. */
    public fun linkedOf(groupId: Long): Set<SubKey> = linked[groupId].orEmpty()

    /** The user groups (not all-channels) that tick media link [linkId], in group order. */
    public fun groupsOfMediaLink(linkId: Long): List<Group> = userGroups.filter { !it.allChannels && linkId in groupMediaLinks(it.id) }

    /**
     * Group id -> the subscriptions it shows, in [subscriptions] order: every subscription for an all-channels group, else (matched + added +
     * the followed members of its ticked media links) - banned (ADR 0006 and docs/library.md), the matches less the ones it leaves out (docs/library.md); narrowed
     * by the group's sources ([Group.includes]).
     */
    public val membersByGroup: Map<Long, List<Subscription>> by lazy {
        groups.associate { g ->
            val keys = (matchedOf(g.id) + addedOf(g.id) + linkedOf(g.id)) - bannedOf(g.id)
            g.id to subscriptions.filter { g.includes(it.source, it.key in keys) }
        }
    }

    private val memberKeys: Map<Long, Set<SubKey>> by lazy { membersByGroup.mapValues { (_, ss) -> ss.map { it.key }.toSet() } }

    /** Why [key] is in the group: [GroupReason.MATCHED] when the rule takes it (also when added), else [GroupReason.ADDED] (by hand or through a ticked media link); null when not in it. */
    public fun reasonOf(groupId: Long, key: SubKey): GroupReason? = when {
        memberKeys[groupId]?.contains(key) != true -> null
        key in matchedOf(groupId) -> GroupReason.MATCHED
        else -> GroupReason.ADDED
    }

    /** Subscription -> the user groups that hold it (all-channels groups left out), in group order. */
    public val userGroupsOf: Map<SubKey, List<Group>> by lazy {
        userGroups.filter { !it.allChannels }.flatMap { g -> membersOf(g.id).map { it.key to g } }
            .groupBy({ it.first }, { it.second }).mapValues { (_, gs) -> gs.distinct().sortedBy { it.position } }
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

/** The name to show for [source]: [rssLabel] for RSS, [localLabel] for books on this device, else the installed extension's name, else [missing] (the id unless the screen has its own "missing" text). */
public fun sourceName(source: String, extensions: List<InstalledExtension>, rssLabel: String, missing: String = source, localLabel: String = "On this device"): String = if (source == RSS_SOURCE) {
    rssLabel
} else if (source == LOCAL_SOURCE) {
    localLabel
} else {
    extensions.firstOrNull { it.id == source }?.name ?: missing
}

/** Why a channel is in a group. */
public enum class GroupReason { MATCHED, ADDED }

private class GroupRows(val groups: List<Group>, val members: List<GroupMember>, val bans: List<GroupBan>, val exclusions: List<GroupExclusion>, val links: List<GroupMediaLink>)

// why: the categories query reads the whole feed on every feed write, so it runs only while some rule looks at categories
@OptIn(ExperimentalCoroutinesApi::class)
public fun Library.groupedSubscriptions(): Flow<GroupedSubscriptions> {
    val rows = combine(db.groups().observe(), db.groups().observeMembers(), db.groups().observeBans(), db.groups().observeExclusions(), db.groups().observeMediaLinks(), ::GroupRows)
    val categories = db.groups().observe().map { gs -> gs.any { RuleField.CATEGORIES in it.rule?.fields.orEmpty() } }.distinctUntilChanged()
        .flatMapLatest { needed -> if (needed) channelCategories() else flowOf(emptyMap()) }
    return combine(rows, db.subscriptions().observe(), db.extensions().observeInstalled(), linkRows(), categories) { r, s, e, (c, l), k ->
        GroupedSubscriptions(r.groups, r.members, s, e, mediaLinks(c, l, s), r.bans, k, r.exclusions, r.links)
    }
}

/** Each channel's item categories (non-blank), kept up to date. */
public fun Library.channelCategories(): Flow<Map<SubKey, Set<String>>> = db.itemCategories().observeByCreator().map(::categoriesByChannel)

private fun categoriesByChannel(rows: List<CreatorCategory>): Map<SubKey, Set<String>> = rows.groupBy({ SubKey(it.source, it.creatorId) }, { it.category }).mapValues { (_, cs) -> cs.toSet() }

/** [groupedSubscriptions] read once, through the DAOs, so it can run inside a write transaction. */
internal suspend fun Library.groupModel(): GroupedSubscriptions {
    val subs = db.subscriptions().list()
    return GroupedSubscriptions(
        db.groups().list(), db.groups().listMembers(), subs, emptyList(), mediaLinks(db.mediaLinks().list(), db.mediaLinks().listMembers(), subs),
        db.groups().listBans(), categoriesByChannel(db.itemCategories().listByCreator()), db.groups().listExclusions(), db.groups().listMediaLinks(),
    )
}

public fun Library.installedExtensions(): Flow<List<InstalledExtension>> = db.extensions().observeInstalled()

/** The user's groups, without the categories. */
public fun Library.groups(): Flow<List<Group>> = db.groups().observeUserGroups()
public fun Library.extensionRepos(): Flow<List<Repo>> = db.extensions().observeRepos()
public fun Library.grants(): Flow<List<Grant>> = db.extensions().observeGrants()
