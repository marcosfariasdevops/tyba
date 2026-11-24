package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.library.Group
import io.gitlab.marcosfariasdev.tyba.core.library.GroupRule
import io.gitlab.marcosfariasdev.tyba.core.library.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.RuleField
import io.gitlab.marcosfariasdev.tyba.core.library.SubKey
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.createGroup
import io.gitlab.marcosfariasdev.tyba.core.library.key
import io.gitlab.marcosfariasdev.tyba.core.library.rule
import io.gitlab.marcosfariasdev.tyba.core.library.updateGroup
import io.gitlab.marcosfariasdev.tyba.core.library.withRule
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

/** Which kinds of channel the editor's list shows, combined; channels in none of them (the ones to add from) always show. */
internal enum class ChannelFilter { MATCHED, ADDED, BANNED }

/** The group as it was opened, what [GroupDraft.isDirty] compares against. */
private class Opened(
    val name: String,
    val types: Set<ContentType>,
    val sources: Set<String>,
    val allChannels: Boolean,
    val rule: GroupRule?,
    val added: Set<SubKey>,
    val banned: Set<SubKey>,
    val excluded: Set<Long>,
    val group: Group,
)

/**
 * The group editor's draft of the user group [groupId] (null: a new one): the fields being edited, the group as it was opened, and the
 * rules the channel list and the save follow (ADR 0033 ticks, ADR 0042 groups left out, ADR 0027 a creator's subscriptions go together).
 * Plain snapshot state, so the editor renders it and [GroupsScreen] asks [isDirty] before dropping it. Nothing reads [model] until [load].
 */
@Stable
internal class GroupDraft(val groupId: Long?) {
    private var model by mutableStateOf<GroupedSubscriptions?>(null)
    private var opened by mutableStateOf<Opened?>(null)

    /** False until the first [load]; the editor shows only its bar until then. */
    val loaded: Boolean get() = opened != null

    /** Whether the rules below have a model to read: [loaded], and a [load] since this draft was made or restored. */
    val ready: Boolean get() = opened != null && model != null

    private var nameState by mutableStateOf("")
    /** The group's name; setting it clears [error]. */
    var name: String
        get() = nameState
        set(value) { nameState = value; error = null }
    var types by mutableStateOf<Set<ContentType>>(emptySet())
    var sources by mutableStateOf<Set<String>>(emptySet())
    var allChannels by mutableStateOf(false)
    var fields by mutableStateOf(setOf(RuleField.NAME))
    var ruleText by mutableStateOf("")
    var regex by mutableStateOf(false)
    /** The channels added by hand; changed only by [toggle]. */
    var added by mutableStateOf<Set<SubKey>>(emptySet())
        private set
    /** The channels banned; changed only by [toggle] and [unban]. */
    var banned by mutableStateOf<Set<SubKey>>(emptySet())
        private set
    var excluded by mutableStateOf<Set<Long>>(emptySet())
    var filters by mutableStateOf(setOf(ChannelFilter.MATCHED, ChannelFilter.ADDED))
    var query by mutableStateOf("")
    /** The last save's refusal, shown under the name; null when none. */
    var error by mutableStateOf<String?>(null)
        private set

    /**
     * Gives the latest read model, with each channel's item categories already in it. The first call takes the group as it is in [model]
     * as the draft's starting point (a new group starts empty, with fields {NAME}, filters {MATCHED, ADDED}); later calls only refresh the
     * channels and groups the rules read.
     */
    fun load(model: GroupedSubscriptions) {
        this.model = model
        if (opened != null) return
        val start = model.groups.firstOrNull { it.id == groupId } ?: Group(name = "", position = model.groups.size)
        val startAdded = model.members.filter { groupId != null && it.groupId == groupId }.map { SubKey(it.source, it.creatorId) }.toSet()
        val startBanned = model.bans.filter { groupId != null && it.groupId == groupId }.map { SubKey(it.source, it.creatorId) }.toSet()
        val startExcluded = groupId?.let(model::excludesOf).orEmpty()
        nameState = start.name
        types = start.types
        sources = start.sources
        allChannels = start.allChannels
        fields = start.ruleFields.ifEmpty { setOf(RuleField.NAME) }
        ruleText = start.ruleText
        regex = start.ruleRegex
        added = startAdded
        banned = startBanned
        excluded = startExcluded
        opened = Opened(start.name, start.types, start.sources, start.allChannels, start.rule, startAdded, startBanned, startExcluded, start)
    }

