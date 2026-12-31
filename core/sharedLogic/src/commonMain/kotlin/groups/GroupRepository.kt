package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.mediaLinks
import kotlinx.coroutines.flow.Flow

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
