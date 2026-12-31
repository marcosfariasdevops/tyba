package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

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

@Serializable private class RydVotes(val likes: Long? = null, val dislikes: Long? = null)

/** The counts in a `/votes` response, or null when it has neither. */
internal fun parseVotes(body: String): Votes? = json.decodeFromString<RydVotes>(body).let { if (it.likes == null && it.dislikes == null) null else Votes(it.likes, it.dislikes) }

/** Return YouTube Dislike's counts of a YouTube video. Sends the full video id (ADR 0005). */
public class ReturnYouTubeDislike(private val prefs: PrefStore, private val http: HttpClient) : VoteProvider {
    override suspend fun votes(item: PlayItem): Votes? {
        if (!prefs.pref(IntegrationSwitch.RYD.pref).first()) return null
        val id = youtubeVideoId(item.url) ?: return null
        val server = prefs.pref(IntegrationServer.RYD.pref).first()
        // why: the service answers 404 for unknown ids and 400 for invalid ones
        return askService { parseVotes(http.get("$server/votes") { parameter("videoId", id) }.bodyAsText()) }
    }
}
