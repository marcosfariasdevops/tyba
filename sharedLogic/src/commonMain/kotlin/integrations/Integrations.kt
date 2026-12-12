package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sha256
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.stringPref
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToLong

/** A server URL setting: stored only when the user changed it. */
public enum class IntegrationServer(public val key: String, public val default: String) {
    SPONSORBLOCK("integrations.sponsorblock.server", "https://sponsor.ajay.app"),
    DEARROW("integrations.dearrow.server", "https://sponsor.ajay.app"),
    DEARROW_THUMBNAILS("integrations.dearrow.thumbnails_server", "https://dearrow-thumb.ajay.app"),
    RYD("integrations.ryd.server", "https://returnyoutubedislikeapi.com"),
    ANISKIP("integrations.aniskip.server", "https://api.aniskip.com"),
}

/** An on/off setting with its default. */
public enum class IntegrationSwitch(public val key: String, public val default: Boolean) {
    SPONSORBLOCK("integrations.sponsorblock.enabled", false),
    DEARROW("integrations.dearrow.enabled", false),
    DEARROW_TITLES("integrations.dearrow.titles", true),
    DEARROW_THUMBNAILS("integrations.dearrow.thumbnails", true),
    DEARROW_RANDOM_FRAME("integrations.dearrow.random_frame", false),
    RYD("integrations.ryd.enabled", false),
    ANISKIP("integrations.aniskip.enabled", false),
}

public val IntegrationSwitch.pref: Pref<Boolean> get() = boolPref(key, PrefScope.SYNCED, default)
public val IntegrationServer.pref: Pref<String> get() = stringPref(key, PrefScope.SYNCED, default)

public fun Library.integrationServer(s: IntegrationServer): Flow<String> = pref(s.pref)

/** An http(s) URL without its trailing slash, or null when [raw] is not one. */
public fun normalizeServer(raw: String): String? {
    val t = raw.trim().trimEnd('/')
    val u = runCatching { Url(t) }.getOrNull() ?: return null
    return t.takeIf { (u.protocol.name == "https" || u.protocol.name == "http") && u.host.isNotEmpty() && "://" in t }
}

/** Saves [raw] when it is a valid server URL (blank resets to the default); returns false and saves nothing otherwise. */
public suspend fun Library.setIntegrationServer(s: IntegrationServer, raw: String): Boolean {
    if (raw.isBlank()) {
        set(s.pref, s.default)
        return true
    }
    val url = normalizeServer(raw) ?: return false
    set(s.pref, url)
    return true
}

private val YOUTUBE_ID = Regex("^[A-Za-z0-9_-]{11}$")
private val YOUTUBE_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtube-nocookie.com", "www.youtube-nocookie.com")

/** The video id when [url] is a YouTube watch, shorts, live, embed or youtu.be URL. */
public fun youtubeVideoId(url: String): String? {
    val u = runCatching { Url(url) }.getOrNull() ?: return null
    val host = u.host.lowercase()
    val segs = u.segments
    val id = when {
        host == "youtu.be" -> segs.firstOrNull()
        host in YOUTUBE_HOSTS && segs.firstOrNull() == "watch" -> u.parameters["v"]
        host in YOUTUBE_HOSTS && segs.size >= 2 && segs[0] in setOf("shorts", "live", "embed", "v") -> segs[1]
        else -> null
    }
    return id?.takeIf { YOUTUBE_ID.matches(it) }
}

internal fun hashPrefix(videoId: String): String = sha256(videoId.encodeToByteArray()).take(2).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

private val json = Json { ignoreUnknownKeys = true }

@Serializable private class SbVideo(val videoID: String, val segments: List<SbSegment> = emptyList())

@Serializable private class SbSegment(val category: String, val segment: List<Double>, val actionType: String = "skip")

