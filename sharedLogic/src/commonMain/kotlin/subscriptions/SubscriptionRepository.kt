package io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lacksSetUp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FirstFetches
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RssFeeds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.normalizeFeedUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.storeDetails
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.storedError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.toFeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.addToGroupNamed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.rememberUrlId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.listed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.followsOfWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.workFollows
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update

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

internal class RoomSubscriptionRepository(
    private val db: TybaDatabase,
    private val groupRepository: GroupRepository,
    private val channelRepository: ChannelRepository,
    private val feedRepository: FeedRepository,
    private val rssFeeds: RssFeeds,
    private val sourceCalls: SourceCalls,
    private val feedWrites: FeedWrites,
    private val copies: Copies,
    private val inbox: InboxRecorder,
    private val firstFetches: FirstFetches,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : SubscriptionRepository {
    private val importsFlow = MutableStateFlow(0)

    override val imports: StateFlow<Int> = importsFlow.asStateFlow()

    override fun all(): Flow<List<Subscription>> = db.subscriptions().observe()

    override fun failed(): Flow<List<Subscription>> = db.subscriptions().observeFailed()

    override fun follows(): Flow<List<Subscription>> = combine(all(), db.workSources().observeLinks().distinctUntilChanged()) { subs, links ->
        val leading = workFollows(subs, links)
        subs.filter { leading[it.key]?.key in setOf(null, it.key) }
    }.distinctUntilChanged()

    override fun of(source: String, creatorId: String): Flow<Subscription?> = combine(all(), db.workSources().observeLinks().distinctUntilChanged()) { subs, links ->
        subs.firstOrNull { it.source == source && it.creatorId == creatorId } ?: links.firstOrNull { it.source == source && it.seriesId == creatorId }?.let { own ->
            val work = links.filter { it.homeSource == own.homeSource && it.homeSeriesId == own.homeSeriesId }
            workFollows(subs, work).values.firstOrNull()
        }
    }.distinctUntilChanged()

    /** The followed sources of the work that the series is of; the key alone when nothing of it is followed. */
    private suspend fun keysOf(source: String, creatorId: String): Set<SubKey> = followsOfWork(db, source, creatorId).map { it.key }.ifEmpty { listOf(SubKey(source, creatorId)) }.toSet()

    private suspend fun onWork(key: SubKey, change: suspend (SubKey) -> Unit): Unit = db.useWriterConnection { tx ->
        tx.immediateTransaction { keysOf(key.source, key.creatorId).forEach { change(it) } }
    }

    override suspend fun subscribe(source: String, creator: CreatorRef, groupIds: Set<Long>, newGroups: List<String>, awaitFetch: Boolean): List<Long> {
        val created = groupRepository.addSubscription(Subscription(source, creator.id, creator.name, avatar = creator.avatar, addedAtMillis = clock()), groupIds, newGroups)
        if (awaitFetch) fetchUploads(source, creator) else firstFetches.start(SubKey(source, creator.id)) { fetchUploads(source, creator) }
        return created
    }

    // why: without fetching uploads now, a new subscription shows nothing in the feed until the next full refresh
    private suspend fun fetchUploads(source: String, creator: CreatorRef) {
        val now = clock()
        // why: subscribe inserts the row first; it is gone only if the subscription was removed again meanwhile, and then there is nothing to fetch for
        val sub = db.subscriptions().get(source, creator.id) ?: return
        val details = channelRepository.supportsCreator(source)
        val error = runCatchingExceptions {
            sourceCalls.callSource(source) { rt ->
                val page = rt.uploads(creator.id)
                feedWrites.store(page.items.map { it.toFeedItem(sub, now) }, at = now, checked = mapOf(sub.key to page.listed()))
                if (details) fetchDetails(rt, source, creator.id)
            }
            null
        }.getOrElse { e ->
            // why: the row syncs, and another device may have what this one lacks
            if (lacksSetUp(e)) return
            e.storedError(now)
        }
        db.subscriptions().setRefreshed(source, creator.id, now, error)
        if (error == null) groupRepository.categorizeLater()
    }

    // why: user-triggered (a subscribe); the description and tags only feed group rules; failing to get them must not fail the subscribe, and the avatar sweep retries
    private suspend fun fetchDetails(rt: ExtensionRuntime, source: String, creatorId: String) {
        runCatchingExceptions { storeDetails(db, clock, source, creatorId, rt.creator(creatorId)) }
    }

    override suspend fun remove(source: String, creatorId: String): Unit = unfollow { keysOf(source, creatorId) }

    override suspend fun removeSource(source: String, creatorId: String): Unit = unfollow { setOf(SubKey(source, creatorId)) }

    private suspend fun unfollow(follows: suspend () -> Set<SubKey>) {
        // why: before the rows go, so a first fetch under way cannot write any of them back; outside the transaction, which that fetch may wait for
        follows().forEach { firstFetches.cancel(it) }
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val keys = follows()
                for (key in keys) {
                    db.subscriptions().delete(key.source, key.creatorId)
                    db.channelCache().deleteChannel(key.source, key.creatorId)
                    if (key.source == RSS_SOURCE) rssFeeds.forget(key.creatorId)
                    inbox.unfollowed(key.source, key.creatorId)
                }
                copies.rematchFollows(keys)
            }
        }
    }

    override suspend fun importAll(subs: List<Subscription>, groups: List<Pair<String, List<SubKey>>>, skipped: Int): ImportResult = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val now = clock()
            val unique = subs.distinctBy { it.key }
            // why: one millisecond apart, so the refresh round (oldest added first among equals) follows the import file's order
            val inserted = db.subscriptions().insertIgnore(unique.mapIndexed { i, s -> s.copy(addedAtMillis = now + i) })
            unique.zip(inserted).filter { it.second != -1L }.forEach { (s, _) ->
                rememberUrlId(db, clock, s.memberKey, s.url)
                inbox.followed(s.source, s.creatorId)
            }
            val added = inserted.count { it != -1L }
            val subscribed = db.subscriptions().list().map { it.key }.toSet()
            var touched = 0
            for ((name, keys) in groups) {
                val members = keys.filter { it in subscribed }.distinct()
                if (members.isEmpty()) continue
                if (addToGroupNamed(db, name, members)) touched++
            }
            ImportResult(added, unique.size - added, touched, skipped)
        }
    }.also {
        if (it.added > 0) {
            importsFlow.update { n -> n + 1 }
            feedRepository.refreshLater()
            feedRepository.fetchMissingAvatarsLater()
        }
    }

    override suspend fun addRssFeed(input: String): Subscription {
        val url = normalizeFeedUrl(input)
        val feed = rssFeeds.fetch(url)
        val now = clock()
        val existing = db.subscriptions().get(RSS_SOURCE, url)
        val sub = Subscription(
            RSS_SOURCE,
            url,
            name = feed.title,
            url = feed.link,
            avatar = feed.image,
            addedAtMillis = existing?.addedAtMillis ?: now,
            lastRefreshMillis = now,
            showInInbox = existing?.showInInbox ?: true,
            showInUpcoming = existing?.showInUpcoming ?: true,
        )
        db.subscriptions().upsert(sub)
        rememberUrlId(db, clock, sub.memberKey, sub.url)
        if (existing == null) inbox.followed(sub.source, sub.creatorId)
        feedWrites.store(feed.items, at = now, checked = mapOf(sub.key to null))
        return sub
    }

    override suspend fun setNotify(sub: Subscription, mode: NotifyMode): Unit = onWork(sub.key) { db.subscriptions().setNotify(it.source, it.creatorId, mode) }

    override suspend fun setShowInInbox(sub: Subscription, shown: Boolean): Unit = onWork(sub.key) {
        db.subscriptions().setShowInInbox(it.source, it.creatorId, shown)
        if (!shown) inbox.hidden(it.source, it.creatorId)
    }

    override suspend fun setShowInUpcoming(sub: Subscription, shown: Boolean): Unit = onWork(sub.key) { db.subscriptions().setShowInUpcoming(it.source, it.creatorId, shown) }

    override suspend fun setAlwaysArchive(key: SubKey, on: Boolean) {
        val since = if (on) clock() else null
        onWork(key) { db.subscriptions().setAlwaysArchive(it.source, it.creatorId, since) }
    }
}
