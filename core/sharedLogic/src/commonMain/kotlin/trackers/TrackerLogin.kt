package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.ktor.http.Url
import okio.IOException
import okio.use

/** How a sign-in ended. */
public sealed interface TrackerLoginResult {
    public data class SignedIn(val service: TrackerService, val userName: String) : TrackerLoginResult

    /** [service] is null when the redirect matched no pending sign-in. [reason] never holds a token. */
    public data class Failed(val service: TrackerService?, val reason: String) : TrackerLoginResult
}

/** Signs in to the trackers with the client each person registered there (ADR 0005, [trackerClientIdPref]). */
public class TrackerLogin internal constructor(
    private val trackers: Trackers,
    private val prefs: PrefStore,
    /** The platform's receivers for the redirect. */
    private val redirects: LoopbackRedirects,
) {
    private val pending = concurrentMap<TrackerService, TrackerSignIn>()

    /**
     * Signs in to [service] with [clientId]: its page opens in the platform's sign-in window or else through [open], which tells whether it did, and the account is stored once
     * the browser comes back. Cancelling the call gives the sign-in up.
     */
    public suspend fun signIn(service: TrackerService, clientId: String, open: (String) -> Boolean): TrackerLoginResult = try {
        // why: the receiver binds before the page opens, so the redirect cannot arrive early
        redirects.open(TRACKER_REDIRECT_PORT).use { receiver ->
            val page = begin(service, clientId)
            try {
                if (receiver.show(page) || open(page)) {
                    receiver.await()?.let { complete(it) } ?: TrackerLoginResult.Failed(service, "no answer")
                } else {
                    TrackerLoginResult.Failed(service, "no browser opened")
                }
            } finally {
                pending.remove(service)
            }
        }
    } catch (_: IOException) {
        TrackerLoginResult.Failed(service, "the port is taken")
    }

    /** Starts a sign-in to [service] (replacing one that waits) and returns the authorize URL to open. */
    internal fun begin(service: TrackerService, clientId: String): String {
        val signIn = trackers[service].signIn(clientId)
        pending[service] = signIn
        return signIn.page
    }

    /** Finishes the sign-in the [redirectUrl] belongs to and stores the account. */
    internal suspend fun complete(redirectUrl: String): TrackerLoginResult {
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
        // why: in one transaction, so a push that still runs finds either the account before with its list or this one with its own
        prefs.atOnce {
            val before = prefs.prefValue(trackerAccountPref(service))
            prefs.set(trackerAccountPref(service), a)
            // why: what was sent went to the account before, so another one has none of it yet
            if (before?.userName != a.userName) prefs.set(trackerPushedPref(service), emptyMap())
        }
        pending.remove(service)
        TrackerLoginResult.SignedIn(service, a.userName)
    }.getOrElse { e ->
        // why: the exception text can quote the request, so only its type is reported
        TrackerLoginResult.Failed(service, e::class.simpleName ?: "error")
    }
}
