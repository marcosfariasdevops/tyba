package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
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
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.math.roundToInt

/** AniList's GraphQL API (ADR 0005): the signed-in name, title search, writing one list entry and reading the user's lists for an import. [http] is the app's client. */
internal class AniListClient(private val http: HttpClient, private val endpoint: String = "https://graphql.anilist.co") {
    /** The name of the user [token] belongs to. */
    suspend fun viewerName(token: String): String {
        val data = call(token, "query { Viewer { name } }", JsonObject(emptyMap()))
        return data.getValue("Viewer").jsonObject.getValue("name").jsonPrimitive.content
    }

    /** Up to 10 titles matching [query], anime or (for [comic]) manga. [token] is optional for a search. */
    suspend fun search(query: String, comic: Boolean, token: String?): List<TrackerMatch> {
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
    suspend fun malId(anilistId: String): String? {
        val id = anilistId.toIntOrNull() ?: return null
        val data = call(null, MAL_ID, buildJsonObject { put("id", id) })
        return (data["Media"] as? JsonObject).intText("idMal")
    }

    /** Writes [entry] to the list entry of media [mediaId] (a number as text), creating it when absent. */
    suspend fun save(token: String, mediaId: String, entry: TrackerEntry) {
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

    /**
     * The lists of the user [token] belongs to, anime or (for [comic]) manga, each entry once; [onRead] gets how many so far.
     */
    suspend fun list(token: String, comic: Boolean, onRead: (Int) -> Unit): List<TrackerListed> {
        // why: AniList does not take the user from the token, and a name can change after the sign-in
        val user = call(token, "query { Viewer { id } }", JsonObject(emptyMap())).getValue("Viewer").jsonObject.getValue("id")
        val found = LinkedHashMap<String, TrackerListed>()
        var chunk = 1
        while (true) {
            val vars = buildJsonObject {
                put("user", user)
                put("type", if (comic) "MANGA" else "ANIME")
                put("chunk", chunk++)
            }
            val part = call(token, LIST, vars)["MediaListCollection"] as? JsonObject
            val before = found.size
            // why: an entry can be on lists of the user's own too, and one hidden from the lists of its status is only there
            for (list in part?.get("lists") as? JsonArray ?: JsonArray(emptyList())) {
                for (e in list.jsonObject["entries"] as? JsonArray ?: JsonArray(emptyList())) e.jsonObject.let { val _ = found.getOrPut(it.getValue("mediaId").jsonPrimitive.content) { listed(it, comic) } }
            }
            onRead(found.size)
            val more = (part?.get("hasNextChunk") as? JsonPrimitive)?.booleanOrNull == true
            // why: a part with nothing new would never end
            if (!more || found.size == before) return found.values.toList()
        }
    }

    private fun listed(e: JsonObject, comic: Boolean): TrackerListed {
        val id = e.getValue("mediaId").jsonPrimitive.content
        val media = e["media"] as? JsonObject
        val title = media?.get("title") as? JsonObject
        val score = (e["score"] as? JsonPrimitive)?.doubleOrNull?.roundToInt()
        return TrackerListed(
            ids = listOfNotNull(TrackerService.ANILIST.scheme to id, media.intText("idMal")?.let { TrackerService.MAL.scheme to it }).toMap(),
            title = title.text("english") ?: title.text("romaji") ?: id,
            page = "https://anilist.co/${if (comic) "manga" else "anime"}/$id",
            total = media?.get(if (comic) "chapters" else "episodes")?.intValue()?.takeIf { it > 0 },
            notes = e.text("notes").orEmpty(),
            entry = TrackerEntry(
                status = trackStatus(e.text("status")),
                score = score?.takeIf { it in 1..BEST_SCORE },
                progress = e["progress"]?.intValue()?.coerceAtLeast(0) ?: 0,
                repeats = e["repeat"]?.intValue()?.coerceAtLeast(0) ?: 0,
                startedOn = day(e["startedAt"]),
                finishedOn = day(e["completedAt"]),
            ),
        )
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
            // why: AniList can refuse a token with a status of 400, and only the reply says that it is the token
            val reply = runCatchingExceptions { Json.parseToJsonElement(e.response.bodyAsText()).jsonObject }.getOrNull()
            if (reply?.errors().orEmpty().any { it.isAuth() }) throw TrackerAuthException("AniList refused the token", e)
            throw TrackerApiException(e.message.orEmpty(), e.response.status.value, e)
        }
        val root = Json.parseToJsonElement(text).jsonObject
        if (!(root["errors"] as? JsonArray).isNullOrEmpty()) {
            val errors = root.errors()
            val message = errors.firstOrNull().text("message") ?: "AniList error"
            if (errors.any { it.isAuth() }) throw TrackerAuthException(message)
            throw TrackerApiException(message, errors.firstOrNull()?.get("status")?.intValue())
        }
        return root["data"] as? JsonObject ?: JsonObject(emptyMap())
    }

    private companion object {
        const val BEST_SCORE = 100
        const val LIST =
            "query (\$user: Int, \$type: MediaType, \$chunk: Int) { MediaListCollection(userId: \$user, type: \$type, chunk: \$chunk, perChunk: 500) " +
                "{ hasNextChunk lists { entries { mediaId status score(format: POINT_100) progress repeat notes " +
                "startedAt { year month day } completedAt { year month day } media { idMal title { romaji english } episodes chapters } } } } }"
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

private fun JsonObject.errors(): List<JsonObject> = (this["errors"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

private fun JsonObject.isAuth(): Boolean = this["status"]?.intValue() == HttpStatusCode.Unauthorized.value || text("message").equals("Invalid token", ignoreCase = true)

/** The day a FuzzyDate names; null when it leaves out a part. */
private fun day(date: JsonElement?): String? {
    val (year, month, day) = listOf("year", "month", "day").map { ((date as? JsonObject)?.get(it))?.intValue() ?: return null }
    return runCatching { LocalDate(year, month, day) }.getOrNull()?.toString()
}

private fun fuzzy(iso: String): JsonObject? {
    val p = iso.split('-').map { it.toIntOrNull() }
    if (p.size != 3 || p.any { it == null }) return null
    return buildJsonObject {
        put("year", p[0])
        put("month", p[1])
        put("day", p[2])
    }
}

// why: a status this version does not know still leaves the title on the list
private fun trackStatus(status: String?): TrackStatus = TrackStatus.entries.firstOrNull { aniListStatus(it) == status } ?: TrackStatus.PLANNED

internal fun aniListStatus(s: TrackStatus): String = when (s) {
    TrackStatus.CURRENT -> "CURRENT"
    TrackStatus.PLANNED -> "PLANNING"
    TrackStatus.COMPLETED -> "COMPLETED"
    TrackStatus.PAUSED -> "PAUSED"
    TrackStatus.DROPPED -> "DROPPED"
    TrackStatus.REPEATING -> "REPEATING"
}
