package io.gitlab.marcosfariasdev.tyba.sharedlogic.updates

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.UpdateEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.ParsedFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.parseFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.INBOX_ACK_KEEP_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.settleAcknowledgedCopies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.withoutSyncDeletes
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The uploads each refresh round found, grouped by round, and their read state, which no screen lists and the table keeps until #1481; recording
 * what a round found and settling after it; and fetching an RSS or Atom feed.
 */
public interface UpdatesRepository {
    /** What each refresh round found, newest round first, as the content gate leaves it. */
    public fun rounds(): Flow<List<UpdateRound>>

    public suspend fun markRead(source: String, itemId: String)

    public suspend fun markAllRead()

    /** Fetches and parses the RSS or Atom feed at [feedUrl] (at most 8 MB); an item keeps the publish time first stored for it. */
    public suspend fun fetchFeed(feedUrl: String): ParsedFeed

    /** Lists [items] as seen by the round at [roundAt]. */
    public suspend fun record(items: List<FeedItem>, roundAt: Long)

    /**
     * Ends a round, once for all its [record]s: gives the pending Inbox events the acknowledgement or the history of their copies, then drops
     * the updates older than [UPDATES_KEEP_MILLIS] and the events acknowledged over a year ago.
     */
    public suspend fun settle()
}

private const val MAX_FEED_BYTES = 8L * 1024 * 1024

/** [UpdatesRepository] over the Room updates table, with the feed table for an RSS item's first publish time. */
internal class RoomUpdatesRepository(
    private val db: TybaDatabase,
    private val gatekeeper: ContentGatekeeper,
    private val http: HttpClient,
    /** [Clock]. */
    private val clock: () -> Long,
) : UpdatesRepository {

    override fun rounds(): Flow<List<UpdateRound>> = gatekeeper.gated(db.updates().observe()).map(::groupRounds)

    override suspend fun markRead(source: String, itemId: String): Unit = db.updates().markRead(source, itemId, clock())

    override suspend fun markAllRead(): Unit = db.updates().markAllRead(clock())

    override suspend fun fetchFeed(feedUrl: String): ParsedFeed {
        val xml = requireNotNull(http.getCapped(feedUrl, MAX_FEED_BYTES)) { "feed is larger than 8 MB: $feedUrl" }.decodeToString()
        val now = clock()
        val parsed = parseFeed(feedUrl, xml, now)
        // why: a future date is clamped to now, and without the stored time it would move to the newest refresh on every fetch
        return parsed.copy(
            items = parsed.items.map { item ->
                if (item.publishedAtMillis != now) return@map item
                val first = db.feed().get(RSS_SOURCE, item.itemId)?.publishedAtMillis ?: return@map item
                item.copy(publishedAtMillis = first)
            },
        )
    }

    override suspend fun record(items: List<FeedItem>, roundAt: Long) {
        if (items.isEmpty()) return
        db.updates().insertIgnore(
            items.map {
                UpdateEntry(it.source, it.itemId, it.creatorId, it.creatorName, it.type, it.title, it.url, it.thumbnail, it.durationSeconds, it.publishedAtMillis, roundAt, entry = it.entry, thumbnails = it.thumbnails, contentRating = it.contentRating, kind = it.kind)
            },
        )
    }

    override suspend fun settle() {
        val now = clock()
        // why: only the prune is local and leaves no sync tombstones; the settled acknowledgements sync like any other
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                withoutSyncDeletes {
                    db.updates().deleteBefore(now - UPDATES_KEEP_MILLIS)
                    // why: a peer's event can arrive after this device already watched the item, or the other way round
                    db.inbox().settleWatched(InboxAckOrigin.CONSUMED, InboxAckOrigin.UNDONE)
                    // why: first, so a pending row that shares a key with one settled here takes its acknowledgement below, before the prune
                    settleAcknowledgedCopies(db)
                    for (pending in db.inbox().pendingWithAcknowledgedTwin()) {
                        val twin = db.inbox().acknowledgedTwinOf(pending.entryKey) ?: continue
                        val ackAt = twin.ackAtMillis ?: continue
                        db.inbox().settleAckById(pending.source, pending.itemId, ackAt, twin.ackOrigin)
                    }
                    db.inbox().deleteAckedBefore(now - INBOX_ACK_KEEP_MILLIS)
                }
            }
        }
    }
}
