package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.ktor.http.Url
import io.ktor.http.parseQueryString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** AniList (ADR 0005): the implicit grant, whose token comes in the redirect's fragment and cannot be renewed. */
internal class AniListTracker(private val api: AniListClient, private val clock: () -> Long) : Tracker {
    override val pace: Duration = 2.seconds

    override fun signIn(client: TrackerClient): TrackerSignIn = object : TrackerSignIn {
        private val state = pkceVerifier()
        override val page: String = aniListAuthorizeUrl(client.clientId, state)

        override fun answer(redirect: String): TrackerAnswer? {
            val fragment = Url(redirect).fragment
            if (!redirect.startsWith(client.redirect) || fragment.isEmpty()) return null
            if (parseQueryString(fragment)["error"] != null) return TrackerAnswer.Refused
            if (aniListStateFrom(redirect) != state) return TrackerAnswer.Invalid("wrong state")
            val (token, seconds) = aniListTokenFrom(redirect) ?: return TrackerAnswer.Invalid("no token")
            return TrackerAnswer.Granted {
                val name = api.viewerName(token)
                TrackerAccount(token, null, clock() + seconds * 1000, name, client.clientId)
            }
        }
    }

    override suspend fun search(account: TrackerAccount, query: String, comic: Boolean): List<TrackerMatch> = api.search(query, comic, account.token)

    override suspend fun save(account: TrackerAccount, id: String, comic: Boolean, entry: TrackerEntry) = api.save(account.token, id, entry)

    override suspend fun renew(account: TrackerAccount): TrackerAccount? = null
}
