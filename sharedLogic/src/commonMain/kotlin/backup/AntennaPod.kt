package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkClaim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.rssItemId

private const val EPISODES = "FeedItems"

// why: a schema version is the app version that brought it (3120000 for 3.12, https://github.com/AntennaPod/AntennaPod/pull/8718), and minor ones only add
private const val FIRST_VERSION = 1_000_000L
private const val LAST_VERSION = 3_999_999L

private val blanks = Regex("\\s+")

/** Whether [db] is AntennaPod's, whatever its version. */
internal fun looksLikeAntennaPod(db: SQLiteConnection): Boolean = ImportTables(db, EPISODES, 1).let { t -> listOf("Feeds", EPISODES, "FeedMedia").all { t.columns(it).isNotEmpty() } }

/** Everything in AntennaPod's database export that the app has a place for. */
internal fun readAntennaPod(db: SQLiteConnection, maxRows: Int = IMPORT_MAX_ROWS): ForeignLibrary = AntennaPodDatabase(db, maxRows).library()

/**
 * AntennaPod's own database. Its columns are not documented: users and logs show them (https://github.com/AntennaPod/AntennaPod/issues/6439,
 * https://forum.antennapod.org/t/exporting-statistics/516). `read` is 1 for a played episode, 0 for another and -1 for a new one; times and
 * lengths are milliseconds.
 */
private class AntennaPodDatabase(db: SQLiteConnection, maxRows: Int) {
    private class Feed(val key: SubKey, val channel: ForeignChannel, val subscribed: Boolean)

    private class Episode(val item: ForeignItem, val played: Boolean, val positionMillis: Long, val durationMillis: Long?, val playedAtMillis: Long?, val publishedAtMillis: Long?)

    private val tables = ImportTables(db, "The AntennaPod database", maxRows)

    init {
        val version = tables.version
        if (version !in FIRST_VERSION..LAST_VERSION) {
            throw BackupRejected("This AntennaPod database has version $version, which Tyba does not know. It reads $FIRST_VERSION to $LAST_VERSION")
        }
    }

    fun library(): ForeignLibrary {
        val feeds = feeds()
        val episodes = episodes(feeds)
        val liked = listed("Favorites", episodes)
        return ForeignLibrary(
            subscriptions = feeds.values.filter { it.subscribed }.map { it.channel },
            playlists = if (liked.isEmpty()) emptyList() else listOf(ForeignPlaylist("Favorites", liked.map { ForeignListed(it) }, BuiltinPlaylist.LIKED)),
            history = episodes.values.mapNotNull { e -> e.playedAtMillis?.let { ForeignWatch(e.item, it) } },
            // why: an episode only marked as played has no time, and the import's would put all of them on top of the history
            progress = episodes.values.filter { it.played || it.positionMillis > 0 }
                .map { ForeignProgress(it.item, it.positionMillis, it.durationMillis, finished = it.played, atMillis = it.playedAtMillis ?: it.publishedAtMillis) },
            queue = listed("Queue", episodes),
            unreadable = tables.unreadable,
        )
    }

    /** [wanted] of [table], known as [alias] in a query, in its order; NULL for a column that this version does not have. */
    private fun select(table: String, alias: String, wanted: List<String>): String {
        val columns = tables.columns(table)
        return wanted.joinToString { if (it in columns) "$alias.$it" else "NULL" }
    }

    private fun feeds(): Map<Long, Feed> {
        if (!tables.has("Feeds", listOf("id", "title", "download_url"))) return emptyMap()
        val feeds = LinkedHashMap<Long, Feed>()
        tables.each("SELECT ${select("Feeds", "f", listOf("id", "download_url", "title", "custom_title", "link", "image_url", "state"))} FROM Feeds f ORDER BY f.id") { st ->
            // why: a folder of the device is a feed too, with an address of its own kind (antennapod_local:)
            val url = webAddress(st.text(1)?.trim())
            if (url == null) {
                tables.unreadable++
            } else {
                val name = listOf(st.text(3), st.text(2)).firstOrNull { !it.isNullOrBlank() } ?: url
                val key = opmlKeyOf(url)
                // why: a feed of which the user only tried an episode is in the table too, with another state than 0
                feeds[st.getLong(0)] = Feed(key, ForeignChannel(channelLink(key, url), name, webAddress(st.text(5)), page = webAddress(st.text(4))), subscribed = st.getLong(6) == 0L)
            }
        }
        return feeds
    }

