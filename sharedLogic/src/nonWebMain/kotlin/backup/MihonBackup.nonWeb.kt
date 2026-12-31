package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.maxMemoryBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.hostAllowed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.linkDomain
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.protobuf.ProtoBuf
import okio.Buffer
import okio.GzipSink
import okio.GzipSource
import okio.IOException
import okio.buffer
import okio.use

// why: the unpacked bytes are held whole next to the decoded tree, so the cap follows the heap
internal val MIHON_MAX_BYTES: Int = minOf(64L * 1024 * 1024, maxMemoryBytes() / 8).toInt()

/** Reads a Mihon `.tachibk` (gzip'd protobuf); anything else, or more than [maxBytes] unpacked, is rejected. */
@OptIn(ExperimentalSerializationApi::class)
internal fun decodeMihonBackup(bytes: ByteArray, maxBytes: Int = MIHON_MAX_BYTES): MBackup {
    // why: 18 bytes is the smallest gzip (10-byte header, 8-byte trailer); a shorter file has no trailer to read
    if (bytes.size < 18 || bytes[0] != 0x1f.toByte() || bytes[1] != 0x8b.toByte()) throw BackupRejected("Not a Mihon backup")
    // why: the gzip trailer holds the unpacked size, so the buffer is allocated once at its exact size and no copy follows
    val size = (0..3).fold(0L) { acc, i -> acc or ((bytes[bytes.size - 4 + i].toLong() and 0xff) shl (8 * i)) }
    if (size > maxBytes) throw BackupRejected("Backup is too large")
    val raw = try {
        GzipSource(Buffer().write(bytes)).buffer().use { input ->
            val out = ByteArray(size.toInt())
            var filled = 0
            while (filled < out.size) {
                val n = input.read(out, filled, out.size - filled)
                if (n < 0) break
                filled += n
            }
            if (filled != out.size || !input.exhausted()) throw BackupRejected("Backup is too large")
            out
        }
    } catch (e: IOException) {
        throw BackupRejected("Not a Mihon backup", e)
    }
    return try {
        ProtoBuf.decodeFromByteArray(MBackup.serializer(), raw).also { if (it.hasAnime) it.animeRepos = animeReposOf(raw) }
    } catch (e: SerializationException) {
        throw BackupRejected("Not a Mihon backup", e)
    } catch (e: IllegalArgumentException) {
        throw BackupRejected("Not a Mihon backup", e)
    }
}

private val indexJson = Json { ignoreUnknownKeys = true }

/** Source id to base URL from a repo's `index.min.json`; entries with an unreadable id or no base URL are skipped. */
internal fun parseMihonIndex(json: String): Map<Long, String> {
    val root = try {
        indexJson.parseToJsonElement(json)
    } catch (ignored: SerializationException) {
        return emptyMap()
    }
    val out = LinkedHashMap<Long, String>()
    for (ext in (root as? JsonArray).orEmpty()) {
        val sources = (ext as? JsonObject)?.get("sources") as? JsonArray ?: continue
        for (s in sources) {
            val o = s as? JsonObject ?: continue
            val id = (o["id"] as? JsonPrimitive)?.content?.toLongOrNull() ?: continue
            val base = (o["baseUrl"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() } ?: continue
            out[id] = base
        }
    }
    return out
}

/** The `index.min.json` URL of a repo; null unless the repo is https (why: the fetch must not go in the clear). */
internal fun mihonIndexUrl(repoBaseUrl: String): String? {
    val base = repoBaseUrl.trim()
    if (!base.startsWith("https://") || base.length <= "https://".length) return null
    return base.trimEnd('/') + "/index.min.json"
}

/** What a match needs of an installed extension. */
internal data class ExtensionDomains(val id: String, val name: String, val domains: List<String>, val sourceNames: List<String>)

/** The extension that serves [baseUrl]: an exact host first, then a parent domain; ties go to the first. */
internal fun matchByHost(baseUrl: String, extensions: List<ExtensionDomains>): String? {
    val host = linkDomain(baseUrl) ?: return null
    extensions.firstOrNull { e -> e.domains.any { it.lowercase().removePrefix("www.") == host } }?.let { return it.id }
    return extensions.firstOrNull { hostAllowed(host, it.domains.map(String::lowercase)) }?.id
}

private fun nameKey(s: String) = s.lowercase().filter(Char::isLetterOrDigit)

/** The one extension whose name or a source name equals [name] ignoring case, spaces and punctuation; null on none or several. */
internal fun matchByName(name: String, extensions: List<ExtensionDomains>): String? {
    val key = nameKey(name).ifEmpty { return null }
    return extensions.singleOrNull { e -> nameKey(e.name) == key || e.sourceNames.any { nameKey(it) == key } }?.id
}

/** [backup] as a Mihon `.tachibk`. */
@OptIn(ExperimentalSerializationApi::class)
internal fun encodeMihonBackup(backup: MBackup): ByteArray {
    val out = Buffer()
    GzipSink(out).buffer().use { it.write(ProtoBuf.encodeToByteArray(MBackup.serializer(), backup)) }
    return out.readByteArray()
}

// why: other apps use these field numbers for something else, which must not refuse a library that reads fine
@OptIn(ExperimentalSerializationApi::class)
private fun animeReposOf(raw: ByteArray): List<MRepo> = try {
    ProtoBuf.decodeFromByteArray(MAnimeRepos.serializer(), raw).let { it.anime + it.oldAnime + it.oldManga }
} catch (ignored: IllegalArgumentException) {
    emptyList()
}
