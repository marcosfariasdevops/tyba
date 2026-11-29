package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExternalRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.AniListClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerLinks
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

@Serializable private class AsInterval(val startTime: Double, val endTime: Double)

@Serializable private class AsResult(val interval: AsInterval, val skipType: String)

@Serializable private class AsResponse(val found: Boolean = false, val results: List<AsResult> = emptyList())

private val TYPES = listOf("op", "ed", "mixed-op", "mixed-ed", "recap")
private val MAL_URL = Regex("""^https?://(?:www\.)?myanimelist\.net/anime/(\d+)""")

/** The segments in an AniSkip response: opening and mixed opening are INTRO, ending and mixed ending OUTRO, recap RECAP. Other types and empty intervals are dropped. */
internal fun parseAniSkip(body: String): List<Segment> {
    val r = json.decodeFromString<AsResponse>(body)
    if (!r.found) return emptyList()
    return r.results.mapNotNull { s ->
        val category = when (s.skipType) {
            "op", "mixed-op" -> SegmentCategory.INTRO
            "ed", "mixed-ed" -> SegmentCategory.OUTRO
            "recap" -> SegmentCategory.RECAP
            else -> return@mapNotNull null
        }
        if (s.interval.endTime <= s.interval.startTime) null else Segment(s.interval.startTime, s.interval.endTime, category)
    }
}

/**
 * The MyAnimeList id of a work, or null. Tried in order: its MyAnimeList tracker link, a media link member holding it (a reference
 * `mal:<id>` or a myanimelist.net URL), then its AniList tracker link asked for `idMal` (a request, so last; the id is not stored, ADR 0118).
 */
internal suspend fun Library.malIdFor(source: String, seriesId: String): String? {
    val links = trackerLinks(source, seriesId).first()
    links[TrackerService.MAL]?.let { return it }
    mediaLinkMalId(source, seriesId)?.let { return it }
    val anilist = links[TrackerService.ANILIST] ?: return null
    return try {
        AniListClient(http).malId(anilist)
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: Exception) {
        // why: AniList being down or refusing only means no AniSkip lookup
        null
    }
}

private suspend fun Library.mediaLinkMalId(source: String, seriesId: String): String? {
    val dao = db.mediaLinks()
    return dao.membersFor(source, seriesId).map { it.linkId }.distinct().firstNotNullOfOrNull { id ->
        dao.members(id).firstNotNullOfOrNull { m ->
            if (m.key.isReference) {
                ExternalRef.parse(m.refId)?.takeIf { it.scheme == "mal" }?.id
            } else {
                m.url?.let { MAL_URL.find(it)?.groupValues?.get(1) }
            }
        }
    }
}

/** AniSkip opening, ending and recap segments for [item] when the integration is on and the episode's work has a MyAnimeList id; empty otherwise and on any failure. Sends the MAL id and episode number. */
public suspend fun Library.aniSkipSegments(item: PlayItem): List<Segment> {
    if (!pref(IntegrationSwitch.ANISKIP.pref).first()) return emptyList()
    val entry = item.entry ?: return emptyList()
    if (item.type != ContentType.VIDEO) return emptyList()
    val episode = entry.number?.takeIf { it >= 1 && it == kotlin.math.floor(it) }?.toLong() ?: return emptyList()
    val mal = malIdFor(item.source, entry.seriesId) ?: return emptyList()
    val server = integrationServer(IntegrationServer.ANISKIP).first()
    return try {
        withTimeoutOrNull(10_000) {
            val body = http.get("$server/v2/skip-times/$mal/$episode") {
                TYPES.forEach { parameter("types", it) }
                parameter("episodeLength", item.durationSeconds ?: 0)
            }.bodyAsText()
            parseAniSkip(body)
        } ?: emptyList()
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: Exception) {
        // why: AniSkip answers 404 for an episode it has no times for
        emptyList()
    }
}
