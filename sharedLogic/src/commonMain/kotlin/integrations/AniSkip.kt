package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

@Serializable private class AsInterval(val startTime: Double, val endTime: Double)

@Serializable private class AsResult(val interval: AsInterval, val skipType: String)

@Serializable private class AsResponse(val found: Boolean = false, val results: List<AsResult> = emptyList())

internal val ANISKIP_TYPES: List<String> = listOf("op", "ed", "mixed-op", "mixed-ed", "recap")
internal val MAL_URL: Regex = Regex("""^https?://(?:www\.)?myanimelist\.net/anime/(\d+)""")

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