    /** The rule the fields make, null while it cannot match anything. */
    val rule: GroupRule? get() = GroupRule(fields, ruleText, regex).takeIf { it.isActive }

    /** Something differs from the group as it was opened. */
    val isDirty: Boolean
        get() {
            val o = opened ?: return false
            return name != o.name || types != o.types || sources != o.sources || allChannels != o.allChannels ||
                rule != o.rule || added != o.added || banned != o.banned || excluded != o.excluded
        }

    private val hasRule by derivedStateOf { rule != null }

    /** The user groups this group's rule can leave out (ADR 0042): not all-channels, not this group. */
    val others: List<Group> get() = model?.userGroups.orEmpty().filter { !it.allChannels && it.id != groupId }

    // why: derived, so typing in the name field does not run the rule over every channel
    private val ruleMatchedState by derivedStateOf {
        val m = model
        val r = rule
        if (m == null || r == null) emptySet() else m.matching(r)
    }

    /** The channels the rule matches, with their linked ones, before groups left out. */
    val ruleMatched: Set<SubKey> get() = ruleMatchedState

    private val leftOutInState by derivedStateOf {
        val m = model
        if (m == null || !hasRule) emptyMap()
        else others.filter { it.id in excluded }.flatMap { g -> m.baseOf(g.id).flatMap { m.links.siblings(it) }.distinct().map { it to g.name } }.groupBy({ it.first }, { it.second })
    }

    /** Left-out match to the names of the excluded groups holding it; empty without a rule. */
    val leftOutIn: Map<SubKey, List<String>> get() = leftOutInState

    private val matched by derivedStateOf { ruleMatched - leftOutIn.keys }
    private val addedAll by derivedStateOf { added.flatMap { model?.links?.siblings(it) ?: setOf(it) }.toSet() }
    private val bannedAll by derivedStateOf { banned.flatMap { model?.links?.siblings(it) ?: setOf(it) }.toSet() }

    /** The matches that count in the editor's tally: in the group's sources, once groups left out are gone. */
    fun matchedInSources(): Int = matched.count { inSources(it) }

    private fun siblings(key: SubKey) = model?.links?.siblings(key) ?: setOf(key)
    private fun inSources(key: SubKey) = sources.isEmpty() || key.source in sources

    fun isMember(key: SubKey): Boolean = (key in matched || key in addedAll) && key !in bannedAll && inSources(key)

    /** The same as ticking in the Groups dialog (ADR 0033): a member leaves (a match is banned), else it joins (a non-match is added). */
    fun toggle(key: SubKey) {
        val sibs = siblings(key)
        if (isMember(key)) {
            added = added - sibs
            if (key in matched) banned = banned + key
        } else {
            banned = banned - sibs
            if (key !in matched) added = added + key
        }
    }

    /** Takes [key] and its linked subscriptions off the ban list. */
    fun unban(key: SubKey) { banned = banned - siblings(key) }

    fun leftOut(key: SubKey): Boolean = key in ruleMatched && key in leftOutIn && inSources(key)

    /** Whether [key] is added by hand (or linked with one that is). */
    fun isAdded(key: SubKey): Boolean = key in addedAll

    private val membersState by derivedStateOf { model?.subscriptions.orEmpty().filter { isMember(it.key) } }

    /** The members, in subscription order. */
    val members: List<Subscription> get() = membersState

    private fun isListed(key: SubKey) = when {
        key in bannedAll -> false
        isMember(key) -> (ChannelFilter.MATCHED in filters && key in matched) || (ChannelFilter.ADDED in filters && key in addedAll)
        leftOut(key) -> ChannelFilter.MATCHED in filters
        else -> true
    }

    private val listedState by derivedStateOf { model?.subscriptions.orEmpty().filter { isListed(it.key) } }

    /** The subscriptions the list shows under [filters] (banned ones are never here). */
    val listed: List<Subscription> get() = listedState

    private val bannedListedState by derivedStateOf {
        if (ChannelFilter.BANNED in filters) model?.subscriptions.orEmpty().filter { it.key in bannedAll } else emptyList()
    }

