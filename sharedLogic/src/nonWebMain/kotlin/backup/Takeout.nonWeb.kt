package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

private val takeoutJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

/** One activity of a Google history, with the fields of https://developers.google.com/data-portability/schema-reference/my_activity that are read. */
@Serializable
private data class TakeoutActivity(
    val title: String = "",
    val titleUrl: String? = null,
    val subtitles: List<TakeoutLink> = emptyList(),
    val time: String = "",
    val details: List<TakeoutLink> = emptyList(),
)

@Serializable
private data class TakeoutLink(val name: String = "", val url: String? = null)

private class TakeoutHistory(val watches: List<ForeignWatch> = emptyList(), val unreadable: Int = 0)

/** The rows of a playlist's file before its name is known: [title] and [id] when the file itself has them, and the [file] it came in. */
private class TakeoutList(val file: String, val id: String?, val title: String?, val videos: List<Pair<String, Long>>)

private val historyHead = Regex(""""header"\s*:\s*"YouTube""")
private val channelRow = Regex("""\n[A-Za-z0-9_-]+,https?://(?:www\.)?youtube\.com/channel/""")
private val videoRow = Regex("""(?:^|\n)\s*[A-Za-z0-9_-]{11},\d{4}-\d\d-\d\d[T ]\d\d:""")
private val videoId = Regex("[A-Za-z0-9_-]{11}")
private val copyNumber = Regex("""\(\d+\)$""")
private val videosSuffix = Regex("""[- ]v[ií]d[eé]os?$""", RegexOption.IGNORE_CASE)
private val titleColumns = setOf("title", "playlist title", "playlist title (original)")

private const val LIKED_VIDEOS = "liked videos"

// why: below this many titles, words that all of them share can be the user's own and not Google's
private const val MIN_TITLES = 10

// why: Google translates the names of the files and the headers of the tables, so the shape of a row tells what a file is
internal fun looksLikeTakeout(file: ImportFile): Boolean = if (file.isZip) {
    NEWPIPE_DB !in file.entries && file.entries.any { it.endsWith("watch-history.json") || it.endsWith("subscriptions.csv") || inYouTubeFolder(it) }
} else {
    val head = file.head
    head.startsWith("Channel Id,", ignoreCase = true) || channelRow.containsMatchIn(head) || videoRow.containsMatchIn(head) || (head.startsWith("[") && historyHead.containsMatchIn(head))
}

private fun inYouTubeFolder(path: String): Boolean = path.substringBeforeLast('/', "").contains("youtube", ignoreCase = true)

/** The Takeout zip, or one of its files: the subscriptions, a playlist or the watch history. */
internal fun readTakeout(file: ImportFile): ForeignLibrary {
    if (file.isZip) return readTakeoutZip(file)
    val text = file.text().removePrefix(BOM)
    if (text.trimStart().startsWith("[")) return watchHistory(text).let { ForeignLibrary(history = it.watches, unreadable = it.unreadable) }
    val rows = csvRows(text)
    val list = playlistOf(file.name, rows)
    if (list != null) return ForeignLibrary(playlists = named(listOf(list), emptyList(), emptyList()))
    // why: a table of playlists, or a playlist with no video, has ids in its first column too
    require(listsChannels(rows)) { "no YouTube channels or playlist videos in the file" }
    return takeoutSubscriptions(rows).toForeign()
}

// why: the user's own channels are in a table that starts with "Channel ID" too, but has no address
private fun listsChannels(rows: List<List<String>>): Boolean = rows.firstOrNull().orEmpty().take(2).map { it.trim().lowercase() } == listOf("channel id", "channel url") || rows.any { r -> r.getOrNull(1)?.let(::youtubeChannelId) != null }

