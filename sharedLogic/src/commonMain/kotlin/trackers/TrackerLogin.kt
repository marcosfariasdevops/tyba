package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.ktor.http.Url

/** A service's OAuth client id and the redirect registered for it in this build. */
public data class TrackerClient(val clientId: String, val redirect: String)

/** The [clients] this build has (a service without one, or with a blank id, is not available) and whether the sign-in returns on a loopback port. */
public data class TrackerConfig(val clients: Map<TrackerService, TrackerClient>, val loopback: Boolean) {
    /** The client for [s], or null when the build has none. */
    public fun of(s: TrackerService): TrackerClient? = clients[s]?.takeIf { it.clientId.isNotBlank() }
}

/** How a sign-in ended. */
public sealed interface TrackerLoginResult {
    public data class SignedIn(val service: TrackerService, val userName: String) : TrackerLoginResult

    /** [service] is null when the redirect matched no pending sign-in. [reason] never holds a token. */
    public data class Failed(val service: TrackerService?, val reason: String) : TrackerLoginResult
}

/** Signs in to the trackers (ADR 0005): [begin] gives the page to open, [complete] takes the redirect back. */
public class TrackerLogin internal constructor(
    private val trackers: Trackers,
    private val prefs: PrefStore,
    /** The platform's receivers for a loopback client's redirect. */
    private val redirects: LoopbackRedirects,
) {
    private val pending = concurrentMap<TrackerService, TrackerSignIn>()

    /** Starts a sign-in to [service] (replacing one that waits) and returns the authorize URL to open. */
    public fun begin(service: TrackerService, client: TrackerClient): String {
        val signIn = trackers[service].signIn(client)
        pending[service] = signIn
        return signIn.page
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
        for (service in TrackerService.entries) {
            when (val answer = pending[service]?.answer(redirectUrl)) {
                null -> continue
                TrackerAnswer.Refused -> return refused(service)
                is TrackerAnswer.Invalid -> return TrackerLoginResult.Failed(service, answer.reason)
                is TrackerAnswer.Granted -> return guarded(service, answer.account)
            }
        }
        // why: a service can refuse without echoing the state; with one sign-in waiting there is no doubt whose refusal it is
        if (url.parameters["error"] != null) return refused(pending.keys.singleOrNull())
        return TrackerLoginResult.Failed(null, "no sign-in waits for this redirect")
    }

    private fun refused(service: TrackerService?): TrackerLoginResult {
        service?.let { pending.remove(it) }
        return TrackerLoginResult.Failed(service, "refused")
    }

    private suspend fun guarded(service: TrackerService, account: suspend () -> TrackerAccount): TrackerLoginResult = runCatchingExceptions {
        val a = account()
        prefs.set(trackerAccountPref(service), a)
        pending.remove(service)
        TrackerLoginResult.SignedIn(service, a.userName)
    }.getOrElse { e ->
        // why: the exception text can quote the request, so only its type is reported
        TrackerLoginResult.Failed(service, e::class.simpleName ?: "error")
    }
}
