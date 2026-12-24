package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CreatorCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupBan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.categoryGroupId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.isCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.familiesBySubscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.includes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.settledTypeCounts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.linkRows
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.rememberUrlId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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

    /** The groups with their members, bans, exclusions, ticked media links and the subscriptions, what the groups screens, the group editor and the feed filter all combine. */
    public fun grouped(): Flow<GroupedSubscriptions>

    /** Each channel's item categories (non-blank), kept up to date. */
    public fun channelCategories(): Flow<Map<SubKey, Set<String>>>

    /** The Feed's and the Subscriptions list's [ScopeChoices], updated as groups, categories or the category mode change. */
    public fun scopeChoices(): Flow<ScopeChoices>

    /**
     * [scopeChoices] narrowed to [kind]: under a family's feed, only user groups with a member in that family by its items, and
     * only categories of the family (by video, its items; by channel, its subscriptions), hidden categories left out as by channel.
     * A mixed kind ([FeedKind.DYNAMIC]) keeps every group and category.
     */
    public fun scopeChoices(kind: FeedKind): Flow<ScopeChoices>

    public suspend fun setAutoCategory(on: Boolean)

    public suspend fun setVideoCategories(on: Boolean)

    /** Which auto-grouping is on; kept as the two switches, so settings and backups from before the choice keep working (per video wins when both are on). */
    public fun categoryMode(): Flow<CategoryMode>

    public suspend fun setCategoryMode(mode: CategoryMode)

    /** Each subscription's categories under [mode]: its channel category, or its items' categories. */
    public fun subscriptionCategories(mode: CategoryMode): Flow<Map<SubKey, Set<String>>>

    /** The [categoryMode] with the categories the filter offers under it, most used first. */
    public fun filterCategoriesMostUsedFirst(): Flow<Pair<CategoryMode, List<String>>>

    /** Feed categories with at least one item, most items first. */
    public fun feedCategories(): Flow<List<String>>

    /**
     * Reads the source's category of items through their detail, cached per item, for whichever switch is on:
     * auto-grouping puts every subscription not looked at yet into the group for the most common category of its
     * [CHANNEL_SAMPLE] newest items (looked at once, so taking it out of the group sticks); video categories fills in
     * up to [VIDEO_BATCH] items per source from the last 30 days, newest first. A failed call is retried on the next run.
     * A source under heavy load waits for the refresh round, takes only channels refreshed without error and pauses between calls.
     * Results are written in batches. Returns how many subscriptions it filed into a group.
     */
    public suspend fun categorizePending(): Int

    /** [categorizePending] in the background: one detail call per item, so the feed refresh and the subscribe button must not wait for it. */
    public fun categorizeLater()

    /** The write half of [SubscriptionRepository.subscribe] for any kind: creates [newGroups], writes [row] when missing and ticks the groups, in one transaction. */
    public suspend fun addSubscription(row: Subscription, groupIds: Set<Long>, newGroups: List<String>): List<Long>
}

