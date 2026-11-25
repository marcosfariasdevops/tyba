package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.zip.ZipInputStream

public data class ParsedImport(
    val subs: List<Subscription>,
    val groups: List<Pair<String, List<SubKey>>> = emptyList(),
    val skipped: Int = 0,
)

private val json = Json { ignoreUnknownKeys = true }
private val channelUrl = Regex("/channel/([A-Za-z0-9_-]+)")

private fun yt(id: String, name: String?, avatar: String? = null) =
    Subscription(YOUTUBE_SOURCE, id, name?.ifBlank { null } ?: id, "https://www.youtube.com/channel/$id", avatar)

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun csvRows(text: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    fun endRow() { row.add(cell.toString()); cell.clear(); rows.add(row); row = mutableListOf() }
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
            c == '"' -> quoted = !quoted
            quoted -> cell.append(c)
            c == ',' -> { row.add(cell.toString()); cell.clear() }
            c == '\n' -> endRow()
            c != '\r' -> cell.append(c)
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

public fun parseTakeout(csv: String): ParsedImport {
    val rows = csvRows(csv.removePrefix("﻿")).filter { r -> r.any { it.isNotBlank() } }.drop(1)
    val subs = rows.mapNotNull { r -> r.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() }?.let { yt(it, r.getOrNull(2)?.trim()) } }
    return ParsedImport(subs, skipped = rows.size - subs.size)
}

public fun parseFreeTube(text: String): ParsedImport {
    val lines = text.removePrefix("﻿").lineSequence().filter { it.isNotBlank() }.mapNotNull {
        runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull()
    }.toList()
    require(lines.isNotEmpty()) { "not a FreeTube export" }
    val subs = LinkedHashMap<String, Subscription>()
    val groups = mutableListOf<Pair<String, List<SubKey>>>()
    var skipped = 0
    for (p in lines) {
        val old = p.str("channelId")
        if (old != null) {
            subs.putIfAbsent(old, yt(old, p.str("channelName"), p.str("channelThumbnail")))
            continue
        }
        val keys = mutableListOf<SubKey>()
        for (s in (p["subscriptions"] as? JsonArray).orEmpty()) {
            val o = s as? JsonObject
            val id = o?.str("id")
            if (id == null) { skipped++; continue }
            subs.putIfAbsent(id, yt(id, o.str("name"), o.str("thumbnail")))
            keys.add(SubKey(YOUTUBE_SOURCE, id))
        }
        if (p.str("_id") != "allChannels") p.str("name")?.let { groups.add(it to keys) }
    }
    return ParsedImport(subs.values.toList(), groups, skipped)
}

public fun parseNewPipeJson(json: String): ParsedImport {
    val arr = runCatching { Json.parseToJsonElement(json).jsonObject["subscriptions"]!!.jsonArray }
        .getOrElse { throw IllegalArgumentException("not a NewPipe export", it) }
    var skipped = 0
    val subs = arr.mapNotNull { e ->
        val o = e as? JsonObject
        val id = if (o?.get("service_id")?.jsonPrimitive?.int == 0) o.str("url")?.let { channelUrl.find(it)?.groupValues?.get(1) } else null
        if (id == null) skipped++
        id?.let { yt(it, o?.str("name")) }
    }
    return ParsedImport(subs, skipped = skipped)
}

public fun parseNewPipeZip(bytes: ByteArray): ParsedImport {
    val file = File.createTempFile("newpipe", ".db")
    try {
        ZipInputStream(bytes.inputStream()).use { z ->
            generateSequence { z.nextEntry }.firstOrNull { it.name == "newpipe.db" }
                ?: throw IllegalArgumentException("newpipe.db not found in zip")
            file.outputStream().use { z.copyTo(it) }
        }
        val uidToKey = HashMap<Long, SubKey>()
        val subs = mutableListOf<Subscription>()
        var skipped = 0
        val groupRows = mutableListOf<Pair<Long, String>>()
        val members = mutableListOf<Pair<Long, Long>>()
        val c = BundledSQLiteDriver().open(file.path, SQLITE_OPEN_READONLY)
        try {
            c.prepare("SELECT uid, service_id, url, name, avatar_url FROM subscriptions").use { st ->
                while (st.step()) {
                    val id = if (st.getLong(1) == 0L && !st.isNull(2)) channelUrl.find(st.getText(2))?.groupValues?.get(1) else null
                    if (id == null) { skipped++; continue }
                    uidToKey[st.getLong(0)] = SubKey(YOUTUBE_SOURCE, id)
                    subs.add(yt(id, if (st.isNull(3)) null else st.getText(3), if (st.isNull(4)) null else st.getText(4)))
                }
            }
            c.prepare("SELECT uid, name FROM feed_group ORDER BY sort_order").use { st ->
                while (st.step()) groupRows.add(st.getLong(0) to st.getText(1))
            }
            c.prepare("SELECT group_id, subscription_id FROM feed_group_subscription_join").use { st ->
                while (st.step()) members.add(st.getLong(0) to st.getLong(1))
            }
        } finally {
            c.close()
        }
        val groups = groupRows.map { (gid, name) -> name to members.filter { it.first == gid }.mapNotNull { uidToKey[it.second] } }
        return ParsedImport(subs, groups, skipped)
    } finally {
        file.delete()
    }
}

public suspend fun Library.importTakeout(csv: String): ImportResult = parseTakeout(csv).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }

public suspend fun Library.importFreeTube(text: String): ImportResult = parseFreeTube(text).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }

public suspend fun Library.importNewPipe(bytes: ByteArray): ImportResult {
    val zip = bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() && bytes[2] == 3.toByte() && bytes[3] == 4.toByte()
    return (if (zip) parseNewPipeZip(bytes) else parseNewPipeJson(bytes.decodeToString())).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }
}

/** Whether [name] is a Mihon backup (.tachibk or .proto.gz). Such a file goes through [previewMihon] and its mapping step, not [importFile]. */
public fun isMihonBackup(name: String): Boolean = name.lowercase().let { it.endsWith(".tachibk") || it.endsWith(".proto.gz") }

/** Which import file kinds [importFile] knows, chosen from the file name (and, for JSON, its content). */
public sealed interface ImportOutcome {
    public data class Imported(val result: ImportResult) : ImportOutcome
    public data object Unknown : ImportOutcome
}

/**
 * Imports a subscription file, choosing the parser from [name]'s extension.
 * why: a .json is NewPipe when it carries "app_version", otherwise FreeTube.
 */
public suspend fun Library.importFile(name: String, bytes: ByteArray): ImportOutcome {
    val n = name.lowercase()
    val result = when {
        n.endsWith(".opml") || n.endsWith(".xml") -> importOpml(bytes.decodeToString())
        n.endsWith(".csv") -> importTakeout(bytes.decodeToString())
        n.endsWith(".zip") -> importNewPipe(bytes)
        n.endsWith(".json") -> if (bytes.decodeToString().contains("\"app_version\"")) importNewPipe(bytes) else importFreeTube(bytes.decodeToString())
        n.endsWith(".db") -> importFreeTube(bytes.decodeToString())
        else -> return ImportOutcome.Unknown
    }
    return ImportOutcome.Imported(result)
}
