package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

internal const val NEWPIPE_DB: String = "newpipe.db"

/** The most rows an import takes from one database: they are all in memory until it is applied. */
internal const val IMPORT_MAX_ROWS: Int = 250_000

// why: https://github.com/shreyas-a-s/pipepipe-to-newpipe/issues/4 has both numbers: PipePipe counts its versions of the same layout from 900
private const val NEWPIPE_LAST_VERSION = 9L
private val pipePipeVersions = 900L..999L

private const val YOUTUBE_SERVICE = 0

public fun parseNewPipeJson(json: String): ParsedImport = readNewPipeJson(json).toParsed()

public fun parseNewPipeZip(bytes: ByteArray): ParsedImport = parseNewPipeZip(bytes, IMPORT_MAX_DATABASE_BYTES)

internal fun parseNewPipeZip(bytes: ByteArray, maxDbBytes: Long): ParsedImport = ImportFile(bytes, maxDatabaseBytes = maxDbBytes).use { file -> file.database(NEWPIPE_DB) { NewPipeDatabase(it, IMPORT_MAX_ROWS).followed() } }.toParsed()

/** The subscriptions of NewPipe's own JSON export. */
internal fun readNewPipeJson(text: String): ForeignLibrary {
    val rows: JsonArray = runCatching { Json.parseToJsonElement(text.removePrefix(BOM)).jsonObject.getValue("subscriptions").jsonArray }
        .getOrElse { throw IllegalArgumentException("not a NewPipe export", it) }
    fun JsonObject.value(key: String): JsonPrimitive? = this[key] as? JsonPrimitive
    val channels = rows.mapNotNull { row -> (row as? JsonObject)?.let { channelOf(it.value("service_id")?.intOrNull, it.value("url")?.contentOrNull, it.value("name")?.contentOrNull, null) } }
    return ForeignLibrary(channels, unreadable = rows.size - channels.size)
}

/** Everything in a `newpipe.db` that the app has a place for. */
internal fun readNewPipe(db: SQLiteConnection, maxRows: Int = IMPORT_MAX_ROWS): ForeignLibrary = NewPipeDatabase(db, maxRows).library()

// why: NewPipe also has channels of PeerTube, SoundCloud and others; an installed extension tells what their addresses are
private fun channelOf(service: Int?, url: String?, name: String?, avatar: String?): ForeignChannel? {
    val address = webAddress(url)
    if (service == null || address == null) return null
    val id = if (service == YOUTUBE_SERVICE) youtubeChannelId(address) else null
    return if (id != null) youtubeChannel(id, name, avatar) else ForeignChannel(ForeignLink(address), name?.ifBlank { null } ?: address, avatar)
}

private fun SQLiteStatement.text(column: Int): String? = if (isNull(column)) null else getText(column)

/**
 * A `newpipe.db`, untrusted: at most [maxRows] rows are taken from it, and one of a version not known is refused. Its tables grew over the
 * versions, so a table or an extra column that is missing leaves out what it would hold.
 */
private class NewPipeDatabase(private val db: SQLiteConnection, private val maxRows: Int) {
    private var rows = 0
    private var unreadable = 0

    init {
        val version = db.prepare("PRAGMA user_version").use { st -> if (st.step()) st.getLong(0) else 0L }
        if (version > NEWPIPE_LAST_VERSION && version !in pipePipeVersions) {
            throw BackupRejected("This NewPipe backup has database version $version, newer than the $NEWPIPE_LAST_VERSION that Tyba reads")
        }
    }

    private fun each(sql: String, row: (SQLiteStatement) -> Unit) = db.prepare(sql).use { st ->
        while (st.step()) {
            if (++rows > maxRows) throw BackupRejected("$NEWPIPE_DB has more than $maxRows rows to import")
            row(st)
        }
    }

    private fun columns(table: String): Set<String> = db.prepare("PRAGMA table_info($table)").use { st ->
        buildSet<String> { while (st.step()) add(st.getText(1)) }
    }

    /** Whether [table] is there with its [needed] columns. The rows of one without them count as unreadable, so the user is told. */
    private fun has(table: String, needed: List<String>): Boolean {
        val columns = columns(table)
        if (columns.containsAll(needed)) return true
        if (columns.isNotEmpty()) each("SELECT COUNT(*) FROM $table") { unreadable += it.getLong(0).toInt() }
        return false
    }