internal class RoomGroupRepository(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val sourceCalls: SourceCalls,
    private val networkPolicy: NetworkPolicy,
    // why: auto-grouping waits out a refresh round on a source under heavy load; the round's state, not the feed repository, which reads the groups
    private val refreshState: RefreshState,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val backgroundScope: CoroutineScope,
    private val inbox: InboxRecorder,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    private val views: SavedViewRepository,
) : GroupRepository {
    private val categorizing = Mutex()

    override fun userGroups(): Flow<List<Group>> = db.groups().observeUserGroups()

    override fun bySubscription(): Flow<Map<SubKey, List<Group>>> = grouped().map { it.userGroupsOf }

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
            val group = checked(Group(name = cleanName(db, name, 0), position = db.groups().nextPosition(), types = types, sources = sources, allChannels = allChannels).withRule(rule))
            val id = db.groups().insert(group)
            if (!allChannels) {
                db.groups().addMembers(members(id, members))
                db.groups().addBans(bans(id, banned))
                storeExclusions(db, group.copy(id = id), excluded)
                storeMediaLinks(db, id, mediaLinks)
            }
            id
        }
    }

    override suspend fun update(group: Group, added: Collection<SubKey>, banned: Collection<SubKey>, excluded: Collection<Long>, mediaLinks: Collection<Long>) = renaming(group.id) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val current = db.groups().get(group.id) ?: return@immediateTransaction
                val updated = checked(group.copy(name = cleanName(db, group.name, group.id), position = current.position))
                db.groups().update(listOf(updated))
                db.groups().clearMembers(group.id)
                db.groups().clearBans(group.id)
                db.groups().clearExclusions(group.id)
                db.groups().clearMediaLinks(group.id)
                if (!updated.allChannels) {
                    db.groups().addMembers(members(group.id, added))
                    db.groups().addBans(bans(group.id, banned))
                    storeExclusions(db, updated, excluded)
                    storeMediaLinks(db, group.id, mediaLinks)
                }
            }
        }
    }

    // why: a saved view finds a group by name once its id is another, so the views follow a new name
    private suspend fun renaming(id: Long, write: suspend () -> Unit) {
        val before = db.groups().get(id)?.name
        write()
        val after = db.groups().get(id)?.name
        if (before != null && after != null && before != after) views.renameGroup(id, before, after)
    }

    override suspend fun rename(id: Long, name: String) = renaming(id) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val g = db.groups().get(id) ?: return@immediateTransaction
                db.groups().update(listOf(g.copy(name = cleanName(db, name, id))))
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
            tx.immediateTransaction { applyTicks(groupModel(db), keys, groupIds, mediaLinks) }
        }
    }

    override suspend fun setMediaLinks(groupId: Long, linkIds: Set<Long>) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val g = db.groups().get(groupId) ?: return@immediateTransaction
                db.groups().clearMediaLinks(groupId)
                if (!g.allChannels && !g.isCategory) storeMediaLinks(db, groupId, linkIds)
            }
        }
    }

    override suspend fun setCategoryHidden(category: String, hidden: Boolean) {
        val now = prefs.prefValue(HiddenCategoriesPref)
        prefs.set(HiddenCategoriesPref, if (hidden) now + category else now - category)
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
        prefs.set(HiddenCategoriesPref, emptySet())
    }

    override suspend fun splitCategoriesOnce(): Boolean {
        if (prefs.prefValue(CategoriesSplitPref)) return false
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
                    val rebuilt = newCategory(db, category)
                    db.groups().addMembers(ofCategory.map { GroupMember(rebuilt.id, it.source, it.creatorId) })
                }
                kept
            }
        }
        prefs.set(CategoriesSplitPref, true)
        return kept
    }

    // why: the categories query reads the whole feed on every feed write, so it runs only while some rule looks at categories
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun grouped(): Flow<GroupedSubscriptions> {
        val rows = combine(db.groups().observe(), db.groups().observeMembers(), db.groups().observeBans(), db.groups().observeExclusions(), db.groups().observeMediaLinks(), ::GroupRows)
        val categories = db.groups().observe().map { gs -> gs.any { RuleField.CATEGORIES in it.rule?.fields.orEmpty() } }.distinctUntilChanged()
            .flatMapLatest { needed -> if (needed) channelCategories() else flowOf(emptyMap()) }
        return combine(rows, db.subscriptions().observe(), db.extensions().observeInstalled(), db.linkRows(), categories) { r, s, e, (c, l), k ->
            GroupedSubscriptions(r.groups, r.members, s, e, mediaLinks(c, l, s), r.bans, k, r.exclusions, r.links)
        }
    }

    override fun channelCategories(): Flow<Map<SubKey, Set<String>>> = db.itemCategories().observeByCreator().map(::categoriesByChannel)

    override fun scopeChoices(): Flow<ScopeChoices> = combine(userGroups(), filterCategoriesMostUsedFirst()) { groups, (mode, categories) -> ScopeChoices(groups, mode, categories) }

    override fun scopeChoices(kind: FeedKind): Flow<ScopeChoices> {
        if (!kind.isFamily) return scopeChoices()
        return combine(grouped(), db.settledTypeCounts(), filterCategoriesMostUsedFirst(kind)) { grouped, counts, (mode, categories) ->
            val families = familiesBySubscription(counts)
            val groups = grouped.userGroups.filter { g -> grouped.membersOf(g.id).any { s -> kind in families[s.key].orEmpty() } }
            ScopeChoices(groups, mode, categories)
        }
    }

    override suspend fun setAutoCategory(on: Boolean): Unit = setCategorySwitch(AutoCategoryPref, on)

    override suspend fun setVideoCategories(on: Boolean): Unit = setCategorySwitch(VideoCategoriesPref, on)

    private suspend fun setCategorySwitch(p: Pref<Boolean>, on: Boolean) {
        prefs.set(p, on)
        if (on) categorizeLater()
    }

    override fun categoryMode(): Flow<CategoryMode> = combine(prefs.pref(AutoCategoryPref), prefs.pref(VideoCategoriesPref)) { channel, video ->
        when {
            video -> CategoryMode.VIDEO
            channel -> CategoryMode.CHANNEL
            else -> CategoryMode.OFF
        }
    }

    override suspend fun setCategoryMode(mode: CategoryMode) {
        setCategorySwitch(AutoCategoryPref, mode == CategoryMode.CHANNEL)
        setCategorySwitch(VideoCategoriesPref, mode == CategoryMode.VIDEO)
    }

    override fun subscriptionCategories(mode: CategoryMode): Flow<Map<SubKey, Set<String>>> = when (mode) {
        CategoryMode.OFF -> flowOf(emptyMap())

        CategoryMode.CHANNEL -> db.subscriptions().observe().map { subs ->
            subs.mapNotNull { s -> s.category?.takeIf { it.isNotEmpty() }?.let { s.key to setOf(it) } }.toMap()
        }

        CategoryMode.VIDEO -> db.itemCategories().observeByCreator().map { rows ->
            rows.groupBy({ SubKey(it.source, it.creatorId) }, { it.category }).mapValues { it.value.toSet() }
        }
    }

    override fun filterCategoriesMostUsedFirst(): Flow<Pair<CategoryMode, List<String>>> = filterCategoriesMostUsedFirst(FeedKind.DYNAMIC)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun filterCategoriesMostUsedFirst(kind: FeedKind): Flow<Pair<CategoryMode, List<String>>> = categoryMode().flatMapLatest { mode ->
        when (mode) {
            CategoryMode.VIDEO -> if (kind.isFamily) db.itemCategories().observeMostUsedOfTypes(kind.types.map { it.name }, kind.series) else feedCategories()

            CategoryMode.CHANNEL -> if (kind.isFamily) {
                combine(subscriptionCategories(mode), db.settledTypeCounts(), prefs.pref(HiddenCategoriesPref)) { byKey, counts, hidden ->
                    val families = familiesBySubscription(counts)
                    mostUsedCategories(byKey.filterKeys { kind in families[it].orEmpty() }, hidden)
                }
            } else {
                combine(subscriptionCategories(mode), prefs.pref(HiddenCategoriesPref)) { byKey, hidden -> mostUsedCategories(byKey, hidden) }
            }

            CategoryMode.OFF -> flowOf(emptyList())
        }.map { mode to it }
    }

    override fun categorizeLater() {
        backgroundScope.launch { categorizePending() }
    }

    override fun feedCategories(): Flow<List<String>> = db.itemCategories().observeMostUsed()

    private suspend fun categoryOf(rt: ExtensionRuntime, item: FeedItem, writes: CategoryWrites, pause: Long = 0): String? {
        writes.cached(item)?.let { return it }
        db.itemCategories().get(item.source, item.itemId)?.let { return it }
        if (pause > 0) delay(pause)
        // why: scheduled (the auto-category pass, whose own runCatchingContained logs an Error); an item the source cannot describe stays uncategorized
        val category = runCatchingExceptions {
            rt.detail(item.itemId).category?.trim().orEmpty()
        }.getOrElse { return null }
        writes.put(ItemCategory(item.source, item.itemId, category))
        return category
    }

    override suspend fun categorizePending(): Int = categorizing.withLock {
        val channels = prefs.prefValue(AutoCategoryPref)
        val videos = prefs.prefValue(VideoCategoriesPref)
        if (!channels && !videos) return 0
        val writes = CategoryWrites(db)
        val subs = db.subscriptions().list().filter { it.source != RSS_SOURCE && it.kind == SubscriptionKind.CHANNEL }
        try {
            for ((source, ofSource) in subs.groupBy { it.source }) {
                val heavy = networkPolicy.isHeavyLoad(source)
                if (heavy) refreshState.updates.first { !it.running }
                val pause = if (heavy) HEAVY_CATEGORY_PAUSE_MILLIS else 0
                val pending = if (channels) ofSource.filter { it.category == null && (!heavy || (it.lastRefreshMillis != null && !it.failed)) } else emptyList()
                val items = if (videos) db.feed().uncategorized(source, clock() - VIDEO_WINDOW_MILLIS, VIDEO_BATCH) else emptyList()
                if (pending.isEmpty() && items.isEmpty()) continue
                runCatchingContained {
                    sourceCalls.callSourceOrNull(source) { rt ->
                        var failures = 0
                        for (sub in pending) {
                            val recent = db.feed().recent(sub.source, sub.creatorId, CHANNEL_SAMPLE)
                            if (recent.isEmpty()) continue
                            val categories = recent.map { categoryOf(rt, it, writes, pause) }
                            if (null in categories) {
                                if (++failures >= MAX_FAILURES_IN_A_ROW) break else continue
                            }
                            failures = 0
                            writes.file(sub, channelCategory(categories.filterNotNull()))
                        }
                        failures = 0
                        for (item in items) {
                            if (categoryOf(rt, item, writes, pause) == null) {
                                if (++failures >= MAX_FAILURES_IN_A_ROW) break
                            } else {
                                failures = 0
                            }
                        }
                    }
                }.onFailure { e ->
                    // why: a background pass must not fail its caller; the error log keeps the cause for the user to export
                    CrashReports.error("auto-category", e)
                }
            }
        } finally {
            withContext(NonCancellable) { writes.flush() }
        }
        writes.filed
    }

    /** Creates an empty group at the end inside the caller's transaction, with the name rules of [GroupRepository.create]. */
    private suspend fun createGroupNamed(name: String): Long = db.groups().insert(Group(name = cleanName(db, name, 0), position = db.groups().nextPosition()))

    /** [GroupRepository.setGroupsOfAll] against [model], inside the caller's transaction. */
    private suspend fun applyTicks(model: GroupedSubscriptions, keys: Collection<SubKey>, ticked: Set<Long>, mediaLinks: Collection<Long> = emptyList()) {
        val all = keys.toSet()
        for (g in model.userGroups) {
            if (g.allChannels) continue
            val matched = model.matchedOf(g.id)
            val isMatched = all.any { it in matched && g.includes(it.source, true) }
            if (g.id in ticked) {
                all.forEach { db.groups().removeBan(g.id, it.source, it.creatorId) }
                if (!isMatched) db.groups().addMembers(members(g.id, all))
                storeMediaLinks(db, g.id, mediaLinks)
            } else {
                all.forEach { db.groups().removeMember(g.id, it.source, it.creatorId) }
                if (isMatched) db.groups().addBans(bans(g.id, all))
                mediaLinks.forEach { db.groups().removeMediaLink(g.id, it) }
            }
        }
    }

    override suspend fun addSubscription(row: Subscription, groupIds: Set<Long>, newGroups: List<String>): List<Long> = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val ids = newGroups.map { createGroupNamed(it) }
            if (db.subscriptions().get(row.source, row.creatorId) == null) {
                db.subscriptions().upsert(row)
                rememberUrlId(db, clock, row.memberKey, row.url)
                inbox.followed(row.source, row.creatorId)
            }
            applyTicks(groupModel(db), listOf(row.key), groupIds + ids)
            ids
        }
    }
}

