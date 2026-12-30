package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.maxMemoryBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.hostAllowed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.linkDomain
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import kotlinx.datetime.TimeZone
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Transient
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
import okio.GzipSink
import okio.GzipSource
import okio.IOException
import okio.buffer
import okio.use
import kotlin.math.roundToInt

// why: the unpacked bytes are held whole next to the decoded tree, so the cap follows the heap
internal val MIHON_MAX_BYTES: Int = minOf(64L * 1024 * 1024, maxMemoryBytes() / 8).toInt()

/**
 * Mihon's `Backup` message, with the anime that Aniyomi and Anikku add to it: only the fields the import needs. An anime, its episodes and its
 * trackers have the field numbers of a manga's, so they are read as those.
 * An export writes the same messages; a field that Mihon cannot read a message without is written also when it is empty.
 * The numbers are those of Aniyomi's format (Apache-2.0), https://github.com/aniyomiorg/aniyomi
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MBackup(
    @ProtoNumber(1) val manga: List<MManga> = emptyList(),
    @ProtoNumber(2) val categories: List<MCategory> = emptyList(),
    @ProtoNumber(100) val brokenSources: List<MSource> = emptyList(),
    @ProtoNumber(101) val sources: List<MSource> = emptyList(),
    @ProtoNumber(106) val repos: List<MRepo> = emptyList(),
    @ProtoNumber(501) private val newAnime: List<MManga> = emptyList(),
    @ProtoNumber(502) private val newAnimeCategories: List<MCategory> = emptyList(),
    @ProtoNumber(503) private val newAnimeSources: List<MSource> = emptyList(),
    // why: where Anikku has them, and Aniyomi had them before it took Mihon's layout
    @ProtoNumber(3) private val oldAnime: List<MManga> = emptyList(),
    @ProtoNumber(4) private val oldAnimeCategories: List<MCategory> = emptyList(),
    @ProtoNumber(103) private val oldAnimeSources: List<MSource> = emptyList(),
) {
    val anime: List<MManga> get() = newAnime + oldAnime
    val animeCategories: List<MCategory> get() = newAnimeCategories + oldAnimeCategories
    val animeSources: List<MSource> get() = newAnimeSources + oldAnimeSources
    val hasAnime: Boolean get() = newAnime.isNotEmpty() || oldAnime.isNotEmpty()

    /** The repositories of the anime extensions, from [MAnimeRepos]. */
    @Transient
    var animeRepos: List<MRepo> = emptyList()
}

/** Where the layouts of Aniyomi and Anikku have the repositories that Mihon's does not. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MAnimeRepos(
    @ProtoNumber(505) val anime: List<MRepo> = emptyList(),
    @ProtoNumber(107) val oldAnime: List<MRepo> = emptyList(),
    @ProtoNumber(108) val oldManga: List<MRepo> = emptyList(),
)

/** Mihon's `BackupManga` message. [categories] holds the `order` of each category the manga is in. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MManga(
    @EncodeDefault @ProtoNumber(1) val source: Long = 0,
    @EncodeDefault @ProtoNumber(2) val url: String = "",
    @ProtoNumber(3) val title: String = "",
    @ProtoNumber(9) val thumbnailUrl: String? = null,
    @ProtoNumber(13) val dateAdded: Long = 0,
    @ProtoNumber(16) val chapters: List<MChapter> = emptyList(),
    @ProtoNumber(17) val categories: List<Long> = emptyList(),
    @ProtoNumber(18) val tracking: List<MTracking> = emptyList(),
    // why: Mihon leaves the field out when it is true
    @ProtoNumber(100) val favorite: Boolean = true,
)

/** Mihon's `BackupChapter` message. [lastPageRead] is 0-based, and for an episode its position in milliseconds; a negative [chapterNumber] means unknown. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MChapter(
    @EncodeDefault @ProtoNumber(1) val url: String = "",
    @EncodeDefault @ProtoNumber(2) val name: String = "",
    @ProtoNumber(4) val read: Boolean = false,
    @ProtoNumber(6) val lastPageRead: Long = 0,
    @ProtoNumber(9) val chapterNumber: Float = 0f,
)

/** Mihon's `BackupCategory` message. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MCategory(
    @EncodeDefault @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val order: Long = 0,
)

/** Mihon's `BackupTracking` message. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MTracking(
    @EncodeDefault @ProtoNumber(1) val syncId: Int = 0,
    @EncodeDefault @ProtoNumber(2) val libraryId: Long = 0,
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
    @EncodeDefault @ProtoNumber(2) val sourceId: Long = 0,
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
        ProtoBuf.decodeFromByteArray(MBackup.serializer(), raw).also { if (it.hasAnime) it.animeRepos = animeReposOf(raw) }
    } catch (e: SerializationException) {
        throw BackupRejected("Not a Mihon backup", e)
    } catch (e: IllegalArgumentException) {
        throw BackupRejected("Not a Mihon backup", e)
    }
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

private const val UNKNOWN_TRACKER = "mihon-tracker-"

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
    101 -> "simkl"
    102 -> "jellyfin"
    else -> "$UNKNOWN_TRACKER$syncId"
}

private val knownTrackers = ((1..9) + listOf(101, 102)).associateBy(::trackerService)

/** Mihon's id of the tracker [service], as [trackerService] names it; null for one it does not have. */
internal fun trackerSyncId(service: String): Int? = knownTrackers[service] ?: service.takeIf { it.startsWith(UNKNOWN_TRACKER) }?.removePrefix(UNKNOWN_TRACKER)?.toIntOrNull()

