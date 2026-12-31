package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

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

/** The segment categories SponsorBlock knows: every category but RECAP, which only AniSkip fills (ADR 0005). */
public val SponsorBlockCategories: List<SegmentCategory> = SegmentCategory.entries - SegmentCategory.RECAP

/** SponsorBlock's segments of a YouTube video. Sends only a prefix of the video id's hash (ADR 0005). */
public class SponsorBlock(private val prefs: PrefStore, private val http: HttpClient) : SegmentProvider {
    override suspend fun segments(item: PlayItem): List<Segment> {
        if (!prefs.pref(IntegrationSwitch.SPONSORBLOCK.pref).first()) return emptyList()
        val id = youtubeVideoId(item.url) ?: return emptyList()
        val server = prefs.pref(IntegrationServer.SPONSORBLOCK.pref).first()
        // why: SponsorBlock answers 404 when no video under the prefix has segments
        return askService {
            val body = http.get("$server/api/skipSegments/${hashPrefix(id)}") {
                // why: SponsorBlock has no recap category
                parameter("categories", SponsorBlockCategories.joinToString(",", "[", "]") { "\"${it.name.lowercase()}\"" })
            }.bodyAsText()
            parseSponsorBlock(body, id)
        }.orEmpty()
    }
}