private fun readTakeoutZip(file: ImportFile): ForeignLibrary {
    // why: an export can hold every service of the account, and a folder zipped again has lost the name of its service
    val entries = file.entries.filter(::inYouTubeFolder).ifEmpty { file.entries }.sorted()
    val subs = mutableListOf<Subscription>()
    val lists = mutableListOf<TakeoutList>()
    val titles = mutableListOf<Pair<String, String>>()
    val watches = mutableListOf<ForeignWatch>()
    var unreadable = 0
    for (entry in entries) {
        if (entry.endsWith(".json", ignoreCase = true)) {
            val text = file.text(entry)
            if (!historyHead.containsMatchIn(text)) continue
            val history = watchHistory(text)
            watches += history.watches
            unreadable += history.unreadable
        } else if (entry.endsWith(".csv", ignoreCase = true)) {
            val rows = csvRows(file.text(entry).removePrefix(BOM))
            val list = playlistOf(entry.substringAfterLast('/'), rows)
            if (list != null) {
                lists += list
            } else if (listsChannels(rows)) {
                val parsed = takeoutSubscriptions(rows)
                subs += parsed.subs
                unreadable += parsed.skipped
            } else {
                titles += playlistTitles(rows)
            }
        }
    }
    if (subs.isEmpty() && lists.isEmpty() && watches.isEmpty()) {
        if (entries.any { it.endsWith(".html", ignoreCase = true) }) throw BackupRejected("The watch history in this export is HTML. Export it again with the history as JSON")
        require(unreadable > 0) { "no YouTube subscriptions, playlists or history in the zip" }
    }
    val parsed = ParsedImport(subs, skipped = unreadable).toForeign()
    return ForeignLibrary(parsed.subscriptions, playlists = named(lists, titles, watches), history = watches, unreadable = parsed.unreadable)
}

/** The channels of a `subscriptions.csv`: id, address and title in each of [rows], after the header. */
internal fun takeoutSubscriptions(rows: List<List<String>>): ParsedImport {
    val filled = rows.filter { r -> r.any { it.isNotBlank() } }.drop(1)
    val subs = filled.mapNotNull { r ->
        val id = r.getOrNull(0)?.trim().orEmpty()
        val name = r.getOrNull(2)?.trim().orEmpty()
        if (id.isEmpty()) null else Subscription(YOUTUBE_SOURCE, id, name.ifEmpty { id }, "https://www.youtube.com/channel/$id")
    }
    return ParsedImport(subs, skipped = filled.size - subs.size)
}

/** `2024-02-03T04:05:06+00:00`, or `2024-02-03 04:05:06 UTC` in the older layout. */
private fun takeoutMillis(text: String): Long? {
    val iso = text.trim().let { if (it.endsWith(" UTC")) it.removeSuffix(" UTC").replaceFirst(' ', 'T') + "Z" else it }
    return Instant.parseOrNull(iso)?.toEpochMilliseconds()
}

/**
 * The playlist in [rows], a video id and the time it was added in each; null when no row is one. The older layout has a header and a row about
 * the playlist above them.
 */
private fun playlistOf(name: String, rows: List<List<String>>): TakeoutList? {
    val videos = rows.mapNotNull { r ->
        val id = r[0].trim().takeIf { videoId.matches(it) }
        val at = r.getOrNull(1)?.let(::takeoutMillis)
        if (id == null || at == null) null else id to at
    }
    if (videos.isEmpty()) return null
    val about = playlistTitles(rows.take(2)).firstOrNull()
    return TakeoutList(name.removeSuffix(".csv").replace(copyNumber, "").trim(), about?.first, about?.second, videos)
}

/** The id and the title of each playlist in [rows], a table about playlists; none for any other table. */
private fun playlistTitles(rows: List<List<String>>): List<Pair<String, String>> {
    val header = rows.firstOrNull().orEmpty().map { it.trim().lowercase() }
    val id = header.indexOf("playlist id")
    val title = header.indexOfFirst { it in titleColumns }
    if (id < 0 || title < 0) return emptyList()
    return rows.drop(1).mapNotNull { r -> r.getOrNull(title)?.trim()?.takeIf { it.isNotEmpty() }?.let { r.getOrNull(id).orEmpty().trim() to it } }
}