    /** The episodes with something to import, by their id. */
    private fun episodes(feeds: Map<Long, Feed>): Map<Long, Episode> {
        if (!tables.has(EPISODES, listOf("id", "feed", "title", "read")) || !tables.has("FeedMedia", listOf("feeditem", "download_url"))) return emptyMap()
        val media = tables.columns("FeedMedia")
        val position = if ("position" in media) "IFNULL(m.position, 0)" else "0"
        // why: MAX of one value would be the aggregate, so there is always the 0
        val playedAt = (listOf("0") + listOf("last_played_time", "playback_completion_date").filter { it in media }.map { "IFNULL(m.$it, 0)" } + "0").joinToString(prefix = "MAX(", postfix = ")")
        val listed = listOf("Queue", "Favorites").filter { "feeditem" in tables.columns(it) }.joinToString("") { " OR i.id IN (SELECT feeditem FROM $it)" }
        val columns = select(EPISODES, "i", listOf("id", "feed", "title", "read", "item_identifier", "link", "pubDate", "image_url")) + ", " + select("FeedMedia", "m", listOf("download_url", "mime_type", "duration"))
        val episodes = LinkedHashMap<Long, Episode>()
        tables.each("SELECT $columns, $position, $playedAt FROM $EPISODES i LEFT JOIN FeedMedia m ON m.feeditem = i.id WHERE i.read = 1 OR $position > 0 OR $playedAt > 0$listed ORDER BY i.id") { st ->
            val item = feeds[st.getLong(1)]?.let { itemOf(st, it) }
            if (item == null) {
                tables.unreadable++
            } else {
                episodes[st.getLong(0)] = Episode(
                    item,
                    played = st.getLong(3) == 1L,
                    positionMillis = st.getLong(11).coerceAtLeast(0),
                    durationMillis = item.durationSeconds?.let { st.getLong(10) },
                    playedAtMillis = st.getLong(12).takeIf { it > 0 },
                    publishedAtMillis = st.getLong(6).takeIf { it > 0 },
                )
            }
        }
        return episodes
    }

    private fun itemOf(st: SQLiteStatement, feed: Feed): ForeignItem? {
        val title = st.text(2)?.ifBlank { null }
        val page = webAddress(st.text(5))
        val enclosure = webAddress(st.text(8))
        val url: String
        var claim: LinkClaim? = null
        if (feed.key.source == RSS_SOURCE) {
            // why: the id the feed gives the episode once it loads, so what is imported now is already in its place
            val guid = st.text(4)?.trim()?.replace(blanks, " ")?.ifEmpty { null }
            val id = rssItemId(feed.key.creatorId, guid, enclosure, page, title) ?: return null
            url = enclosure ?: page ?: feed.key.creatorId
            claim = LinkClaim(RSS_SOURCE, null, UrlTarget(UrlKind.ITEM, id))
        } else {
            url = page?.let(::youtubeWatchUrl) ?: return null
        }
        val video = claim == null || st.text(9)?.startsWith("video/") == true
        return ForeignItem(
            ForeignLink(url, claim),
            title ?: url,
            if (video) ContentType.VIDEO else ContentType.PODCAST,
            feed.channel,
            thumbnail = webAddress(st.text(7)) ?: feed.channel.avatar,
            durationSeconds = importedSeconds(st.getLong(10) / 1000),
        )
    }

    /** The episodes in the list [table], in its order. */
    private fun listed(table: String, episodes: Map<Long, Episode>): List<ForeignItem> {
        if (!tables.has(table, listOf("id", "feeditem"))) return emptyList()
        val items = mutableListOf<ForeignItem>()
        // why: one that is not in the map is counted as unreadable already
        tables.each("SELECT feeditem FROM $table ORDER BY id") { st -> episodes[st.getLong(0)]?.let { items += it.item } }
        return items
    }
}
