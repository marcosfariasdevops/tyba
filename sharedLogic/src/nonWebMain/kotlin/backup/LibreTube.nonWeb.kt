package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

// why: a kind the user left out of the backup is missing, empty or null, so any of them tells the file
private val libreTubeHead = Regex(""""(watchHistory|watchPositions|searchHistory|localSubscriptions|customInstances|playlistBookmarks|localPlaylists|groups|channelGroups)"\s*:\s*(\[|null)""")
private val bareChannelId = Regex("UC[A-Za-z0-9_-]+")
private val playlistId = Regex("[A-Za-z0-9_-]+")

internal fun looksLikeLibreTube(file: ImportFile): Boolean = file.head.startsWith("{") && libreTubeHead.containsMatchIn(file.head)

/** LibreTube's backup: one JSON object with a list for each kind the user ticked there. Its subscriptions-only exports are NewPipe's or FreeTube's. */
internal fun readLibreTube(text: String): ForeignLibrary {
    val root = runCatching { Json.parseToJsonElement(text.removePrefix(BOM)).jsonObject }.getOrElse { throw IllegalArgumentException("not a LibreTube backup", it) }
    return LibreTubeBackup(root).library()
}

private class LibreTubeBackup(private val root: JsonObject) {
    private var unreadable = 0

    fun library(): ForeignLibrary {
        // why: a video has no time, only its place in the list, and the last one opened is at its end
        val watched = read(root["watchHistory"], ::videoOf).asReversed()
        val playlists = read(root["localPlaylists"], ::playlistOf).filter { it.items.isNotEmpty() }
        val videos = watched + playlists.flatMap { list -> list.items.map { it.item } }
        val known = videos.associateBy { it.link.url }
        val uploaders = videos.mapNotNull { it.creator }.associate { it.link.identity to it.name }
        val followed = read(filled("localSubscriptions", "subscriptions")) { o -> channelId(o.text("channelId") ?: o.text("url"))?.let { channel(it, o.text("name"), uploaders, directImage(o.text("avatar"))) } }
        val groups = read(filled("groups", "channelGroups"), ::groupOf)
        // why: a backup of the groups alone has no list of subscriptions, and a group holds only channels the user follows
        val grouped = groups.flatMap { it.members }.mapNotNull { m -> m.claim?.let { channel(it.target.id, null, uploaders) } }
        return ForeignLibrary(
            followed + grouped,
            groups,
            playlists,
            watched.map { ForeignWatch(it, null) },
            read(root["watchPositions"]) { placeOf(it, known) }.filter { it.positionMillis > 0 },
            read(root["playlistBookmarks"], ::bookmarkOf),
            unreadable,
        )
    }

    /** The first list under one of [names] that has something. */
    private fun filled(vararg names: String): JsonElement? = names.firstNotNullOfOrNull { name -> (root[name] as? JsonArray)?.takeIf { it.isNotEmpty() } }

    /** What [row] gives for each object of [list]; one it gives null for counts as unreadable. */
    private fun <T : Any> read(list: JsonElement?, row: (JsonObject) -> T?): List<T> = (list as? JsonArray).orEmpty().mapNotNull { element ->
        (element as? JsonObject)?.let(row).also { if (it == null) unreadable++ }
    }

    private fun videoOf(o: JsonObject): ForeignItem? {
        val url = watchUrl(o) ?: return null
        val uploader = o.text("uploaderUrl")
        return ForeignItem(
            ForeignLink(url),
            o.text("title")?.ifBlank { null } ?: url,
            creator = itemCreator(channelId(uploader)?.let(::channelPage) ?: uploader, o.text("uploader")),
            thumbnail = directImage(o.text("thumbnailUrl")),
            durationSeconds = o.number("duration")?.let { importedSeconds(it.toLong()) },
        )
    }

    private fun playlistOf(o: JsonObject): ForeignPlaylist = ForeignPlaylist((o["playlist"] as? JsonObject)?.text("name").orEmpty(), read(o["videos"], ::videoOf).map { ForeignListed(it) })

    private fun placeOf(o: JsonObject, known: Map<String, ForeignItem>): ForeignProgress? {
        val url = watchUrl(o) ?: return null
        val item = known[url] ?: ForeignItem(ForeignLink(url), url)
        return ForeignProgress(item, o.number("position")?.toLong() ?: 0, item.durationSeconds?.let { it * 1000 })
    }

    private fun bookmarkOf(o: JsonObject): ForeignBookmark? {
        val id = o.text("playlistId")?.takeIf(playlistId::matches) ?: return null
        return ForeignBookmark(ForeignLink("https://www.youtube.com/playlist?list=$id"), o.text("playlistName")?.ifBlank { null } ?: id)
    }

    private fun groupOf(o: JsonObject): ForeignGroup? {
        val name = o.text("name")?.ifBlank { null } ?: return null
        val members = (o["channels"] as? JsonArray).orEmpty().mapNotNull { channelId((it as? JsonPrimitive)?.contentOrNull) }
        return ForeignGroup(name, members.map { channel(it, null, emptyMap()).link })
    }
}

private fun watchUrl(o: JsonObject): String? = o.text("videoId")?.let { youtubeWatchUrl("https://www.youtube.com/watch?v=$it") }

private fun channelPage(id: String): String = "https://www.youtube.com/channel/$id"

/** The id of a channel given by it or by its address, which is only a path (`/channel/…`) in some backups. */
private fun channelId(text: String?): String? = text?.let { t -> youtubeChannelId(t) ?: t.takeIf(bareChannelId::matches) }

/** The channel [id], which a backup may list without a name; [uploaders] then has the one of its videos. */
private fun channel(id: String, name: String?, uploaders: Map<Any, String>, avatar: String? = null): ForeignChannel = youtubeChannel(id, name?.ifBlank { null } ?: uploaders[SubKey(YOUTUBE_SOURCE, id)], avatar)

// why: a Piped proxy puts the real host in "host" (https://github.com/libre-tube/LibreTube/issues/4140); its address dies with the instance
private fun directImage(url: String?): String? = webAddress(url)?.takeIf { "host=" !in it }