/** Skip segments for [videoId] out of a hash-prefix response, which also holds other videos. */
internal fun parseSponsorBlock(body: String, videoId: String): List<Segment> {
    val byName = SegmentCategory.entries.associateBy { it.name.lowercase() }
    return json.decodeFromString<List<SbVideo>>(body).filter { it.videoID == videoId }.flatMap { v ->
        v.segments.mapNotNull { s ->
            val c = byName[s.category] ?: return@mapNotNull null
            if (s.actionType != "skip" || s.segment.size != 2) null else Segment(s.segment[0], s.segment[1], c)
        }
    }
}

/** SponsorBlock segments for [item] when the integration is on and the item is a YouTube video; empty on any failure. */
public suspend fun Library.sponsorBlockSegments(item: PlayItem): List<Segment> {
    if (!pref(IntegrationSwitch.SPONSORBLOCK.pref).first()) return emptyList()
    val id = youtubeVideoId(item.url) ?: return emptyList()
    val server = integrationServer(IntegrationServer.SPONSORBLOCK).first()
    return try {
        withTimeoutOrNull(10_000) {
            val body = http.get("$server/api/skipSegments/${hashPrefix(id)}") {
                // why: SponsorBlock has no recap category
                parameter("categories", SponsorBlockCategories.joinToString(",", "[", "]") { "\"${it.name.lowercase()}\"" })
            }.bodyAsText()
            parseSponsorBlock(body, id)
        } ?: emptyList()
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: Exception) {
        // why: SponsorBlock answers 404 when no video under the prefix has segments
        emptyList()
    }
}

/** What DeArrow replaces; a null field keeps the original. */
public data class Branding(val title: String?, val thumbnail: String?)

/** The DeArrow settings that decide a lookup, or null when DeArrow is off. */
public data class DeArrowConfig(val server: String, val thumbnailServer: String, val titles: Boolean, val thumbnails: Boolean, val randomFrame: Boolean = false)

public fun Library.deArrowConfig(): Flow<DeArrowConfig?> = combine(
    pref(IntegrationSwitch.DEARROW.pref),
    pref(IntegrationSwitch.DEARROW_TITLES.pref),
    pref(IntegrationSwitch.DEARROW_THUMBNAILS.pref),
    integrationServer(IntegrationServer.DEARROW),
    integrationServer(IntegrationServer.DEARROW_THUMBNAILS),
) { on, titles, thumbs, server, thumbServer ->
    if (on && (titles || thumbs)) DeArrowConfig(server, thumbServer, titles, thumbs) else null
}.combine(pref(IntegrationSwitch.DEARROW_RANDOM_FRAME.pref)) { c, random -> c?.copy(randomFrame = random) }

@Serializable private class DaTitle(val title: String, val original: Boolean = false, val votes: Int = 0, val locked: Boolean = false)

@Serializable private class DaThumb(val timestamp: Double? = null, val original: Boolean = false, val votes: Int = 0, val locked: Boolean = false)

@Serializable private class DaVideo(
    val titles: List<DaTitle> = emptyList(),
    val thumbnails: List<DaThumb> = emptyList(),
    val randomTime: Double? = null,
    val videoDuration: Double? = null,
)

// why: DeArrow marks words that must keep their case with a leading '>'
private val KEEP_CASE = Regex("(^|\\s)>(\\S)")

/** [t] seconds with a decimal point and at most 3 decimals, as the thumbnail server needs ("10.0", "12.5"; "10" answers 400). */
internal fun deArrowTime(t: Double): String {
    val ms = (t * 1000).roundToLong()
    val frac = (ms % 1000).toString().padStart(3, '0').trimEnd('0').ifEmpty { "0" }
    return "${ms / 1000}.$frac"
}

internal fun deArrowThumbnailUrl(server: String, videoId: String, time: Double) = "$server/api/v1/getThumbnail?videoID=$videoId&time=${deArrowTime(time)}&generateNow=true"

