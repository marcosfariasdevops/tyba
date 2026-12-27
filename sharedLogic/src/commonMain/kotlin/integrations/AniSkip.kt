package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.AniListClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ExternalRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.floor

private val json = Json { ignoreUnknownKeys = true }

@Serializable private class AsInterval(val startTime: Double, val endTime: Double)

@Serializable private class AsResult(val interval: AsInterval, val skipType: String)

@Serializable private class AsResponse(val found: Boolean = false, val results: List<AsResult> = emptyList())

private val ANISKIP_TYPES: List<String> = listOf("op", "ed", "mixed-op", "mixed-ed", "recap")
private val MAL_URL: Regex = Regex("""^https?://(?:www\.)?myanimelist\.net/anime/(\d+)""")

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

/** AniSkip's opening, ending and recap of an episode whose work has a MyAnimeList id. Sends that id and the episode number (ADR 0005). */
public class AniSkip(private val prefs: PrefStore, private val http: HttpClient, private val tracking: TrackingRepository, private val mediaLinks: MediaLinkDao) : SegmentProvider {
    override suspend fun segments(item: PlayItem): List<Segment> {
        if (!prefs.pref(IntegrationSwitch.ANISKIP.pref).first()) return emptyList()
        val entry = item.entry ?: return emptyList()
        if (item.type != ContentType.VIDEO) return emptyList()
        val episode = entry.number?.takeIf { it >= 1 && it == floor(it) }?.toLong() ?: return emptyList()
        val mal = malIdFor(item.source, entry.seriesId) ?: return emptyList()
        val server = prefs.pref(IntegrationServer.ANISKIP.pref).first()
        // why: AniSkip answers 404 for an episode it has no times for
        return askService {
            val body = http.get("$server/v2/skip-times/$mal/$episode") {
                ANISKIP_TYPES.forEach { parameter("types", it) }
                parameter("episodeLength", item.durationSeconds ?: 0)
            }.bodyAsText()
            parseAniSkip(body)
        }.orEmpty()
    }

    /**
     * The MyAnimeList id of a work, or null. Tried in order: its MyAnimeList tracker link, a media link member holding it (a reference
     * `mal:<id>` or a myanimelist.net URL), then its AniList tracker link asked for `idMal` (a request, so last; the id is not stored, ADR 0005).
     */
    private suspend fun malIdFor(source: String, seriesId: String): String? {
        val links = tracking.links(source, seriesId).first()
        links[TrackerService.MAL]?.let { return it }
        mediaLinkMalId(source, seriesId)?.let { return it }
        val anilist = links[TrackerService.ANILIST] ?: return null
        // why: user-triggered (a video playing); AniList being down or refusing only means no AniSkip lookup
        return runCatchingExceptions { AniListClient(http).malId(anilist) }.getOrNull()
    }

    private suspend fun mediaLinkMalId(source: String, seriesId: String): String? = mediaLinks.membersFor(source, seriesId).map { it.linkId }.distinct().firstNotNullOfOrNull { id ->
        mediaLinks.members(id).firstNotNullOfOrNull { m ->
            if (m.key.isReference) {
                ExternalRef.parse(m.refId)?.takeIf { it.scheme == "mal" }?.id
            } else {
                m.url?.let { MAL_URL.find(it)?.groupValues?.get(1) }
            }
        }
    }
}
