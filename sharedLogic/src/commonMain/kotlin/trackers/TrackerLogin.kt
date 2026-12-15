package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.ktor.client.HttpClient
import io.ktor.http.Url
import io.ktor.http.parseQueryString
import kotlinx.coroutines.CancellationException

/** A service's OAuth client id and the redirect registered for it in this build. */
public data class TrackerClient(val clientId: String, val redirect: String)

/** The clients this build has (null: none, the service is not available) and whether the sign-in returns on a loopback port. */
public data class TrackerConfig(val anilist: TrackerClient?, val mal: TrackerClient?, val loopback: Boolean) {
    /** The client for [s], or null when the build has none. */
    public fun of(s: TrackerService): TrackerClient? = when (s) {
        TrackerService.ANILIST -> anilist
        TrackerService.MAL -> mal
    }
}

/** How a sign-in ended. */
public sealed interface TrackerLoginResult {
    public data class SignedIn(val service: TrackerService, val userName: String) : TrackerLoginResult

    /** [service] is null when the redirect matched no pending sign-in. [reason] never holds a token. */
    public data class Failed(val service: TrackerService?, val reason: String) : TrackerLoginResult
}

private class Pending(val client: TrackerClient, val verifier: String?, val state: String?)

/** Signs in to AniList and MyAnimeList (ADR 0005): [begin] gives the page to open, [complete] takes the redirect back. */
public class TrackerLogin internal constructor(
    private val http: HttpClient,
    private val prefs: PrefStore,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    /** The platform's receivers for a loopback client's redirect. */
    private val redirects: LoopbackRedirects,
) {
    private val pending = concurrentMap<TrackerService, Pending>()

    /** Starts a sign-in to [service] (replacing one that waits) and returns the authorize URL to open. */
    public fun begin(service: TrackerService, client: TrackerClient): String = when (service) {
        TrackerService.ANILIST -> {
            val state = pkceVerifier()
            pending[service] = Pending(client, null, state)
            aniListAuthorizeUrl(client.clientId, state)
        }

        TrackerService.MAL -> {
            val verifier = pkceVerifier()
            val state = pkceVerifier()
            pending[service] = Pending(client, verifier, state)
            malAuthorizeUrl(client.clientId, client.redirect, verifier, state)
        }
    }

    /**
     * Starts the receiver a loopback client's sign-in comes back to ([TrackerConfig.loopback]), on [TrackerRedirects.LOOPBACK_PORT]; start it
     * before the browser opens, so the redirect cannot arrive first. Throws [okio.IOException] when the port is taken.
     */
    public fun openRedirect(): LoopbackRedirect = redirects.open(TrackerRedirects.LOOPBACK_PORT)

    /** Drops a waiting sign-in of [service]. */
    public fun cancel(service: TrackerService) {
        pending.remove(service)
    }

    /** Finishes the sign-in the [redirectUrl] belongs to and stores the account. */
    public suspend fun complete(redirectUrl: String): TrackerLoginResult {
        val url = runCatching { Url(redirectUrl) }.getOrNull() ?: return TrackerLoginResult.Failed(null, "bad redirect")
        val query = url.parameters
        val fragment = parseQueryString(url.fragment)
        val anilist = pending[TrackerService.ANILIST]
        val mal = pending[TrackerService.MAL]
        return when {
            anilist != null && redirectUrl.startsWith(anilist.client.redirect) && url.fragment.isNotEmpty() -> {
                if (fragment["error"] != null) {
                    pending.remove(TrackerService.ANILIST)
                    return TrackerLoginResult.Failed(TrackerService.ANILIST, "refused")
                }
                if (aniListStateFrom(redirectUrl) != anilist.state) return TrackerLoginResult.Failed(TrackerService.ANILIST, "wrong state")
                val (token, seconds) = aniListTokenFrom(redirectUrl) ?: return TrackerLoginResult.Failed(TrackerService.ANILIST, "no token")
                guarded(TrackerService.ANILIST) {
                    val name = AniListClient(http).viewerName(token)
                    TrackerAccount(token, null, clock() + seconds * 1000, name, anilist.client.clientId)
                }
            }

            query["error"] != null -> {
                val service = if (mal != null && query["state"] == mal.state) TrackerService.MAL else pending.keys.singleOrNull()
                service?.let { pending.remove(it) }
                TrackerLoginResult.Failed(service, "refused")
            }

            mal != null && query["code"] != null -> {
                val code = malCodeFrom(redirectUrl, mal.state.orEmpty()) ?: return TrackerLoginResult.Failed(TrackerService.MAL, "wrong state")
                guarded(TrackerService.MAL) {
                    val tokens = MalClient(http, mal.client.clientId).exchange(code, mal.verifier.orEmpty(), mal.client.redirect, clock())
                    val name = MalClient(http, mal.client.clientId).userName(tokens.access)
                    TrackerAccount(tokens.access, tokens.refresh, tokens.expiresAtMillis, name, mal.client.clientId)
                }
            }

            else -> TrackerLoginResult.Failed(null, "no sign-in waits for this redirect")
        }
    }

    private suspend fun guarded(service: TrackerService, account: suspend () -> TrackerAccount): TrackerLoginResult = try {
        val a = account()
        prefs.set(trackerAccountPref(service), a)
        pending.remove(service)
        TrackerLoginResult.SignedIn(service, a.userName)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the exception text can quote the request, so only its type is reported
        TrackerLoginResult.Failed(service, e::class.simpleName ?: "error")
    }
}