/** The branding for [videoId] out of a hash-prefix response. Only the top submission counts, and only when locked or not voted down. */
internal fun parseBranding(body: String, videoId: String, config: DeArrowConfig, durationSeconds: Long? = null): Branding {
    val v = json.decodeFromString<Map<String, DaVideo>>(body)[videoId] ?: return Branding(null, null)
    val t = v.titles.firstOrNull { it.locked || it.votes >= 0 }
    val title = t?.takeIf { config.titles && !it.original }?.title?.replace(KEEP_CASE, "$1$2")?.trim()?.ifEmpty { null }
    val th = v.thumbnails.firstOrNull { it.locked || it.votes >= 0 }
    val thumb = if (th != null) {
        th.takeIf { config.thumbnails && !it.original }?.timestamp?.let { deArrowThumbnailUrl(config.thumbnailServer, videoId, it) }
    } else if (config.thumbnails && config.randomFrame) {
        val duration = v.videoDuration?.takeIf { it > 0 } ?: durationSeconds?.takeIf { it > 0 }?.toDouble()
        val random = v.randomTime
        if (duration != null && random != null) deArrowThumbnailUrl(config.thumbnailServer, videoId, random * duration) else null
    } else {
        null
    }
    return Branding(title, thumb)
}

/** DeArrow lookups, one request per video and config, at most 4 at a time. Failures count as "no branding". */
public class BrandingCache(private val library: Library) {
    private val lock = Mutex()
    private val entries = LinkedHashMap<Pair<DeArrowConfig, String>, Deferred<Branding>>()
    private val permits = Semaphore(4)

    public suspend fun get(config: DeArrowConfig, item: PlayItem): Branding? {
        val id = youtubeVideoId(item.url) ?: return null
        val key = config to id
        // why: the lookup runs in the library's scope, so a list row scrolled away does not cancel it for the rows sharing it
        val d = lock.withLock {
            entries.getOrPut(key) {
                // shortcut: drops the oldest half when full instead of a real LRU
                if (entries.size >= 4000) entries.keys.take(2000).forEach(entries::remove)
                library.scope.async { fetch(config, id, item.durationSeconds) }
            }
        }
        return d.await().takeIf { it.title != null || it.thumbnail != null }
    }

    private suspend fun fetch(config: DeArrowConfig, id: String, durationSeconds: Long?): Branding = try {
        permits.withPermit {
            withTimeoutOrNull(10_000) {
                parseBranding(library.http.get("${config.server}/api/branding/${hashPrefix(id)}").bodyAsText(), id, config, durationSeconds)
            }
        } ?: Branding(null, null)
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: Exception) {
        Branding(null, null)
    }
}

/** Return YouTube Dislike counts; null fields are counts the server did not give. */
public data class Votes(val likes: Long?, val dislikes: Long?)

@Serializable private class RydVotes(val likes: Long? = null, val dislikes: Long? = null)

/** The counts in a `/votes` response, or null when it has neither. */
internal fun parseVotes(body: String): Votes? = json.decodeFromString<RydVotes>(body).let { if (it.likes == null && it.dislikes == null) null else Votes(it.likes, it.dislikes) }

/** RYD votes for [item] when the integration is on and the item is a YouTube video; null otherwise and on any failure. Sends the full video id (ADR 0005). */
public suspend fun Library.dislikeVotes(item: PlayItem): Votes? {
    if (!pref(IntegrationSwitch.RYD.pref).first()) return null
    val id = youtubeVideoId(item.url) ?: return null
    val server = integrationServer(IntegrationServer.RYD).first()
    return try {
        withTimeoutOrNull(10_000) {
            parseVotes(http.get("$server/votes") { parameter("videoId", id) }.bodyAsText())
        }
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: Exception) {
        // why: RYD answers 404 for unknown ids and 400 for invalid ones
        null
    }
}

/** The segment categories SponsorBlock knows: every category but RECAP, which only AniSkip fills (ADR 0005). */
public val SponsorBlockCategories: List<SegmentCategory> = SegmentCategory.entries - SegmentCategory.RECAP
