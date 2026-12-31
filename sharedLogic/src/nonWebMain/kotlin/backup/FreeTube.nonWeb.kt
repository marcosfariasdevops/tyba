package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

// why: a profile names its "_id" after its channels, which can be past the head
private val profileHead = Regex(""""subscriptions"\s*:\s*\[\s*\{\s*"id"""")

internal fun looksLikeFreeTube(file: ImportFile): Boolean {
    val head = file.head
    val video = "\"playlistName\"" in head || "\"videoId\"" in head
    return (head.startsWith("[") && video) || (head.startsWith("{") && (video || "\"_id\"" in head || "\"channelId\"" in head || profileHead.containsMatchIn(head)))
}

public fun parseFreeTube(text: String): ParsedImport = subscriptionsOf(freeTubeRecords(text))

/** `profiles.db`, `playlists.db` or `history.db` (https://docs.freetubeapp.io/usage/data-location), or an export of one from the settings. */
internal fun readFreeTube(text: String): ForeignLibrary {
    val (lists, others) = freeTubeRecords(text).partition { it["videos"] is JsonArray }
    val (watched, profiles) = others.partition { "videoId" in it }
    val followed = subscriptionsOf(profiles).toForeign()
    var unreadable = followed.unreadable
    val playlists = lists.map { list ->
        val videos = (list["videos"] as? JsonArray).orEmpty()
        val items = videos.mapNotNull { v -> (v as? JsonObject)?.let { o -> videoOf(o)?.let { ForeignListed(it, o.millis("timeAdded")) } } }
        unreadable += videos.size - items.size
        val name = list.text("playlistName").orEmpty()
        ForeignPlaylist(name, items, builtinOf(list.text("_id"), name))
    }
    val history = mutableListOf<ForeignWatch>()
    val progress = mutableListOf<ForeignProgress>()
    for (record in watched) {
        val item = videoOf(record)
        val at = record.millis("timeWatched")
        val position = ((record.number("watchProgress") ?: 0.0) * 1000).toLong()
        if (item == null || (at == null && position <= 0)) {
            unreadable++
            continue
        }
        if (at != null) history += ForeignWatch(item, at)
        if (position > 0) progress += ForeignProgress(item, position, item.durationSeconds?.let { it * 1000 }, atMillis = at)
    }
    return ForeignLibrary(followed.subscriptions, followed.groups, playlists.filter { it.items.isNotEmpty() }, history, progress, unreadable = unreadable)
}

internal fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }

private fun JsonObject.millis(key: String): Long? = number(key)?.toLong()?.takeIf { it > 0 }

/**
 * The records of a data file, one JSON object a line, or of an export that is one JSON array. The file is a log (NeDB's "append-only" format):
 * a changed record is written again under its `_id`, and a removed one leaves a line that says so, so the last line of each counts.
 */
private fun freeTubeRecords(text: String): List<JsonObject> {
    val body = text.removePrefix(BOM).trim()
    val lines = if (body.startsWith("[")) {
        runCatching { Json.parseToJsonElement(body).jsonArray.mapNotNull { it as? JsonObject } }.getOrDefault(emptyList())
    } else {
        body.lineSequence().filter { it.isNotBlank() }.mapNotNull { line -> runCatching { Json.parseToJsonElement(line).jsonObject }.getOrNull() }.toList()
    }
    require(lines.isNotEmpty()) { "not a FreeTube export" }
    val records = LinkedHashMap<Any, JsonObject>()
    lines.forEachIndexed { i, line ->
        val id = line.text("_id")?.ifEmpty { null }
        val removed = (line["\$\$deleted"] as? JsonPrimitive)?.booleanOrNull == true
        if (!removed) {
            records[id ?: i] = line
        } else if (id != null) {
            records.remove(id)
        }
    }
    return records.values.toList()
}

private fun subscriptionsOf(records: List<JsonObject>): ParsedImport {
    val subs = LinkedHashMap<String, Subscription>()
    val groups = mutableListOf<Pair<String, List<SubKey>>>()
    var skipped = 0
    fun follow(id: String, name: String?, avatar: String?) {
        val _ = subs.getOrPut(id) { Subscription(YOUTUBE_SOURCE, id, name?.ifBlank { null } ?: id, "https://www.youtube.com/channel/$id", avatar) }
    }
    for (p in records) {
        val old = p.text("channelId")
        if (old != null) {
            follow(old, p.text("channelName"), p.text("channelThumbnail"))
            continue
        }
        val keys = mutableListOf<SubKey>()
        for (s in (p["subscriptions"] as? JsonArray).orEmpty()) {
            val o = s as? JsonObject
            val id = o?.text("id")
            if (id == null) {
                skipped++
                continue
            }
            follow(id, o.text("name"), o.text("thumbnail"))
            keys.add(SubKey(YOUTUBE_SOURCE, id))
        }
        if (p.text("_id") != "allChannels") p.text("name")?.let { groups.add(it to keys) }
    }
    return ParsedImport(subs.values.toList(), groups, skipped)
}

private fun videoOf(video: JsonObject): ForeignItem? {
    val url = video.text("videoId")?.let { youtubeWatchUrl("https://www.youtube.com/watch?v=$it") } ?: return null
    val channel = video.text("authorId")?.ifBlank { null }?.let { "https://www.youtube.com/channel/$it" }
    return ForeignItem(
        ForeignLink(url),
        video.text("title")?.ifBlank { null } ?: url,
        creator = itemCreator(channel, video.text("author")),
        durationSeconds = video.number("lengthSeconds")?.let { importedSeconds(it.toLong()) },
    )
}

private fun builtinOf(id: String?, name: String): BuiltinPlaylist? = when {
    id == "favorites" || name.equals("Favorites", ignoreCase = true) -> BuiltinPlaylist.LIKED
    id == "watchLater" || name.equals("Watch Later", ignoreCase = true) -> BuiltinPlaylist.WATCH_LATER
    else -> null
}
