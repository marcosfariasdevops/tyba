package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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

    public fun failed(): Flow<List<Subscription>>

    public fun of(source: String, creatorId: String): Flow<Subscription?>

    /**
     * Creates [newGroups], writes the row (when missing) and ticks [groupIds] plus the new groups as the Groups dialog does
     * ([GroupRepository.setGroupsOfAll]: an unticked group whose rule matches bans the channel) in one transaction, then starts the uploads fetch. Returns the created group ids.
     */
    public suspend fun subscribe(source: String, creator: CreatorRef, groupIds: Set<Long>, newGroups: List<String> = emptyList()): List<Long>

    /** Feed items and memberships go with the row through the foreign-key cascade, the channel's cached pages with it; its media link members stay, unfollowed (ADR 0006). */
    public suspend fun remove(source: String, creatorId: String)

    /** Adds [subs] that are not subscribed yet and puts members into groups by name (creating missing groups at the end). */
    public suspend fun importAll(
        subs: List<Subscription>,
        groups: List<Pair<String, List<SubKey>>> = emptyList(),
        skipped: Int = 0,
    ): ImportResult

    /** Follows the RSS or Atom feed at [input] (a URL, `https://` added when it has no scheme): reads it, writes the row and stores its items. */
    public suspend fun addRssFeed(input: String): Subscription

    public suspend fun setNotify(sub: Subscription, mode: NotifyMode)

    /** Sets or clears "always archive" for a subscription; only items published after now are archived (grill §5). */
    public suspend fun setAlwaysArchive(key: SubKey, on: Boolean)
}

// why: takes Library for what is not a subscription row yet: the extension calls and feed store of the uploads fetch, the groups written in the same transaction, the media links, the feed and the refresh
internal class RoomSubscriptionRepository(private val library: Library) : SubscriptionRepository {
    private val db get() = library.db
    private val importsFlow = MutableStateFlow(0)

    override val imports: StateFlow<Int> = importsFlow.asStateFlow()

    override fun all(): Flow<List<Subscription>> = db.subscriptions().observe()

    override fun failed(): Flow<List<Subscription>> = db.subscriptions().observeFailed()

    override fun of(source: String, creatorId: String): Flow<Subscription?> = db.subscriptions().observe().map { subs -> subs.firstOrNull { it.source == source && it.creatorId == creatorId } }.distinctUntilChanged()

    override suspend fun subscribe(source: String, creator: CreatorRef, groupIds: Set<Long>, newGroups: List<String>): List<Long> {
        val created = library.addSubscription(Subscription(source, creator.id, creator.name, avatar = creator.avatar, addedAtMillis = library.clock()), groupIds, newGroups)
        fetchUploads(source, creator)
        return created
    }

    // why: without fetching uploads now, a new subscription shows nothing in the feed until the next full refresh
    private suspend fun fetchUploads(source: String, creator: CreatorRef) {
        val now = library.clock()
        // why: subscribe inserts the row first; it is gone only if the subscription was removed again meanwhile, and then there is nothing to fetch for
        val sub = db.subscriptions().get(source, creator.id) ?: return
        val details = library.channels.supportsCreator(source)
        val error = try {
            library.callSource(source) { rt ->
                library.storeFeed(rt.uploads(creator.id).items.map { it.toFeedItem(sub, now) })
                if (details) fetchDetails(rt, source, creator.id)
            }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            e.errorText()
        }
        db.subscriptions().setRefreshed(source, creator.id, now, error)
        if (error == null) library.categorizeLater()
    }

    // why: the description and tags only feed group rules; failing to get them must not fail the subscribe, and the avatar sweep retries
    private suspend fun fetchDetails(rt: ExtensionRuntime, source: String, creatorId: String) {
        try {
            library.storeDetails(source, creatorId, rt.creator(creatorId))
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: Exception) {
            return
        }
    }

    override suspend fun remove(source: String, creatorId: String) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val links = db.mediaLinks().membersFor(source, creatorId).map { it.linkId }.distinct()
                db.subscriptions().delete(source, creatorId)
                db.channelCache().deleteChannel(source, creatorId)
                library.rematchMediaLinks(links)
            }
        }
    }

    override suspend fun importAll(subs: List<Subscription>, groups: List<Pair<String, List<SubKey>>>, skipped: Int): ImportResult = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val now = library.clock()
            val unique = subs.distinctBy { it.key }
            // why: one millisecond apart, so the refresh round (oldest added first among equals) follows the import file's order
            val inserted = db.subscriptions().insertIgnore(unique.mapIndexed { i, s -> s.copy(addedAtMillis = now + i) })
            unique.zip(inserted).filter { it.second != -1L }.forEach { (s, _) -> library.rememberUrlId(s.memberKey, s.url) }
            val added = inserted.count { it != -1L }
            val subscribed = db.subscriptions().list().map { it.key }.toSet()
            var touched = 0
            for ((name, keys) in groups) {
                val members = keys.filter { it in subscribed }.distinct()
                if (members.isEmpty()) continue
                if (library.addToGroupNamed(name, members)) touched++
            }
            ImportResult(added, unique.size - added, touched, skipped)
        }
    }.also {
        if (it.added > 0) {
            importsFlow.update { n -> n + 1 }
            library.feed.refreshLater()
            library.feed.fetchMissingAvatarsLater()
        }
    }

    override suspend fun addRssFeed(input: String): Subscription {
        val url = normalizeFeedUrl(input)
        val feed = library.updates.fetchFeed(url)
        val now = library.clock()
        val sub = Subscription(
            RSS_SOURCE,
            url,
            name = feed.title,
            url = feed.link,
            avatar = feed.image,
            addedAtMillis = db.subscriptions().get(RSS_SOURCE, url)?.addedAtMillis ?: now,
            lastRefreshMillis = now,
        )
        db.subscriptions().upsert(sub)
        library.rememberUrlId(sub.memberKey, sub.url)
        library.storeFeed(feed.items)
        return sub
    }

    override suspend fun setNotify(sub: Subscription, mode: NotifyMode): Unit = db.subscriptions().setNotify(sub.source, sub.creatorId, mode)

    override suspend fun setAlwaysArchive(key: SubKey, on: Boolean): Unit = db.subscriptions().setAlwaysArchive(key.source, key.creatorId, if (on) library.clock() else null)
}

/** The write half of [SubscriptionRepository.subscribe] for any kind: creates [newGroups], writes [row] when missing and ticks the groups, in one transaction. */
internal suspend fun Library.addSubscription(row: Subscription, groupIds: Set<Long>, newGroups: List<String>): List<Long> = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val ids = newGroups.map { createGroupNamed(it) }
        if (db.subscriptions().get(row.source, row.creatorId) == null) {
            db.subscriptions().upsert(row)
            rememberUrlId(row.memberKey, row.url)
        }
        applyTicks(groupModel(), listOf(row.key), groupIds + ids)
        ids
    }
}
