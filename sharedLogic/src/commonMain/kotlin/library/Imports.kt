package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath
import okio.buffer
import okio.openZip
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random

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
            subs.putIfAbsent(old, yt(old, p.str("channelName"), p.str("channelThumbnail")))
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
            subs.putIfAbsent(id, yt(id, o.str("name"), o.str("thumbnail")))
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

private const val NEWPIPE_DB_MAX_BYTES = 256L * 1024 * 1024

public fun parseNewPipeZip(bytes: ByteArray): ParsedImport = parseNewPipeZip(bytes, NEWPIPE_DB_MAX_BYTES)

// why: a zip is untrusted input; a truncated archive or a file that is not a NewPipe database must read as a refused import, not as an I/O or SQLite crash
internal fun parseNewPipeZip(bytes: ByteArray, maxDbBytes: Long): ParsedImport = try {
    readNewPipeZip(bytes, maxDbBytes)
} catch (e: IOException) {
    throw IllegalArgumentException("not a NewPipe export", e)
} catch (e: androidx.sqlite.SQLiteException) {
    throw IllegalArgumentException("not a NewPipe export", e)
}

private fun readNewPipeZip(bytes: ByteArray, maxDbBytes: Long): ParsedImport {
    val fs = systemFileSystem()
    val stem = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "newpipe-${Random.nextLong().toULong()}"
    val zipFile = "$stem.zip".toPath()
    val file = "$stem.db".toPath()
    try {
        fs.write(zipFile) { write(bytes) }
        fs.openZip(zipFile).use { zip ->
            val entry = "/newpipe.db".toPath()
            if (zip.metadataOrNull(entry)?.isRegularFile != true) throw IllegalArgumentException("newpipe.db not found in zip")
            // why: a zip is untrusted input; one entry could expand to fill the disk
            zip.source(entry).buffer().use { input ->
                fs.sink(file).buffer().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxDbBytes) throw BackupRejected("newpipe.db is larger than 256 MB")
                        out.write(buf, 0, n)
                    }
                }
            }
        }
        val uidToKey = HashMap<Long, SubKey>()
        val subs = mutableListOf<Subscription>()
        var skipped = 0
        val groupRows = mutableListOf<Pair<Long, String>>()
        val members = mutableListOf<Pair<Long, Long>>()
        val c = BundledSQLiteDriver().open(file.toString(), SQLITE_OPEN_READONLY)
        try {
            c.prepare("SELECT uid, service_id, url, name, avatar_url FROM subscriptions").use { st ->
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
            c.prepare("SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('feed_group', 'feed_group_subscription_join')").use { st ->
                while (st.step()) groupTables++
            }
            // why: older NewPipe exports have no groups
            if (groupTables == 2) {
                c.prepare("SELECT uid, name FROM feed_group ORDER BY sort_order").use { st ->
                    while (st.step()) groupRows.add(st.getLong(0) to st.getText(1))
                }
                c.prepare("SELECT group_id, subscription_id FROM feed_group_subscription_join").use { st ->
                    while (st.step()) members.add(st.getLong(0) to st.getLong(1))
                }
            }
        } finally {
            c.close()
        }
        val groups = groupRows.map { (gid, name) -> name to members.filter { it.first == gid }.mapNotNull { uidToKey[it.second] } }
        return ParsedImport(subs, groups, skipped)
    } finally {
        runCatching { fs.delete(zipFile, mustExist = false) }
        runCatching { fs.delete(file, mustExist = false) }
    }
}

public suspend fun Library.importTakeout(csv: String): ImportResult = parseTakeout(csv).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }

public suspend fun Library.importFreeTube(text: String): ImportResult = parseFreeTube(text).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }

public suspend fun Library.importNewPipe(bytes: ByteArray): ImportResult {
    val zip = bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() && bytes[2] == 3.toByte() && bytes[3] == 4.toByte()
    return (if (zip) parseNewPipeZip(bytes) else parseNewPipeJson(bytes.decodeToString())).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }
}

/** Whether [name] is a Mihon backup (.tachibk or .proto.gz). [openFile] sends such a file to [previewMihon] and its mapping step. */
public fun isMihonBackup(name: String): Boolean = name.lowercase().let { it.endsWith(".tachibk") || it.endsWith(".proto.gz") }

/** What a file the user picked turned out to be, from [Library.openFile]; the UI shows each one and decides nothing. */
public sealed interface ImportOutcome {
    /** Subscriptions were imported (OPML, Takeout, NewPipe, FreeTube). */
    public data class Imported(val result: ImportResult) : ImportOutcome

    /** A Mihon backup, read and waiting for its mapping step (docs/backup.md). */
    public data class Mihon(val preview: MihonPreview) : ImportOutcome

    /** A Tyba backup, read and checked, waiting for the user's picks. */
    public data class Restore(val preview: RestorePreview) : ImportOutcome

    /** An encrypted Tyba backup (ADR 0008): [unlock] it with its password. */
    public class Locked internal constructor(private val library: Library, private val bytes: ByteArray) : ImportOutcome {
        /** Reads the backup with [password]; a wrong password is [UnlockOutcome.WrongPassword], never an exception. */
        public suspend fun unlock(password: String): UnlockOutcome = try {
            UnlockOutcome.Opened(library.previewRestore(bytes, password))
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

/**
 * Opens a file the user picked, whatever its kind: a Mihon backup by its name (.tachibk, .proto.gz), an encrypted Tyba backup by its header,
 * a Tyba backup by its gzip header, else a subscription export by its name ([importFile]). A file of a known kind that does not read is
 * [ImportOutcome.Rejected]. Writes nothing except for an imported subscription file.
 */
public suspend fun Library.openFile(name: String, bytes: ByteArray): ImportOutcome = try {
    when {
        isMihonBackup(name) -> ImportOutcome.Mihon(previewMihon(bytes))

        isEncryptedBackup(bytes) -> ImportOutcome.Locked(this, bytes)

        // why: a Tyba backup is told by its content, since users rename it; Mihon's own gzip files were caught by name above.
        bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte() -> ImportOutcome.Restore(previewRestore(bytes))

        else -> importFile(name, bytes)
    }
} catch (e: CancellationException) {
    throw e
} catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
    // why: the failure is reported, never fatal here; CancellationException is rethrown above
    ImportOutcome.Rejected(e.errorText())
}

/**
 * Imports a subscription file, choosing the parser from [name]'s extension; [ImportOutcome.Imported] or [ImportOutcome.Unknown].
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