/**
 * [lists] with their names. The current layout names a file after the playlist, with some characters replaced and a translated "-videos" at
 * its end, so [titles], from the table of all playlists, tell the real one. [watches] tell the titles of the videos, which the files lack.
 */
private fun named(lists: List<TakeoutList>, titles: List<Pair<String, String>>, watches: List<ForeignWatch>): List<ForeignPlaylist> {
    val known = watches.associate { it.item.link.url to it.item }
    return lists.map { list ->
        val file = fileForm(list.file)
        val about = titles.filter { (_, title) -> fileForm(title).let { it == file || file.startsWith("${it}_") } }.maxByOrNull { (_, title) -> title.length }
        // why: "Liked videos" is a whole name, not a list called "Liked" with the ending
        val name = list.title ?: about?.second ?: list.file.takeIf { it.lowercase() == LIKED_VIDEOS } ?: list.file.replace(videosSuffix, "")
        val builtin = builtinOf(list.id ?: about?.first.orEmpty(), setOf(name.lowercase(), list.file.lowercase()))
        val items = list.videos.map { (id, at) ->
            val url = "https://www.youtube.com/watch?v=$id"
            ForeignListed(known[url] ?: ForeignItem(ForeignLink(url), url), at)
        }
        ForeignPlaylist(name, items, builtin)
    }
}

private fun fileForm(title: String): String = title.trim().lowercase().map { if (it.isLetterOrDigit()) it else '_' }.joinToString("")

private fun builtinOf(id: String, names: Set<String>): BuiltinPlaylist? = when {
    id == "WL" || "watch later" in names -> BuiltinPlaylist.WATCH_LATER
    id.startsWith("LL") || LIKED_VIDEOS in names -> BuiltinPlaylist.LIKED
    else -> null
}

/** The videos of a `watch-history.json`. An ad is not something the user chose to watch, and a post or a game is nothing the app has. */
private fun watchHistory(text: String): TakeoutHistory {
    val chosen = takeoutJson.decodeFromString<List<TakeoutActivity>>(text.removePrefix(BOM)).filter { a -> a.details.none { "Google Ads" in it.name } }
    // why: Google words a post otherwise ("Viewed", not "Watched"), and one such title would shorten what all of them share
    val unwrap = titleUnwrapper(chosen.filter { a -> a.titleUrl?.let(::youtubeWatchUrl) != null }.map { it.title })
    val watches = mutableListOf<ForeignWatch>()
    var unreadable = 0
    for (a in chosen) {
        val url = a.titleUrl?.let { youtubeWatchUrl(it) ?: continue }
        val at = takeoutMillis(a.time)
        if (url == null || at == null) {
            unreadable++
            continue
        }
        val channel = a.subtitles.firstOrNull()
        watches += ForeignWatch(ForeignItem(ForeignLink(url), unwrap(a.title).ifBlank { url }, creator = itemCreator(channel?.url, channel?.name)), at)
    }
    return TakeoutHistory(watches, unreadable)
}

/** Takes off the words Google puts around every title in the language of the account ("Watched X", "X angesehen"): what all [titles] share. */
private fun titleUnwrapper(titles: List<String>): (String) -> String {
    val distinct = titles.distinct()
    val enough = distinct.size >= MIN_TITLES
    val start = if (enough) distinct.reduce { a, b -> a.commonPrefixWith(b) } else ""
    val end = if (enough) distinct.reduce { a, b -> a.commonSuffixWith(b) } else ""
    val before = start.take(start.indexOfLast { it.isWhitespace() } + 1).ifEmpty { "Watched " }
    val after = end.indexOfFirst { it.isWhitespace() }.let { if (it < 0) "" else end.drop(it) }
    return { it.removePrefix(before).removeSuffix(after) }
}