// why: a source that is down would otherwise take a failed detail call for every pending video
private const val MAX_FAILURES_IN_A_ROW = 3

private class GroupRows(val groups: List<Group>, val members: List<GroupMember>, val bans: List<GroupBan>, val exclusions: List<GroupExclusion>, val links: List<GroupMediaLink>)

private fun categoriesByChannel(rows: List<CreatorCategory>): Map<SubKey, Set<String>> = rows.groupBy({ SubKey(it.source, it.creatorId) }, { it.category }).mapValues { (_, cs) -> cs.toSet() }

private fun mostUsedCategories(byKey: Map<SubKey, Set<String>>, hidden: Set<String>): List<String> = byKey.values.flatten().filter { it !in hidden }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

/** [GroupRepository.grouped] read once, through the DAOs, so it can run inside a write transaction. */
internal suspend fun groupModel(db: TybaDatabase): GroupedSubscriptions {
    val subs = db.subscriptions().list()
    return GroupedSubscriptions(
        db.groups().list(), db.groups().listMembers(), subs, emptyList(), mediaLinks(db.mediaLinks().list(), db.mediaLinks().listMembers(), subs),
        db.groups().listBans(), categoriesByChannel(db.itemCategories().listByCreator()), db.groups().listExclusions(), db.groups().listMediaLinks(),
    )
}

