package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.ktor.client.request.get
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The Updates tab (docs/ui.md): the uploads each refresh round found, grouped by round, and their read state; recording what a round found; and fetching an RSS or Atom feed.
 */
public interface UpdatesRepository {
    /** The Updates tab: what each refresh round found, newest round first, as the content gate leaves it. */
    public fun rounds(): Flow<List<UpdateRound>>

    /** How many updates are unread; the Library destination's badge, counting only what the content gate leaves in the list. */
    public fun unread(): Flow<Int>

    public suspend fun markRead(source: String, itemId: String)

    public suspend fun markAllRead()

    /** Fetches and parses the RSS or Atom feed at [feedUrl] (at most 8 MB); an item keeps the publish time first stored for it. */
    public suspend fun fetchFeed(feedUrl: String): ParsedFeed

    /** Lists [items] as seen by the round at [roundAt] and drops what is older than [UPDATES_KEEP_MILLIS]. */
    public suspend fun record(items: List<FeedItem>, roundAt: Long)
}

private const val MAX_FEED_BYTES = 8L * 1024 * 1024

// why: takes Library for what is not an update row: the content gate, the clock, the HTTP client and the settings rows
internal class RoomUpdatesRepository(private val library: Library) : UpdatesRepository {
    private val db get() = library.db

    override fun rounds(): Flow<List<UpdateRound>> = library.gatekeeper.gated(db.updates().observe()).map(::groupRounds)

    override fun unread(): Flow<Int> = library.gatekeeper.gated(db.updates().observe()).map { rows -> rows.count { it.readAtMillis == null } }

    override suspend fun markRead(source: String, itemId: String): Unit = db.updates().markRead(source, itemId, library.clock())

    override suspend fun markAllRead(): Unit = db.updates().markAllRead(library.clock())

    override suspend fun fetchFeed(feedUrl: String): ParsedFeed {
        val xml = requireNotNull(library.http.getCapped(feedUrl, MAX_FEED_BYTES)) { "feed is larger than 8 MB: $feedUrl" }.decodeToString()
        val now = library.clock()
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
        db.updates().deleteBefore(library.clock() - UPDATES_KEEP_MILLIS)
        if (items.isEmpty()) return
        db.updates().insertIgnore(
            items.map {
                UpdateEntry(it.source, it.itemId, it.creatorId, it.creatorName, it.type, it.title, it.url, it.thumbnail, it.durationSeconds, it.publishedAtMillis, roundAt, entry = it.entry, thumbnails = it.thumbnails, contentRating = it.contentRating)
            },
        )
    }
}