    /** The subscriptions and the groups. */
    fun followed(): ForeignLibrary {
        val links = HashMap<Long, ForeignLink>()
        val channels = mutableListOf<ForeignChannel>()
        each("SELECT uid, service_id, url, name, avatar_url FROM subscriptions") { st ->
            val channel = channelOf(st.getLong(1).toInt(), st.text(2), st.text(3), st.text(4))
            if (channel == null) {
                unreadable++
            } else {
                links[st.getLong(0)] = channel.link
                channels += channel
            }
        }
        val groups = mutableListOf<Pair<Long, String>>()
        val members = HashMap<Long, MutableList<ForeignLink>>()
        // why: older NewPipe exports have no groups
        if (has("feed_group", listOf("uid", "name", "sort_order")) && has("feed_group_subscription_join", listOf("group_id", "subscription_id"))) {
            each("SELECT uid, name FROM feed_group ORDER BY sort_order") { groups += it.getLong(0) to it.text(1).orEmpty() }
            each("SELECT group_id, subscription_id FROM feed_group_subscription_join") { st ->
                links[st.getLong(1)]?.let { members.getOrPut(st.getLong(0)) { mutableListOf() }.add(it) }
            }
        }
        return ForeignLibrary(channels, groups.map { (id, name) -> ForeignGroup(name, members[id].orEmpty()) }, unreadable = unreadable)
    }

    fun library(): ForeignLibrary {
        val followed = followed()
        val streams = columns("streams")
        val readsStreams = streams.containsAll(listOf("uid", "url", "title"))
        // why: they are the last columns of each query below, in the order streamOf reads them
        val stream = listOf("url", "title", "duration", "uploader", "uploader_url", "thumbnail_url").joinToString { if (it in streams) "s.$it" else "NULL" }
        val playlists = if (readsStreams) playlists(stream) else emptyList()
        val history = if (readsStreams) history(stream) else emptyList()
        val progress = if (readsStreams) progress(stream) else emptyList()
        val bookmarks = bookmarks()
        return ForeignLibrary(followed.subscriptions, followed.groups, playlists, history, progress, bookmarks, unreadable)
    }

    private fun playlists(stream: String): List<ForeignPlaylist> {
        if (!has("playlists", listOf("uid", "name")) || !has("playlist_stream_join", listOf("playlist_id", "stream_id", "join_index"))) return emptyList()
        val lists = LinkedHashMap<Long, Pair<String, MutableList<ForeignListed>>>()
        each("SELECT p.uid, p.name, $stream FROM playlists p JOIN playlist_stream_join j ON j.playlist_id = p.uid JOIN streams s ON s.uid = j.stream_id ORDER BY p.uid, j.join_index") { st ->
            streamOf(st, 2)?.let { lists.getOrPut(st.getLong(0)) { st.text(1).orEmpty() to mutableListOf() }.second.add(ForeignListed(it)) }
        }
        return lists.values.map { (name, items) -> ForeignPlaylist(name, items) }
    }

    private fun history(stream: String): List<ForeignWatch> {
        if (!has("stream_history", listOf("stream_id", "access_date"))) return emptyList()
        val watches = mutableListOf<ForeignWatch>()
        each("SELECT h.at, $stream FROM (SELECT stream_id, MAX(access_date) AS at FROM stream_history GROUP BY stream_id) h JOIN streams s ON s.uid = h.stream_id") { st ->
            streamOf(st, 1)?.let { watches += ForeignWatch(it, st.getLong(0)) }
        }
        return watches
    }

    // why: the table has no time, so a place counts by the time of its history row (ForeignProgress.atMillis)
    private fun progress(stream: String): List<ForeignProgress> {
        if (!has("stream_state", listOf("stream_id", "progress_time"))) return emptyList()
        val places = mutableListOf<ForeignProgress>()
        each("SELECT t.progress_time, $stream FROM stream_state t JOIN streams s ON s.uid = t.stream_id WHERE t.progress_time > 0") { st ->
            streamOf(st, 1)?.let { item -> places += ForeignProgress(item, st.getLong(0), item.durationSeconds?.let { it * 1000 }) }
        }
        return places
    }

    private fun bookmarks(): List<ForeignBookmark> {
        if (!has("remote_playlists", listOf("name", "url"))) return emptyList()
        val bookmarks = mutableListOf<ForeignBookmark>()
        each("SELECT name, url FROM remote_playlists") { st ->
            val url = webAddress(st.text(1))
            if (url == null) unreadable++ else bookmarks += ForeignBookmark(ForeignLink(url), st.text(0)?.ifBlank { null } ?: url)
        }
        return bookmarks
    }

    private fun streamOf(st: SQLiteStatement, from: Int): ForeignItem? {
        val address = webAddress(st.text(from))
        if (address == null) {
            unreadable++
            return null
        }
        val url = youtubeWatchUrl(address) ?: address
        return ForeignItem(
            ForeignLink(url),
            st.text(from + 1)?.ifBlank { null } ?: url,
            creator = itemCreator(st.text(from + 4), st.text(from + 3)),
            thumbnail = st.text(from + 5),
            durationSeconds = importedSeconds(st.getLong(from + 2)),
        )
    }
}
