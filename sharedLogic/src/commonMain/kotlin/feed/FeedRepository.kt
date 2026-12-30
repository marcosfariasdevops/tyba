package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HeldType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.ChannelUpdate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.SourceOverview
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * The feed (docs/library.md): the subscriptions' uploads, the refresh rounds that fetch them, and the channel avatars and details
 * fetched beside them.
 */
public interface FeedRepository {
    /** Whether a refresh round runs and its progress, for every screen. */
    public val updates: StateFlow<UpdatesState>

    /**
     * The newest [limit] feed items that pass [filter], newest first, updated on every write. A [FeedFilter.groupId]
     * that no longer exists acts as no group. [text] is a [TextSearch][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch] over the title,
     * the channel and the series. Filtering and the limit run in SQL, so a write re-reads at most [limit] rows; hidden words and the content gate
     * make it read more as needed to fill the page, so fewer than [limit] items are all there are.
     */
    public fun items(filter: FeedFilter, limit: Int = FEED_PAGE, text: String = ""): Flow<List<FeedItem>>

    /** The Feed screen's list over [items], growing a page at a time. */
    public fun pager(scope: CoroutineScope, limit: Int = FEED_PAGE): FeedPager

    /** A feed item by its key, for a notification that opens it. */
    public suspend fun item(source: String, itemId: String): FeedItem?

    /**
     * One refresh round, one at a time: [RefreshMode.SMART] refreshes the subscriptions [planRound] finds due, most watched first;
     * [RefreshMode.ALL] every one. Progress counts the due ones. Smart updates off: every subscription, as before.
     * Per source the round decides heavy load and stores the source's stats; a source limit stops that source until its retry.
     */
    public suspend fun refresh(mode: RefreshMode = RefreshMode.SMART, trigger: RefreshTrigger = RefreshTrigger.USER, onProgress: (RefreshProgress) -> Unit = {}): RefreshResult

    /** Starts a [refresh] in the background scope unless one is running; a failure is dropped (the next round retries). */
    public fun refreshLater(mode: RefreshMode = RefreshMode.SMART, trigger: RefreshTrigger = RefreshTrigger.USER): Job?

    /** Stops the running [refresh] round: what it already fetched stays written, the channels it had not checked keep their schedule. No round: nothing happens. */
    public fun stopRefresh()

    /** Refreshes one subscription like [refresh] does; returns the error message or null on success (which clears lastError). */
    public suspend fun refreshSubscription(source: String, creatorId: String): String?

    /**
     * Typed causes of the last failed refresh per subscription that recovery can act on, in memory only and pruned when a subscription or its error is gone.
     * The persisted `lastError` stays the string shown by ordinary failures.
     */
    public val failureCauses: Flow<Map<SubKey, Throwable>>

    /** Whether any subscription is in the Frequent watch tier now. */
    public fun hasFrequentChannels(): Flow<Boolean>

    /** Every subscribed source's overview, most subscriptions first, again after every round and subscription change. */
    public fun updateOverview(): Flow<List<SourceOverview>>

    /** [source]'s channels with their tier, cadence and next check, in the order a round walks them. */
    public suspend fun channelUpdates(source: String): List<ChannelUpdate>

    /** The media families the feed holds items of now, for the kinds and the media chips the Feed offers with those of the Inbox (docs/ui.md). Again whenever the feed changes. */
    public fun followedFamilies(): Flow<Set<FeedKind>>

    /** The subscriptions per family, for Automatic (docs/library.md): each counts once by its most common content type, a channel of episodes as a series. Again whenever the feed changes. */
    public fun subscriptionFamilies(): Flow<Map<FeedKind, Int>>

    /**
     * The media families each subscription is offered under (docs/library.md): the one of its most common content type, Series beside or instead of
     * Videos when items of a series are among them. One with no feed items has no entry. Again whenever the feed changes.
     */
    public fun familiesByFollow(): Flow<Map<SubKey, Set<FeedKind>>>

    /** Each subscription's content types present in the feed, series apart, for the type chip's channel list. Again whenever the feed changes. */
    public fun subscriptionItemTypes(): Flow<Map<SubKey, Set<HeldType>>>

    /** Each subscription's upload frequency bucket, for the frequency chip's channel list. Again whenever the subscriptions change. */
    public fun subscriptionFrequencies(): Flow<Map<SubKey, UploadFrequency>>

    /**
     * The history entries per family last opened within [AUTOMATIC_WINDOW_MILLIS] before the repository's clock, for Automatic (docs/library.md):
     * each counts once by its [feedKind]. Again whenever history changes.
     */
    public fun consumedFamilies(): Flow<Map<FeedKind, Int>>

    /** Like [consumedFamilies], reading the window from [now]. */
    public fun consumedFamilies(now: () -> Long): Flow<Map<FeedKind, Int>>

    /**
     * Fetches creator() for every subscription without an avatar or a stored description whose source supports it, at most [AVATAR_CONCURRENCY]
     * at a time; saves each avatar, description and tags as they arrive (descriptions and tags feed group rules, docs/library.md).
     * A source under heavy load waits for the refresh round, takes only channels refreshed without error, one call at a time with a pause.
     * A failing call sets the lastError of a subscription that had no avatar. After [SILENT_CALLS] calls in a row with no answer the source is left
     * for a later run. Returns how many avatars were saved.
     */
    public suspend fun fetchMissingAvatars(): Int

    /** Starts [fetchMissingAvatars] in the background scope unless a run is already going; returns that run. */
    public fun fetchMissingAvatarsLater(): Job

    /**
     * Fetches the avatars of [onScreen] channels that have none and whose source is under heavy load (after an import the sweep
     * leaves them for later), one call at a time, each channel asked at most once per app run.
     */
    public fun fetchAvatarsOnScreen(onScreen: List<Subscription>): Job?
}
