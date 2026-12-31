package io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions

import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

public data class ImportResult(val added: Int, val existing: Int, val groups: Int, val skipped: Int = 0)

/**
 * The subscriptions (docs/library.md): the channels, series and RSS feeds the user follows, with their per-subscription switches.
 * Removing one takes its feed items, memberships and cached channel pages with it.
 */
public interface SubscriptionRepository {
    /** How many imports added subscriptions since start, so the Feed can go to the newest items after one. */
    public val imports: StateFlow<Int>

    public fun all(): Flow<List<Subscription>>

    /** [all] with each work once (ADR 0030): the follow of its first followed source stands for the others. */
    public fun follows(): Flow<List<Subscription>>

    public fun failed(): Flow<List<Subscription>>

    /** The follow of [creatorId], or of the work it is a source of when another source of that is the one followed (ADR 0030); null when neither is. */
    public fun of(source: String, creatorId: String): Flow<Subscription?>

    /**
     * Creates [newGroups], writes the row (when missing) and ticks [groupIds] plus the new groups as the Groups dialog does
     * ([GroupRepository.setGroupsOfAll]: an unticked group whose rule matches bans the channel) in one transaction, then fetches the uploads; with [awaitFetch] false it returns once the row is stored
     * and the fetch goes on in the app's background scope, its failure kept on the row. Returns the created group ids.
     */
    public suspend fun subscribe(source: String, creator: CreatorRef, groupIds: Set<Long>, newGroups: List<String> = emptyList(), awaitFetch: Boolean = true): List<Long>

    /** Feed items and memberships go with the row through the foreign-key cascade, the channel's cached pages with it; its media link members stay, unfollowed (ADR 0006). A series is unfollowed on every source of its work (ADR 0030). */
    public suspend fun remove(source: String, creatorId: String)

    /** [remove] for the follow of [creatorId] on [source] alone: the other sources of its work stay followed. */
    public suspend fun removeSource(source: String, creatorId: String)

    /** Adds [subs] that are not subscribed yet and puts members into groups by name (creating missing groups at the end). */
    public suspend fun importAll(
        subs: List<Subscription>,
        groups: List<Pair<String, List<SubKey>>> = emptyList(),
        skipped: Int = 0,
    ): ImportResult

    /** Follows the RSS or Atom feed at [input] (a URL, `https://` added when it has no scheme): reads it, writes the row and stores its items. */
    public suspend fun addRssFeed(input: String): Subscription

    /** Sets when [sub] notifies, on every followed source of its work (ADR 0030), as the two switches below. */
    public suspend fun setNotify(sub: Subscription, mode: NotifyMode)

    /** Shows or hides the pending entries of [sub] in the Inbox; they keep being recorded, and nothing is acknowledged. */
    public suspend fun setShowInInbox(sub: Subscription, shown: Boolean)

    /** Shows [sub], and every other followed source of its work, in Upcoming, or hides it there. */
    public suspend fun setShowInUpcoming(sub: Subscription, shown: Boolean)

    /** Sets or clears "always archive" for a subscription; only items published after now are archived (grill §5). */
    public suspend fun setAlwaysArchive(key: SubKey, on: Boolean)
}