/** The page of the comic [remoteId] on the tracker, empty without an id and for a tracker whose addresses do not follow from it. */
internal fun trackerPage(syncId: Int, remoteId: String): String = if (remoteId.isEmpty()) {
    ""
} else {
    when (syncId) {
        1 -> "https://myanimelist.net/manga/$remoteId"
        2 -> "https://anilist.co/manga/$remoteId"
        else -> ""
    }
}

/** The external id scheme of a tracker (ADR 0006); null for trackers without a known one. */
internal fun trackerScheme(syncId: Int): String? = trackerService(syncId).takeIf { it == "mal" || it == "anilist" || it == "mangaupdates" }

/** Mihon's status code of MyAnimeList (1) and AniList (2), or Aniyomi's for an anime there, as a [TrackStatus]; null for any other tracker or code. */
internal fun trackerStatus(syncId: Int, status: Int): TrackStatus? = when (syncId) {
    1 -> when (status) {
        1, 11 -> TrackStatus.CURRENT
        2 -> TrackStatus.COMPLETED
        3 -> TrackStatus.PAUSED
        4 -> TrackStatus.DROPPED
        6, 16 -> TrackStatus.PLANNED
        7, 17 -> TrackStatus.REPEATING
        else -> null
    }

    2 -> when (status) {
        1, 11 -> TrackStatus.CURRENT
        2 -> TrackStatus.COMPLETED
        3 -> TrackStatus.PAUSED
        4 -> TrackStatus.DROPPED
        5, 15 -> TrackStatus.PLANNED
        6, 16 -> TrackStatus.REPEATING
        else -> null
    }

    else -> null
}

/** Mihon's code of [status] for a comic on MyAnimeList (1), AniList (2) and MangaUpdates (7), the other way round from [trackerStatus]; null for any other tracker. */
internal fun trackerCode(syncId: Int, status: TrackStatus): Int? = when (syncId) {
    1 -> when (status) {
        TrackStatus.CURRENT -> 1
        TrackStatus.COMPLETED -> 2
        TrackStatus.PAUSED -> 3
        TrackStatus.DROPPED -> 4
        TrackStatus.PLANNED -> 6
        TrackStatus.REPEATING -> 7
    }

    2 -> when (status) {
        TrackStatus.CURRENT -> 1
        TrackStatus.COMPLETED -> 2
        TrackStatus.PAUSED -> 3
        TrackStatus.DROPPED -> 4
        TrackStatus.PLANNED -> 5
        TrackStatus.REPEATING -> 6
    }

    7 -> when (status) {
        TrackStatus.CURRENT, TrackStatus.REPEATING -> 0
        TrackStatus.PLANNED -> 1
        TrackStatus.COMPLETED -> 2
        TrackStatus.DROPPED -> 3
        TrackStatus.PAUSED -> 4
    }

    else -> null
}

/** [points], a score on Tyba's 1..100 scale, as Mihon keeps it for the tracker, the other way round from [trackerScore]. */
internal fun trackerPoints(syncId: Int, points: Int): Float = if (syncId == 2) points.toFloat() else points / 10f

/** A Mihon score on Tyba's 1..100 scale; null for no score, NaN or infinity. */
internal fun trackerScore(syncId: Int, score: Float): Int? {
    if (!score.isFinite() || score <= 0f) return null
    // why: MyAnimeList and most trackers score 0-10, AniList (and any value over 10) is already on 100 points
    val points = if (syncId == 2 || score > 10f) score else score * 10f
    return points.roundToInt().coerceIn(1, 100)
}

/** The ISO date of a Mihon timestamp in [zone]; null for 0 or less. */
internal fun trackerDate(millis: Long, zone: TimeZone): String? = if (millis <= 0) null else localDateOf(millis, zone).toString()
