package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

internal const val BOM: String = "\uFEFF"

public data class ParsedImport(
    val subs: List<Subscription>,
    val groups: List<Pair<String, List<SubKey>>> = emptyList(),
    val skipped: Int = 0,
)

private val json = Json { ignoreUnknownKeys = true }

internal val channelUrl = Regex("/channel/([A-Za-z0-9_-]+)")

internal fun yt(id: String, name: String?, avatar: String? = null) = Subscription(YOUTUBE_SOURCE, id, name?.ifBlank { null } ?: id, "https://www.youtube.com/channel/$id", avatar)

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun csvRows(text: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = emptyList<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    fun endRow() {
        row += cell.toString()
        cell.clear()
        rows.add(row)
        row = emptyList()
    }
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> {
                cell.append('"')
                i++
            }

            c == '"' -> quoted = !quoted

            quoted -> cell.append(c)

            c == ',' -> {
                row += cell.toString()
                cell.clear()
            }

            c == '\n' -> endRow()

            c != '\r' -> cell.append(c)
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

public fun parseTakeout(csv: String): ParsedImport {
    val rows = csvRows(csv.removePrefix(BOM)).filter { r -> r.any { it.isNotBlank() } }.drop(1)
    val subs = rows.mapNotNull { r -> r.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() }?.let { yt(it, r.getOrNull(2)?.trim()) } }
    return ParsedImport(subs, skipped = rows.size - subs.size)
}

public fun parseFreeTube(text: String): ParsedImport {
    val lines = text.removePrefix(BOM).lineSequence().filter { it.isNotBlank() }.mapNotNull {
        runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull()
    }.toList()
    require(lines.isNotEmpty()) { "not a FreeTube export" }
    val subs = LinkedHashMap<String, Subscription>()
    val groups = mutableListOf<Pair<String, List<SubKey>>>()
    var skipped = 0
    for (p in lines) {
        val old = p.str("channelId")
        if (old != null) {
            val _ = subs.getOrPut(old) { yt(old, p.str("channelName"), p.str("channelThumbnail")) }
            continue
        }
        val keys = mutableListOf<SubKey>()
        for (s in (p["subscriptions"] as? JsonArray).orEmpty()) {
            val o = s as? JsonObject
            val id = o?.str("id")
            if (id == null) {
                skipped++
                continue
            }
            val _ = subs.getOrPut(id) { yt(id, o.str("name"), o.str("thumbnail")) }
            keys.add(SubKey(YOUTUBE_SOURCE, id))
        }
        if (p.str("_id") != "allChannels") p.str("name")?.let { groups.add(it to keys) }
    }
    return ParsedImport(subs.values.toList(), groups, skipped)
}

public fun parseNewPipeJson(json: String): ParsedImport {
    val arr = runCatching { Json.parseToJsonElement(json).jsonObject.getValue("subscriptions").jsonArray }
        .getOrElse { throw IllegalArgumentException("not a NewPipe export", it) }
    var skipped = 0
    val subs = arr.mapNotNull { e ->
        val o = e as? JsonObject
        val id = if ((o?.get("service_id") as? JsonPrimitive)?.intOrNull == 0) o.str("url")?.let { channelUrl.find(it)?.groupValues?.get(1) } else null
        if (id == null) skipped++
        id?.let { yt(it, o?.str("name")) }
    }
    return ParsedImport(subs, skipped = skipped)
}

/** Whether [name] is a Mihon backup (.tachibk or .proto.gz). [BackupRepository.openFile] sends such a file to [BackupRepository.previewMihon] and its mapping step. */
public fun isMihonBackup(name: String): Boolean = name.lowercase().let { it.endsWith(".tachibk") || it.endsWith(".proto.gz") }
