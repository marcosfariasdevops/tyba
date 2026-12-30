package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.sqlite.SQLiteConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.normalizeFeedUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.ImportResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.coroutines.cancellation.CancellationException

internal const val BOM: String = "\uFEFF"

public data class ParsedImport(
    val subs: List<Subscription>,
    val groups: List<Pair<String, List<SubKey>>> = emptyList(),
    val skipped: Int = 0,
)

private val json = Json { ignoreUnknownKeys = true }
private val channelUrl = Regex("/channel/([A-Za-z0-9_-]+)")

private fun yt(id: String, name: String?, avatar: String? = null) = Subscription(YOUTUBE_SOURCE, id, name?.ifBlank { null } ?: id, "https://www.youtube.com/channel/$id", avatar)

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
            subs.getOrPut(old) { yt(old, p.str("channelName"), p.str("channelThumbnail")) }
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
            subs.getOrPut(id) { yt(id, o.str("name"), o.str("thumbnail")) }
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

internal const val NEWPIPE_DB: String = "newpipe.db"

public fun parseNewPipeZip(bytes: ByteArray): ParsedImport = parseNewPipeZip(bytes, IMPORT_MAX_DATABASE_BYTES)

internal fun parseNewPipeZip(bytes: ByteArray, maxDbBytes: Long): ParsedImport = ImportFile(bytes, maxDatabaseBytes = maxDbBytes).use { it.database(NEWPIPE_DB, ::readNewPipe) }

/** The subscriptions and groups of a `newpipe.db`. */
internal fun readNewPipe(db: SQLiteConnection): ParsedImport {
    val uidToKey = HashMap<Long, SubKey>()
    val subs = mutableListOf<Subscription>()
    var skipped = 0
    val groupRows = mutableListOf<Pair<Long, String>>()
    val members = mutableListOf<Pair<Long, Long>>()
    db.prepare("SELECT uid, service_id, url, name, avatar_url FROM subscriptions").use { st ->
        while (st.step()) {
            val id = if (st.getLong(1) == 0L && !st.isNull(2)) channelUrl.find(st.getText(2))?.groupValues?.get(1) else null
            if (id == null) {
                skipped++
                continue
            }
            uidToKey[st.getLong(0)] = SubKey(YOUTUBE_SOURCE, id)
            subs.add(yt(id, if (st.isNull(3)) null else st.getText(3), if (st.isNull(4)) null else st.getText(4)))
        }
    }
    var groupTables = 0
    db.prepare("SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('feed_group', 'feed_group_subscription_join')").use { st ->
        while (st.step()) groupTables++
    }
    // why: older NewPipe exports have no groups
    if (groupTables == 2) {
        db.prepare("SELECT uid, name FROM feed_group ORDER BY sort_order").use { st ->
            while (st.step()) groupRows.add(st.getLong(0) to st.getText(1))
        }
        db.prepare("SELECT group_id, subscription_id FROM feed_group_subscription_join").use { st ->
            while (st.step()) members.add(st.getLong(0) to st.getLong(1))
        }
    }
    val groups = groupRows.map { (gid, name) -> name to members.filter { it.first == gid }.mapNotNull { uidToKey[it.second] } }
    return ParsedImport(subs, groups, skipped)
}

/** The feeds and folders of an OPML file as subscriptions and groups; a feed whose address is no http(s) URL is skipped. */
internal fun parseOpmlImport(xml: String): ParsedImport {
    val opml = parseOpml(xml)
    val urls = opml.feeds.map { it.xmlUrl }.toSet().mapNotNull { u -> runCatching { normalizeFeedUrl(u) }.getOrNull()?.let { u to it } }.toMap()
    val valid = opml.feeds.filter { it.xmlUrl in urls }
    val subs = valid.map { f ->
        val k = opmlKeyOf(urls.getValue(f.xmlUrl))
        Subscription(k.source, k.creatorId, name = f.title, url = f.htmlUrl)
    }
    val groups = opml.folders.map { (name, xs) -> name to xs.mapNotNull { urls[it] }.map(::opmlKeyOf) }
    return ParsedImport(subs, groups, skipped = opml.feeds.size - valid.size)
}

/** These subscriptions and groups for the import pipeline; their sources are known, so no extension is asked. */
internal fun ParsedImport.toForeign(): ForeignLibrary = ForeignLibrary(
    subscriptions = subs.map { ForeignChannel(channelLink(it.key, it.url), it.name, it.avatar, page = it.url) },
    groups = groups.map { (name, keys) -> ForeignGroup(name, keys.map { channelLink(it) }) },
    unreadable = skipped,
)

/** Whether [name] is a Mihon backup (.tachibk or .proto.gz). [BackupRepository.openFile] sends such a file to [BackupRepository.previewMihon] and its mapping step. */
public fun isMihonBackup(name: String): Boolean = name.lowercase().let { it.endsWith(".tachibk") || it.endsWith(".proto.gz") }

/** What a file the user picked turned out to be, from [BackupRepository.openFile]; the UI shows each one and decides nothing. */
public sealed interface ImportOutcome {
    /** Subscriptions were imported (OPML, Takeout, NewPipe, FreeTube). */
    public data class Imported(val result: ImportResult) : ImportOutcome

    /** A Mihon backup, read and waiting for its mapping step (docs/backup.md). */
    public data class Mihon(val preview: MihonPreview) : ImportOutcome

    /** A Tyba backup, read and checked, waiting for the user's picks. */
    public data class Restore(val preview: RestorePreview) : ImportOutcome

    /** An encrypted Tyba backup (ADR 0008): [unlock] it with its password. */
    public class Locked internal constructor(private val backup: BackupRepository, private val bytes: ByteArray) : ImportOutcome {
        /** Reads the backup with [password]; a wrong password is [UnlockOutcome.WrongPassword], never an exception. */
        public suspend fun unlock(password: String): UnlockOutcome = try {
            UnlockOutcome.Opened(backup.previewRestore(bytes, password))
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: WrongBackupPassword) {
            UnlockOutcome.WrongPassword
        } catch (e: BackupRejected) {
            UnlockOutcome.Rejected(e.errorText())
        }
    }

    /** A file of a known kind that could not be read; [reason] is shown to the user. */
    public data class Rejected(val reason: String) : ImportOutcome

    /** Not a kind of file Tyba reads. */
    public data object Unknown : ImportOutcome
}

/** How unlocking a [ImportOutcome.Locked] backup went. */
public sealed interface UnlockOutcome {
    public data class Opened(val preview: RestorePreview) : UnlockOutcome
    public data object WrongPassword : UnlockOutcome
    public data class Rejected(val reason: String) : UnlockOutcome
}
