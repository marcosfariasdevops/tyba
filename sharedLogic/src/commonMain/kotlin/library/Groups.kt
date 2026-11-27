package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private suspend fun Library.cleanName(name: String, exceptId: Long): String {
    val n = name.trim()
    require(n.isNotEmpty()) { "Group name is blank" }
    require(db.groups().nameTaken(n, exceptId) == null) { "Group name taken: $n" }
    return n
}

private fun members(id: Long, keys: Collection<SubKey>) = keys.distinct().map { GroupMember(id, it.source, it.creatorId) }
private fun bans(id: Long, keys: Collection<SubKey>) = keys.distinct().map { GroupBan(id, it.source, it.creatorId) }
private fun ticks(id: Long, linkIds: Collection<Long>) = linkIds.distinct().map { GroupMediaLink(id, it) }

// why: a stale id (a media link removed meanwhile) would fail the foreign key
private suspend fun Library.storeMediaLinks(groupId: Long, linkIds: Collection<Long>) {
    if (linkIds.isEmpty()) return
    val known = db.mediaLinks().list().mapTo(HashSet()) { it.id }
    db.groups().addMediaLinks(ticks(groupId, linkIds.filter { it in known }))
}

// why: only a rule has matches to leave out, and an all-channels group or a category is never left out (ADR 0042)
private suspend fun Library.storeExclusions(group: Group, excluded: Collection<Long>) {
    if (group.rule == null) return
    val allowed = db.groups().listUserGroups().filter { !it.allChannels && it.id != group.id }.mapTo(HashSet()) { it.id }
    db.groups().addExclusions(excluded.distinct().filter { it in allowed }.map { GroupExclusion(group.id, it) })
}

/** What a group rule can look at (ADR 0033). */
public enum class RuleField {
    /** The subscription's name; a media link's name is never matched (ADR 0071). */
    NAME,
    DESCRIPTION,

    /** The source's tags for the channel. */
    TAGS,

    /** The source categories of the channel's known items. */
    CATEGORIES,
}

/** What a rule matches one subscription against; [names] holds its own name. */
public class ChannelFacts(
    public val names: List<String>,
    public val description: String? = null,
    public val tags: List<String> = emptyList(),
    public val categories: Collection<String> = emptyList(),
) {
    internal fun of(field: RuleField): Collection<String> = when (field) {
        RuleField.NAME -> names
        RuleField.DESCRIPTION -> listOfNotNull(description)
        RuleField.TAGS -> tags
        RuleField.CATEGORIES -> categories
    }
}

/**
 * A group's rule over the checked [fields] (ADR 0033): [text] is comma-separated terms, a field matching when it contains any of them,
 * or with [regex] one regular expression found anywhere in a field. Both ignore case; an invalid regex matches nothing.
 */
public data class GroupRule(val fields: Set<RuleField>, val text: String, val regex: Boolean = false) {
    private val terms: Set<String> = if (regex) emptySet() else nameTermsOf(text)
    private val pattern: Regex? = if (regex && text.isNotBlank()) regexOrNull(text) else null

    /** Whether the rule can match anything: a field checked and some text. */
    public val isActive: Boolean get() = fields.isNotEmpty() && (if (regex) text.isNotBlank() else terms.isNotEmpty())

    /** The reason [text] is not a valid regex, for the editor; null when it is, or when [regex] is off. */
    public val error: String? get() = if (regex && text.isNotBlank()) regexError(text) else null

    public fun matches(facts: ChannelFacts): Boolean = isActive && fields.any { f -> facts.of(f).any(::matchesText) }

    private fun matchesText(value: String): Boolean =
        if (regex) pattern?.containsMatchIn(value) == true else terms.any { value.contains(it, ignoreCase = true) }
}

private fun regexOrNull(text: String): Regex? = try {
    Regex(text, RegexOption.IGNORE_CASE)
} catch (e: IllegalArgumentException) {
    null
}

private fun regexError(text: String): String? = try {
    Regex(text, RegexOption.IGNORE_CASE)
    null
} catch (e: IllegalArgumentException) {
    e.message?.lineSequence()?.firstOrNull()?.trim().orEmpty().ifEmpty { "Invalid regex" }
}

/** Splits what the user typed into rule terms: separated by commas, trimmed, blanks and repeats in any case dropped. */
public fun nameTermsOf(text: String): Set<String> =
    text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.toSet()

/** The group's rule, or null when it has none (all channels, nothing checked or no text). */
public val Group.rule: GroupRule? get() = if (allChannels) null else GroupRule(ruleFields, ruleText, ruleRegex).takeIf { it.isActive }

/** Writes [rule] into the group's columns; terms are stored tidied, a regex as typed. */
public fun Group.withRule(rule: GroupRule?): Group = when {
    rule == null -> copy(ruleFields = emptySet(), ruleText = "", ruleRegex = false)
    rule.regex -> copy(ruleFields = rule.fields, ruleText = rule.text, ruleRegex = true)
    else -> copy(ruleFields = rule.fields, ruleText = nameTermsOf(rule.text).joinToString(", "), ruleRegex = false)
}

private fun checked(group: Group): Group {
    require(!(group.allChannels && GroupRule(group.ruleFields, group.ruleText, group.ruleRegex).isActive)) { "A group cannot hold all channels and have a rule" }
    return group.withRule(group.rule)
}