    /** The banned subscriptions, when [ChannelFilter.BANNED] is on; else empty. */
    val bannedListed: List<Subscription> get() = bannedListedState

    /** Creates or updates the group; false with [error] set when the library refuses it. */
    suspend fun save(library: Library): Boolean {
        val o = checkNotNull(opened) { "save before load" }
        val saved = if (allChannels) null else rule
        try {
            if (groupId == null) library.createGroup(name, types, sources, allChannels, added, saved, banned, excluded)
            else {
                val base = model?.groups?.firstOrNull { it.id == groupId } ?: o.group
                library.updateGroup(base.copy(name = name, types = types, sources = sources, allChannels = allChannels).withRule(saved), added, banned, excluded)
            }
            return true
        } catch (e: IllegalArgumentException) {
            error = e.errorText()
            return false
        }
    }

    companion object {
        private fun keys(set: Set<SubKey>): List<String> = set.flatMap { listOf(it.source, it.creatorId) }
        private fun keysOf(list: List<String>): Set<SubKey> = list.chunked(2).map { (s, c) -> SubKey(s, c) }.toSet()
        private fun ruleList(r: GroupRule?): List<Any> = if (r == null) emptyList() else listOf(r.fields.map { it.name }, r.text, r.regex)

        @Suppress("UNCHECKED_CAST")
        private fun ruleOf(list: List<Any>): GroupRule? =
            if (list.isEmpty()) null else GroupRule((list[0] as List<String>).map(RuleField::valueOf).toSet(), list[1] as String, list[2] as Boolean)

        /** Saves the edited fields and the group as opened, so a recreated editor is as dirty as before. */
        @Suppress("UNCHECKED_CAST")
        val Saver: Saver<GroupDraft, Any> = Saver(
            save = { d ->
                val o = d.opened
                listOf(
                    listOfNotNull(d.groupId),
                    // why: the opened group's row is rebuilt from its saved parts, which are all a save and the dirty check read
                    if (o == null) emptyList<Any>() else listOf(
                        o.name, o.types.map { it.name }, o.sources.toList(), o.allChannels, ruleList(o.rule), keys(o.added), keys(o.banned), o.excluded.toList(),
                        o.group.id, o.group.position, o.group.autoCategory.orEmpty(), o.group.autoCategory != null,
                    ),
                    d.name, d.types.map { it.name }, d.sources.toList(), d.allChannels, d.fields.map { it.name }, d.ruleText, d.regex,
                    keys(d.added), keys(d.banned), d.excluded.toList(), d.filters.map { it.name }, d.query,
                )
            },
            restore = { raw ->
                val l = raw as List<Any>
                val id = (l[0] as List<Long>).firstOrNull()
                GroupDraft(id).also { d ->
                    val o = l[1] as List<Any>
                    if (o.isNotEmpty()) {
                        val types = (o[1] as List<String>).map(ContentType::valueOf).toSet()
                        val sources = (o[2] as List<String>).toSet()
                        val rule = ruleOf(o[4] as List<Any>)
                        val group = Group(
                            id = o[8] as Long, name = o[0] as String, position = o[9] as Int, types = types, sources = sources, allChannels = o[3] as Boolean,
                            autoCategory = (o[10] as String).takeIf { o[11] as Boolean },
                        ).let { if (rule == null) it else it.withRule(rule) }
                        d.opened = Opened(
                            o[0] as String, types, sources, o[3] as Boolean, rule, keysOf(o[5] as List<String>), keysOf(o[6] as List<String>),
                            (o[7] as List<Long>).toSet(), group,
                        )
                    }
                    d.nameState = l[2] as String
                    d.types = (l[3] as List<String>).map(ContentType::valueOf).toSet()
                    d.sources = (l[4] as List<String>).toSet()
                    d.allChannels = l[5] as Boolean
                    d.fields = (l[6] as List<String>).map(RuleField::valueOf).toSet()
                    d.ruleText = l[7] as String
                    d.regex = l[8] as Boolean
                    d.added = keysOf(l[9] as List<String>)
                    d.banned = keysOf(l[10] as List<String>)
                    d.excluded = (l[11] as List<Long>).toSet()
                    d.filters = (l[12] as List<String>).map(ChannelFilter::valueOf).toSet()
                    d.query = l[13] as String
                }
            },
        )
    }
}
