package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.maxMemoryBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.hostAllowed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.linkDomain
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import kotlinx.datetime.TimeZone
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import okio.Buffer
import okio.GzipSource
import okio.IOException
import okio.buffer
import okio.use
import kotlin.math.roundToInt

// why: the unpacked bytes are held whole next to the decoded tree, so the cap follows the heap
internal val MIHON_MAX_BYTES: Int = minOf(64L * 1024 * 1024, maxMemoryBytes() / 8).toInt()

/** Mihon's `Backup` message: only the fields the import needs. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MBackup(
    @ProtoNumber(1) val manga: List<MManga> = emptyList(),
    @ProtoNumber(2) val categories: List<MCategory> = emptyList(),
    @ProtoNumber(100) val brokenSources: List<MSource> = emptyList(),
    @ProtoNumber(101) val sources: List<MSource> = emptyList(),
    @ProtoNumber(106) val repos: List<MRepo> = emptyList(),
)

/** Mihon's `BackupManga` message. [categories] holds the `order` of each category the manga is in. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MManga(
    @ProtoNumber(1) val source: Long = 0,
    @ProtoNumber(2) val url: String = "",
    @ProtoNumber(3) val title: String = "",
    @ProtoNumber(9) val thumbnailUrl: String? = null,
    @ProtoNumber(13) val dateAdded: Long = 0,
    @ProtoNumber(16) val chapters: List<MChapter> = emptyList(),
    @ProtoNumber(17) val categories: List<Long> = emptyList(),
    @ProtoNumber(18) val tracking: List<MTracking> = emptyList(),
    // why: Mihon leaves the field out when it is true
    @ProtoNumber(100) val favorite: Boolean = true,
)

/** Mihon's `BackupChapter` message. [lastPageRead] is 0-based; a negative [chapterNumber] means unknown. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MChapter(
    @ProtoNumber(1) val url: String = "",
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(4) val read: Boolean = false,
    @ProtoNumber(6) val lastPageRead: Long = 0,
    @ProtoNumber(9) val chapterNumber: Float = 0f,
)

/** Mihon's `BackupCategory` message. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MCategory(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val order: Long = 0,
)

/** Mihon's `BackupTracking` message. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MTracking(
    @ProtoNumber(1) val syncId: Int = 0,
    @ProtoNumber(2) val libraryId: Long = 0,
    @ProtoNumber(3) val mediaIdInt: Int = 0,
    @ProtoNumber(4) val trackingUrl: String = "",
    @ProtoNumber(5) val title: String = "",
    @ProtoNumber(6) val lastChapterRead: Float = 0f,
    @ProtoNumber(7) val totalChapters: Int = 0,
    @ProtoNumber(8) val score: Float = 0f,
    @ProtoNumber(9) val status: Int = 0,
    @ProtoNumber(10) val startedReadingDate: Long = 0,
    @ProtoNumber(11) val finishedReadingDate: Long = 0,
    @ProtoNumber(100) val mediaId: Long = 0,
) {
    val remoteId: String? get() = mediaId.takeIf { it > 0 }?.toString() ?: mediaIdInt.takeIf { it > 0 }?.toString()
}

/** Mihon's `BackupSource` message. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MSource(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val sourceId: Long = 0,
)

/** Mihon's `BackupExtensionRepos` message. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MRepo(
    @ProtoNumber(1) val baseUrl: String = "",
    @ProtoNumber(2) val name: String = "",
)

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
        ProtoBuf.decodeFromByteArray(MBackup.serializer(), raw)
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
    return extensions.filter { e -> nameKey(e.name) == key || e.sourceNames.any { nameKey(it) == key } }.singleOrNull()?.id
}

/** The normal form of a chapter link: path and query only, with a leading slash and no trailing one. */
internal fun chapterPath(url: String): String {
    if (url.isBlank()) return ""
    val s = url.trim().substringBefore('#')
    val noHost = if ("://" in s) s.substringAfter("://").let { r -> r.substring(r.indexOfFirst { it == '/' || it == '?' }.takeIf { it >= 0 } ?: r.length) } else s
    val path = noHost.substringBefore('?').let { if (it.startsWith("/")) it else "/$it" }.let { if (it.length > 1) it.trimEnd('/').ifEmpty { "/" } else it }
    val query = if ('?' in noHost) "?" + noHost.substringAfter('?') else ""
    return path + query
}

/** Tyba's tracker service name for a Mihon tracker id. */
internal fun trackerService(syncId: Int): String = when (syncId) {
    1 -> "mal"
    2 -> "anilist"
    3 -> "kitsu"
    4 -> "shikimori"
    5 -> "bangumi"
    6 -> "komga"
    7 -> "mangaupdates"
    8 -> "kavita"
    9 -> "suwayomi"
    else -> "mihon-tracker-$syncId"
}

/** The external id scheme of a tracker (ADR 0006); null for trackers without a known one. */
internal fun trackerScheme(syncId: Int): String? = trackerService(syncId).takeIf { it == "mal" || it == "anilist" || it == "mangaupdates" }

/** Mihon's status code of MyAnimeList (1) and AniList (2) as a [TrackStatus]; null for any other tracker or code. */
internal fun trackerStatus(syncId: Int, status: Int): TrackStatus? = when (syncId) {
    1 -> when (status) {
        1 -> TrackStatus.CURRENT
        2 -> TrackStatus.COMPLETED
        3 -> TrackStatus.PAUSED
        4 -> TrackStatus.DROPPED
        6 -> TrackStatus.PLANNED
        7 -> TrackStatus.REPEATING
        else -> null
    }

    2 -> when (status) {
        1 -> TrackStatus.CURRENT
        2 -> TrackStatus.COMPLETED
        3 -> TrackStatus.PAUSED
        4 -> TrackStatus.DROPPED
        5 -> TrackStatus.PLANNED
        6 -> TrackStatus.REPEATING
        else -> null
    }

    else -> null
}

/** A Mihon score on Tyba's 1..100 scale; null for no score, NaN or infinity. */
internal fun trackerScore(syncId: Int, score: Float): Int? {
    if (!score.isFinite() || score <= 0f) return null
    // why: MyAnimeList and most trackers score 0-10, AniList (and any value over 10) is already on 100 points
    val points = if (syncId == 2 || score > 10f) score else score * 10f
    return points.roundToInt().coerceIn(1, 100)
}

/** The ISO date of a Mihon timestamp in [zone]; null for 0 or less. */
internal fun trackerDate(millis: Long, zone: TimeZone): String? = if (millis <= 0) null else localDateOf(millis, zone).toString()