/**
 * The import path, inside the caller's transaction: adds [keys] by hand to the user group named [name] (trimmed, found in any case), creating it
 * at the end when missing. A blank name does nothing; an all-channels group keeps no members. Returns whether a group took the call.
 */
internal suspend fun addToGroupNamed(db: TybaDatabase, name: String, keys: Collection<SubKey>): Boolean {
    val n = name.trim()
    if (n.isEmpty()) return false
    val group = db.groups().nameTaken(n, 0)
    val id = group?.id ?: db.groups().insert(Group(name = n, position = db.groups().nextPosition()))
    if (group?.allChannels != true) db.groups().addMembers(members(id, keys))
    return true
}

internal suspend fun newCategory(db: TybaDatabase, category: String): Group = Group(id = categoryGroupId(category), name = category, position = db.groups().nextPosition(), autoCategory = category).let { it.copy(id = db.groups().insert(it)) }

private suspend fun cleanName(db: TybaDatabase, name: String, exceptId: Long): String {
    val n = name.trim()
    require(n.isNotEmpty()) { "Group name is blank" }
    require(db.groups().nameTaken(n, exceptId) == null) { "Group name taken: $n" }
    return n
}

private fun members(id: Long, keys: Collection<SubKey>) = keys.distinct().map { GroupMember(id, it.source, it.creatorId) }
private fun bans(id: Long, keys: Collection<SubKey>) = keys.distinct().map { GroupBan(id, it.source, it.creatorId) }
private fun ticks(id: Long, linkIds: Collection<Long>) = linkIds.distinct().map { GroupMediaLink(id, it) }

// why: a stale id (a media link removed meanwhile) would fail the foreign key
private suspend fun storeMediaLinks(db: TybaDatabase, groupId: Long, linkIds: Collection<Long>) {
    if (linkIds.isEmpty()) return
    val known = db.mediaLinks().list().mapTo(HashSet()) { it.id }
    db.groups().addMediaLinks(ticks(groupId, linkIds.filter { it in known }))
}

// why: only a rule has matches to leave out, and an all-channels group or a category is never left out (docs/library.md)
private suspend fun storeExclusions(db: TybaDatabase, group: Group, excluded: Collection<Long>) {
    if (group.rule == null) return
    val allowed = db.groups().listUserGroups().filter { !it.allChannels && it.id != group.id }.mapTo(HashSet()) { it.id }
    db.groups().addExclusions(excluded.distinct().filter { it in allowed }.map { GroupExclusion(group.id, it) })
}

private fun checked(group: Group): Group {
    require(!(group.allChannels && GroupRule(group.ruleFields, group.ruleText, group.ruleRegex).isActive)) { "A group cannot hold all channels and have a rule" }
    return group.withRule(group.rule)
}