/**
 * Creates a group: [members] (the channels added by hand), [banned] and [mediaLinks] (the ids of the ticked media links, ADR 0071) are kept
 * for a group that does not hold all channels; [excluded] (the ids of the user groups whose channels the rule leaves out, ADR 0042) only with a rule.
 */
public suspend fun Library.createGroup(
    name: String,
    types: Set<ContentType> = emptySet(),
    sources: Set<String> = emptySet(),
    allChannels: Boolean = false,
    members: Collection<SubKey> = emptyList(),
    rule: GroupRule? = null,
    banned: Collection<SubKey> = emptyList(),
    excluded: Collection<Long> = emptyList(),
    mediaLinks: Collection<Long> = emptyList(),
): Long = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val group = checked(Group(name = cleanName(name, 0), position = db.groups().nextPosition(), types = types, sources = sources, allChannels = allChannels).withRule(rule))
        val id = db.groups().insert(group)
        if (!allChannels) {
            db.groups().addMembers(members(id, members))
            db.groups().addBans(bans(id, banned))
            storeExclusions(group.copy(id = id), excluded)
            storeMediaLinks(id, mediaLinks)
        }
        id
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

/** Creates an empty group at the end inside the caller's transaction, with the name rules of [createGroup]. */
internal suspend fun Library.createGroupNamed(name: String): Long =
    db.groups().insert(Group(name = cleanName(name, 0), position = db.groups().nextPosition()))

/**
 * Saves [group] (its rule in its columns) with [added], [banned], [excluded] and [mediaLinks] (ticked media link ids) replacing what it had;
 * an all-channels group keeps none, and a group without a rule keeps no exclusions.
 */
public suspend fun Library.updateGroup(
    group: Group,
    added: Collection<SubKey>,
    banned: Collection<SubKey> = emptyList(),
    excluded: Collection<Long> = emptyList(),
    mediaLinks: Collection<Long> = emptyList(),
) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val current = db.groups().get(group.id) ?: return@immediateTransaction
            val updated = checked(group.copy(name = cleanName(group.name, group.id), position = current.position))
            db.groups().update(listOf(updated))
            db.groups().clearMembers(group.id)
            db.groups().clearBans(group.id)
            db.groups().clearExclusions(group.id)
            db.groups().clearMediaLinks(group.id)
            if (!updated.allChannels) {
                db.groups().addMembers(members(group.id, added))
                db.groups().addBans(bans(group.id, banned))
                storeExclusions(updated, excluded)
                storeMediaLinks(group.id, mediaLinks)
            }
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

public suspend fun Library.deleteGroup(id: Long) {
    db.groups().delete(id)
}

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

/** Sets the user groups of [key] as the Groups dialog ticks them; see [setGroupsOfAll]. */
public suspend fun Library.setGroupsOf(key: SubKey, groupIds: Set<Long>): Unit = setGroupsOfAll(listOf(key), groupIds)

/**
 * The Groups dialog (ADR 0033): for each user group that does not hold all channels, ticked ([groupIds]) lifts a ban on [keys] and adds them
 * unless the rule already matches; unticked drops the add and bans them when the rule matches. Ticking a subscription never pulls in the
 * other members of its media links (ADR 0071). [mediaLinks] (media link ids, the dialog of a media link row) are ticked in the ticked groups
 * and unticked in the others. Categories stay.
 */
public suspend fun Library.setGroupsOfAll(keys: Collection<SubKey>, groupIds: Set<Long>, mediaLinks: Collection<Long> = emptyList()) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction { applyTicks(groupModel(), keys, groupIds, mediaLinks) }
    }
}

/** [setGroupsOfAll] against [model], inside the caller's transaction. */
internal suspend fun Library.applyTicks(model: GroupedSubscriptions, keys: Collection<SubKey>, ticked: Set<Long>, mediaLinks: Collection<Long> = emptyList()) {
    val all = keys.toSet()
    for (g in model.userGroups) {
        if (g.allChannels) continue
        val matched = model.matchedOf(g.id)
        val isMatched = all.any { it in matched && g.includes(it.source, true) }
        if (g.id in ticked) {
            all.forEach { db.groups().removeBan(g.id, it.source, it.creatorId) }
            if (!isMatched) db.groups().addMembers(members(g.id, all))
            storeMediaLinks(g.id, mediaLinks)
        } else {
            all.forEach { db.groups().removeMember(g.id, it.source, it.creatorId) }
            if (isMatched) db.groups().addBans(bans(g.id, all))
            mediaLinks.forEach { db.groups().removeMediaLink(g.id, it) }
        }
    }
}

/** Replaces the media links ticked in group [groupId] with [linkIds] (ADR 0071); an all-channels group or a category keeps none. */
public suspend fun Library.setGroupMediaLinks(groupId: Long, linkIds: Set<Long>) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val g = db.groups().get(groupId) ?: return@immediateTransaction
            db.groups().clearMediaLinks(groupId)
            if (!g.allChannels && !g.isCategory) storeMediaLinks(groupId, linkIds)
        }
    }
}

/** [GroupedSubscriptions.userGroupsOf], kept up to date. */
public fun Library.groupsBySubscription(): Flow<Map<SubKey, List<Group>>> = groupedSubscriptions().map { it.userGroupsOf }
