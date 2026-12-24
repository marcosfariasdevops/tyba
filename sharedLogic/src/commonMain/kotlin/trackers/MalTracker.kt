package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.ktor.http.Url
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** MyAnimeList (ADR 0005): the authorization code grant with PKCE plain, and a refresh token. [api] gives the client of a client id, which every call names. */
internal class MalTracker(private val api: (clientId: String) -> MalClient, private val clock: () -> Long) : Tracker {
    override val pace: Duration = 1.seconds

    override fun signIn(client: TrackerClient): TrackerSignIn = object : TrackerSignIn {
        private val verifier = pkceVerifier()
        private val state = pkceVerifier()
        override val page: String = malAuthorizeUrl(client.clientId, client.redirect, verifier, state)

        override fun answer(redirect: String): TrackerAnswer? {
            val query = Url(redirect).parameters
            if (query["error"] != null) return TrackerAnswer.Refused.takeIf { query["state"] == state }
            if (query["code"] == null) return null
            val code = malCodeFrom(redirect, state) ?: return TrackerAnswer.Invalid("wrong state")
            return TrackerAnswer.Granted {
                val mal = api(client.clientId)
                val tokens = mal.exchange(code, verifier, client.redirect, clock())
                TrackerAccount(tokens.access, tokens.refresh, tokens.expiresAtMillis, mal.userName(tokens.access), client.clientId)
            }
        }
    }

    override suspend fun search(account: TrackerAccount, query: String, comic: Boolean): List<TrackerMatch> = api(account.clientId).search(query, comic, account.token)

    override suspend fun save(account: TrackerAccount, id: String, comic: Boolean, entry: TrackerEntry) = api(account.clientId).save(account.token, id, comic, entry)

    override suspend fun renew(account: TrackerAccount): TrackerAccount? {
        val refresh = account.refreshToken ?: return null
        val tokens = api(account.clientId).refresh(refresh, clock())
        return account.copy(token = tokens.access, refreshToken = tokens.refresh, expiresAtMillis = tokens.expiresAtMillis, needsLogin = false)
    }
}
