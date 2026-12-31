package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.contentType
import io.ktor.http.formUrlEncode
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.math.roundToInt

/** A MyAnimeList login: [expiresAtMillis] is when [access] stops working. */
internal data class MalTokens(val access: String, val refresh: String, val expiresAtMillis: Long)

/** MyAnimeList's API v2 (ADR 0005): OAuth token calls, the signed-in name, title search, writing one list entry and reading the user's lists for an import. [http] is the app's client. */
internal class MalClient(
    private val http: HttpClient,
    private val clientId: String,
    private val api: String = "https://api.myanimelist.net/v2",
    private val auth: String = "https://myanimelist.net/v1/oauth2",
) {
    /** Trades the redirect's [code] and the PKCE [verifier] for tokens; [now] is epoch millis. */
    suspend fun exchange(code: String, verifier: String, redirect: String, now: Long): MalTokens = token(
        now,
        Parameters.build {
            append("client_id", clientId)
            append("grant_type", "authorization_code")
            append("code", code)
            append("code_verifier", verifier)
            append("redirect_uri", redirect)
        },
    )

    /** New tokens from a [refresh] token; [now] is epoch millis. */
    suspend fun refresh(refresh: String, now: Long): MalTokens = token(
        now,
        Parameters.build {
            append("client_id", clientId)
            append("grant_type", "refresh_token")
            append("refresh_token", refresh)
        },
    )

    /** The name of the user [token] belongs to. */
    suspend fun userName(token: String): String {
        val text = authed { http.get("$api/users/@me") { header(HttpHeaders.Authorization, "Bearer $token") }.bodyAsText() }
        return Json.parseToJsonElement(text).jsonObject.getValue("name").jsonPrimitive.content
    }

    /** Up to 10 titles matching [query] (empty below [TrackerService.minQuery], which MAL refuses), anime or (for [comic]) manga. Without a [token] the client id identifies the app. */
    suspend fun search(query: String, comic: Boolean, token: String?): List<TrackerMatch> {
        if (query.trim().length < TrackerService.MAL.minQuery) return emptyList()
        val text = authed {
            http.get("$api/${kind(comic)}") {
                parameter("q", query.trim())
                parameter("limit", 10)
                parameter("fields", "alternative_titles,start_date,num_episodes,num_chapters,media_type")
                if (token != null) header(HttpHeaders.Authorization, "Bearer $token") else header("X-MAL-CLIENT-ID", clientId)
            }.bodyAsText()
        }
        val data = Json.parseToJsonElement(text).jsonObject["data"] as? JsonArray ?: return emptyList()
        return data.map { it.jsonObject.getValue("node").jsonObject }.map { n ->
            val title = n.text("title") ?: ""
            val alt = n["alternative_titles"] as? JsonObject
            TrackerMatch(
                id = n.getValue("id").jsonPrimitive.content,
                title = title,
                alternative = alt.text("en")?.takeIf { it.isNotBlank() && it != title }
                    ?: (alt?.get("synonyms") as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                year = n.text("start_date")?.take(4)?.toIntOrNull(),
                format = n.text("media_type"),
                cover = (n["main_picture"] as? JsonObject).text("medium"),
                total = n["num_episodes"]?.intValue()?.takeIf { it > 0 } ?: n["num_chapters"]?.intValue()?.takeIf { it > 0 },
            )
        }
    }

    /** Writes [entry] to the list entry of title [id] (a number as text). */
    suspend fun save(token: String, id: String, comic: Boolean, entry: TrackerEntry) {
        val form = Parameters.build {
            append("status", malStatus(entry.status, comic))
            append(if (comic) "is_rereading" else "is_rewatching", (entry.status == TrackStatus.REPEATING).toString())
            entry.score?.let { append("score", (it / 10.0).roundToInt().toString()) }
            append(if (comic) "num_chapters_read" else "num_watched_episodes", entry.progress.toString())
            append(if (comic) "num_times_reread" else "num_times_rewatched", entry.repeats.toString())
            entry.startedOn?.let { append("start_date", it) }
            entry.finishedOn?.let { append("finish_date", it) }
        }
        authed {
            http.patch("$api/${kind(comic)}/$id/my_list_status") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.FormUrlEncoded)
                setBody(form.formUrlEncode())
            }.bodyAsText()
        }
    }

    /** The list of the user [token] belongs to, anime or (for [comic]) manga; [onRead] gets how many so far. */
    suspend fun list(token: String, comic: Boolean, onRead: (Int) -> Unit): List<TrackerListed> {
        val found = LinkedHashMap<String, TrackerListed>()
        var rows = 0
        while (true) {
            val text = authed {
                http.get("$api/users/@me/${kind(comic)}list") {
                    parameter("fields", if (comic) MANGA_FIELDS else ANIME_FIELDS)
                    parameter("limit", LIST_PAGE)
                    // why: counted here and not taken from the address of the next page, which would send the token wherever a reply says
                    parameter("offset", rows)
                    // why: without it MyAnimeList leaves adult works out of the user's own list
                    parameter("nsfw", true)
                    header(HttpHeaders.Authorization, "Bearer $token")
                }.bodyAsText()
            }
            val page = Json.parseToJsonElement(text).jsonObject
            val part = page["data"] as? JsonArray ?: JsonArray(emptyList())
            rows += part.size
            // why: a list that changes between two pages can give a title again
            for (row in part) row.jsonObject.let { val _ = found.getOrPut(it.getValue("node").jsonObject.getValue("id").jsonPrimitive.content) { listed(it.getValue("node").jsonObject, it["list_status"] as? JsonObject, comic) } }
            onRead(found.size)
            if (part.isEmpty() || (page["paging"] as? JsonObject).text("next") == null) return found.values.toList()
        }
    }

    private fun listed(node: JsonObject, status: JsonObject?, comic: Boolean): TrackerListed {
        val id = node.getValue("id").jsonPrimitive.content
        fun count(name: String): Int = status?.get(name)?.intValue()?.coerceAtLeast(0) ?: 0
        return TrackerListed(
            ids = mapOf(TrackerService.MAL.scheme to id),
            title = node.text("title") ?: id,
            page = "https://myanimelist.net/${kind(comic)}/$id",
            total = node[if (comic) "num_chapters" else "num_episodes"]?.intValue()?.takeIf { it > 0 },
            notes = status.text("comments").orEmpty(),
            entry = TrackerEntry(
                status = trackStatus(status.text("status"), again = status.text(if (comic) "is_rereading" else "is_rewatching") == "true", comic),
                score = count("score").takeIf { it in 1..BEST_SCORE }?.let { it * SCORE_STEP },
                progress = count(if (comic) "num_chapters_read" else "num_episodes_watched"),
                repeats = count(if (comic) "num_times_reread" else "num_times_rewatched"),
                startedOn = day(status.text("start_date")),
                finishedOn = day(status.text("finish_date")),
            ),
        )
    }

    private suspend fun token(now: Long, form: Parameters): MalTokens {
        val text = authed { http.submitForm("$auth/token", form).bodyAsText() }
        val o = Json.parseToJsonElement(text).jsonObject
        val seconds = o["expires_in"]?.jsonPrimitive?.longOrNull ?: 0L
        return MalTokens(
            access = o.getValue("access_token").jsonPrimitive.content,
            refresh = o.getValue("refresh_token").jsonPrimitive.content,
            expiresAtMillis = now + seconds * 1000,
        )
    }

    private fun kind(comic: Boolean) = if (comic) "manga" else "anime"

    private suspend fun <T> authed(block: suspend () -> T): T = try {
        block()
    } catch (e: ResponseException) {
        if (e.response.status == HttpStatusCode.Unauthorized) throw TrackerAuthException("MyAnimeList refused the token")
        throw e
    }

    private companion object {
        const val LIST_PAGE = 1000
        const val BEST_SCORE = 10
        const val SCORE_STEP = 10
        const val ANIME_FIELDS = "num_episodes,list_status{status,score,num_episodes_watched,is_rewatching,num_times_rewatched,start_date,finish_date,comments}"
        const val MANGA_FIELDS = "num_chapters,list_status{status,score,num_chapters_read,is_rereading,num_times_reread,start_date,finish_date,comments}"
    }
}

// why: MyAnimeList leaves the month or the day out of a date it knows in part
private fun day(date: String?): String? = date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.toString()

// why: a status this version does not know still leaves the title on the list
private fun trackStatus(status: String?, again: Boolean, comic: Boolean): TrackStatus = when {
    again -> TrackStatus.REPEATING
    else -> TrackStatus.entries.firstOrNull { it != TrackStatus.REPEATING && malStatus(it, comic) == status } ?: TrackStatus.PLANNED
}

private fun JsonObject?.text(key: String): String? = (this?.get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

private fun JsonElement.intValue(): Int? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull

internal fun malStatus(s: TrackStatus, comic: Boolean): String = when (s) {
    TrackStatus.CURRENT, TrackStatus.REPEATING -> if (comic) "reading" else "watching"
    TrackStatus.PLANNED -> if (comic) "plan_to_read" else "plan_to_watch"
    TrackStatus.COMPLETED -> "completed"
    TrackStatus.PAUSED -> "on_hold"
    TrackStatus.DROPPED -> "dropped"
}
