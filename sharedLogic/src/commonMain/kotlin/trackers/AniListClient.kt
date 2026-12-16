package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** AniList's GraphQL API (ADR 0005): the signed-in name, title search and writing one list entry. Never reads the user's list. [http] is the app's client. */
public class AniListClient(private val http: HttpClient, private val endpoint: String = "https://graphql.anilist.co") {
    /** The name of the user [token] belongs to. */
    public suspend fun viewerName(token: String): String {
        val data = call(token, "query { Viewer { name } }", JsonObject(emptyMap()))
        return data.getValue("Viewer").jsonObject.getValue("name").jsonPrimitive.content
    }

    /** Up to 10 titles matching [query], anime or (for [comic]) manga. [token] is optional for a search. */
    public suspend fun search(query: String, comic: Boolean, token: String?): List<TrackerMatch> {
        val vars = buildJsonObject {
            put("q", query)
            put("type", if (comic) "MANGA" else "ANIME")
        }
        val data = call(token, SEARCH, vars)
        val media = data["Page"]?.jsonObject?.get("media") as? JsonArray ?: return emptyList()
        return media.map { it.jsonObject }.map { m ->
            val title = m["title"] as? JsonObject
            val english = title.text("english")
            val romaji = title.text("romaji")
            val main = english ?: romaji ?: ""
            TrackerMatch(
                id = m.getValue("id").jsonPrimitive.content,
                title = main,
                alternative = listOfNotNull(romaji, english).firstOrNull { it != main },
                year = (m["startDate"] as? JsonObject)?.get("year")?.intValue(),
                format = m.text("format"),
                cover = (m["coverImage"] as? JsonObject).text("medium"),
                total = m["episodes"]?.intValue() ?: m["chapters"]?.intValue(),
            )
        }
    }

    /** The MyAnimeList id of AniList anime [anilistId], or null when AniList has none or [anilistId] is not a number. No token needed. */
    public suspend fun malId(anilistId: String): String? {
        val id = anilistId.toIntOrNull() ?: return null
        val data = call(null, MAL_ID, buildJsonObject { put("id", id) })
        return (data["Media"] as? JsonObject).intText("idMal")
    }

    /** Writes [entry] to the list entry of media [mediaId] (a number as text), creating it when absent. */
    public suspend fun save(token: String, mediaId: String, entry: TrackerEntry) {
        val id = mediaId.toIntOrNull() ?: throw IllegalArgumentException("AniList media id is not a number: $mediaId")
        val vars = buildJsonObject {
            put("mediaId", id)
            put("status", aniListStatus(entry.status))
            entry.score?.let { put("scoreRaw", it) }
            put("progress", entry.progress)
            put("repeat", entry.repeats)
            entry.startedOn?.let { fuzzy(it) }?.let { put("startedAt", it) }
            entry.finishedOn?.let { fuzzy(it) }?.let { put("completedAt", it) }
        }
        call(token, SAVE, vars)
    }

    private suspend fun call(token: String?, query: String, variables: JsonObject): JsonObject {
        val body = buildJsonObject {
            put("query", query)
            put("variables", variables)
        }
        val text = try {
            http.post(endpoint) {
                contentType(ContentType.Application.Json)
                token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                setBody(body.toString())
            }.bodyAsText()
        } catch (e: ResponseException) {
            if (e.response.status == HttpStatusCode.Unauthorized) throw TrackerAuthException("AniList refused the token", e)
            throw TrackerApiException(e.message.orEmpty(), e.response.status.value, e)
        }
        val root = Json.parseToJsonElement(text).jsonObject
        val errors = root["errors"] as? JsonArray
        if (!errors.isNullOrEmpty()) {
            val objects = errors.mapNotNull { it as? JsonObject }
            val message = objects.firstOrNull().text("message") ?: "AniList error"
            val unauthorized = objects.any { it["status"]?.intValue() == HttpStatusCode.Unauthorized.value || it.text("message").equals("Invalid token", ignoreCase = true) }
            if (unauthorized) throw TrackerAuthException(message)
            throw TrackerApiException(message, objects.firstOrNull()?.get("status")?.intValue())
        }
        return root["data"] as? JsonObject ?: JsonObject(emptyMap())
    }

    private companion object {
        const val MAL_ID = "query (\$id: Int) { Media(id: \$id, type: ANIME) { idMal } }"
        const val SEARCH =
            "query (\$q: String, \$type: MediaType) { Page(perPage: 10) { media(search: \$q, type: \$type) " +
                "{ id title { romaji english } coverImage { medium } format startDate { year } episodes chapters } } }"
        const val SAVE =
            "mutation (\$mediaId: Int, \$status: MediaListStatus, \$scoreRaw: Int, \$progress: Int, \$repeat: Int, " +
                "\$startedAt: FuzzyDateInput, \$completedAt: FuzzyDateInput) { SaveMediaListEntry(mediaId: \$mediaId, " +
                "status: \$status, scoreRaw: \$scoreRaw, progress: \$progress, repeat: \$repeat, startedAt: \$startedAt, " +
                "completedAt: \$completedAt) { id } }"
    }
}

private fun JsonObject?.text(key: String): String? = (this?.get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

private fun JsonObject?.intText(key: String): String? = this?.get(key)?.intValue()?.toString()

private fun JsonElement.intValue(): Int? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull

private fun fuzzy(iso: String): JsonObject? {
    val p = iso.split('-').map { it.toIntOrNull() }
    if (p.size != 3 || p.any { it == null }) return null
    return buildJsonObject {
        put("year", p[0])
        put("month", p[1])
        put("day", p[2])
    }
}

internal fun aniListStatus(s: TrackStatus): String = when (s) {
    TrackStatus.CURRENT -> "CURRENT"
    TrackStatus.PLANNED -> "PLANNING"
    TrackStatus.COMPLETED -> "COMPLETED"
    TrackStatus.PAUSED -> "PAUSED"
    TrackStatus.DROPPED -> "DROPPED"
    TrackStatus.REPEATING -> "REPEATING"
}
