package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.ktor.client.request.get
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The Updates tab (docs/ui.md): the uploads each refresh round found, grouped by round, and their read state; fetching an RSS or Atom feed;
 * and the layout (grid or list, columns) each screen keeps per device.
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

    /** [screen]'s layout, updated on every change; CHANNEL and REMOTE_PLAYLIST follow BROWSE while their own key is unset. */
    public fun density(screen: LayoutScreen): Flow<FeedDensity>

    /**
     * [density] as state whose first value is the stored one, read from the settings [prefState] keeps loaded: a screen lays out its grid once on
     * entry instead of a placeholder frame and then the grid (#433).
     */
    public fun densityState(screen: LayoutScreen): StateFlow<FeedDensity>

    public suspend fun setDensity(screen: LayoutScreen, density: FeedDensity)
}

private const val MAX_FEED_BYTES = 8L * 1024 * 1024

// why: takes Library for what is not an update row: the content gate, the clock, the HTTP client and the settings rows
internal class RoomUpdatesRepository(private val library: Library) : UpdatesRepository {
    private val db get() = library.db

    override fun rounds(): Flow<List<UpdateRound>> = library.gated(db.updates().observe()).map(::groupRounds)

    override fun unread(): Flow<Int> = library.gated(db.updates().observe()).map { rows -> rows.count { it.readAtMillis == null } }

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

    override fun density(screen: LayoutScreen): Flow<FeedDensity> {
        val fallback = screen.fallback ?: return library.pref(screen.pref).map { it ?: screen.default }
        return combine(library.pref(screen.pref), library.pref(fallback.pref)) { own, fb -> own ?: fb ?: fallback.default }
    }

    override fun densityState(screen: LayoutScreen): StateFlow<FeedDensity> {
        fun read(rows: Map<String, String>?): FeedDensity {
            val own = rows.read(screen.pref)
            val fallback = screen.fallback ?: return own ?: screen.default
            return own ?: rows.read(fallback.pref) ?: fallback.default
        }
        // why: WhileSubscribed, as prefState, so a screen that is gone does not keep a collector on the rows
        return library.prefRows.map(::read).stateIn(library.scope, SharingStarted.WhileSubscribed(5_000), read(library.prefRows.value))
    }

    override suspend fun setDensity(screen: LayoutScreen, density: FeedDensity): Unit = library.set(screen.pref, density)
}
