package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Media links (ADR 0006 and docs/library.md): the links and their members, a link's page, the copies matched across its members, the
 * source order copies are picked in, and the suggested links.
 */
public interface MediaLinkRepository {
    /** Every media link with its members, kept up to date. */
    public fun mediaLinks(): Flow<MediaLinks>

    /** Media link [id]; null once it is gone. */
    public fun mediaLink(id: Long): Flow<MediaLinkView?>

    /**
     * Makes a new media link of [a] and [b] and returns its id: named after [a], with [a]'s avatar. Never merges with an existing one, so
     * either may be in other links too. Throws [IllegalArgumentException] when both are the same member.
     */
    public suspend fun newMediaLink(a: NewMember, b: NewMember): Long

    /** Appends [member] to media link [id]; a member already in it stays where it is. Throws [IllegalArgumentException] for an unknown id. */
    public suspend fun addToMediaLink(id: Long, member: NewMember)

    /** Takes [key] out of media link [id]; a link left with fewer than two members goes, with its matches and group ticks. */
    public suspend fun removeFromMediaLink(id: Long, key: MemberKey)

    /** Moves [key] to index [to] (clamped) of media link [id]'s members. */
    public suspend fun moveMember(id: Long, key: MemberKey, to: Int)

    /** Renames media link [id] to [name], trimmed; throws [IllegalArgumentException] for a blank one. */
    public suspend fun renameMediaLink(id: Long, name: String)

    /** Shows [key]'s avatar for media link [id]. */
    public suspend fun setMediaLinkAvatar(id: Long, key: MemberKey)

    /** The feed items of media link [id]'s followed members, of any kind, newest first, Distractions applied. */
    public fun mediaLinkUploads(id: Long): Flow<List<FeedItem>>

    /**
     * Media link [id]'s page; null when the link does not exist. Each unfollowed, non-reference member is fetched once per collection (ADR
     * 0071 "An unfollowed member lives on the page only"), through the source cache (docs/network.md), and its cached name and avatar refreshed.
     * Each value of [retries] fetches the ones whose fetch failed again and leaves the others as they are.
     */
    public fun mediaLinkPage(id: Long, retries: Flow<*> = emptyFlow<Unit>()): Flow<MediaLinkPage?>

    /**
     * Follows member [key] of media link [id] with no groups ticked: a channel through [SubscriptionRepository.subscribe], a series through
     * [SeriesRepository.info] and [SeriesRepository.followSeries]. Throws [IllegalArgumentException] for a reference member or one not in the link.
     */
    public suspend fun followMember(id: Long, key: MemberKey)

    /** Unfollows member [key]: removes its subscription; it stays in media link [id] as an unfollowed member (ADR 0006). */
    public suspend fun unfollowMember(id: Long, key: MemberKey)

    /** The other copies of an item over its media links (ADR 0006), for the channel list (docs/library.md). */
    public suspend fun channelCopies(source: String, itemId: String): List<FeedItem>

    /** Every media link's matches, as the Feed applies them. */
    public fun matchIndex(): Flow<MatchIndex>

    /** Only media link [linkId]'s matches, for its page (ADR 0006). */
    public fun matchIndex(linkId: Long): Flow<MatchIndex>

    /** Every source in the order copies are picked in: the stored order, then RSS and the extensions in install order. */
    public fun sourceOrder(): Flow<List<String>>

    /** Stores [order] as the source order and picks every media link's copies again. */
    public suspend fun setSourceOrder(order: List<String>)

    /** Media link [id] plays its copies from [source] when it has one there; null follows the source order. */
    public suspend fun setPreferredSource(id: Long, source: String?)

    /** Rebuilds the match groups of every media link; a change to links, the source order or a sync batch calls it. */
    public suspend fun rematchAll()

    /**
     * Pairs of subscriptions that look like one channel or one work (ADR 0006 and docs/library.md): channel pairs with matching videos and series pairs
     * with similar titles, the most evidence first, then by the first one's name.
     */
    public fun linkSuggestions(): Flow<List<LinkSuggestion>>

    /**
     * Series [key]'s content type, as [seriesType] reads it: the most common type of its stored feed items, else the type cached on its
     * member rows; null for a channel, a reference member, or a series nothing is known of.
     */
    public suspend fun seriesTypeOf(key: MemberKey): ContentType?

    /** Never suggests [s]'s pair again. */
    public suspend fun dismissLinkSuggestion(s: LinkSuggestion)
}
