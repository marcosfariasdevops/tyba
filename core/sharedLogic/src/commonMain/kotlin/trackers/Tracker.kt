package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.ktor.client.HttpClient
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration

/** What tyba asks of a tracker (ADR 0005, ADR 0027). The one place that knows a service's login, addresses and formats is the class behind this. */
internal interface Tracker {
    /** The pause between two [save]s, so a long push stays under the service's request limit. */
    val pace: Duration

    /** A new sign-in with the person's own [clientId]. */
    fun signIn(clientId: String): TrackerSignIn

    /** Titles matching [query], anime or (for [comic]) manga; empty for a query under [TrackerService.minQuery]. */
    suspend fun search(account: TrackerAccount, query: String, comic: Boolean): List<TrackerMatch>

    /** Writes [entry] to the list entry of title [id]. Throws [TrackerAuthException] when the service refuses the token. */
    suspend fun save(account: TrackerAccount, id: String, comic: Boolean, entry: TrackerEntry)

    /**
     * What the lists of [account] hold, anime or (for [comic]) manga; [onRead] gets how many so far. Asked only for an import that the person starts
     * (ADR 0005). Throws [TrackerAuthException] when the service refuses the token.
     */
    suspend fun list(account: TrackerAccount, comic: Boolean, onRead: (Int) -> Unit): List<TrackerListed>

    /** [account] with a new token, or null when the service gives none without a new sign-in. */
    suspend fun renew(account: TrackerAccount): TrackerAccount?
}

/** One sign-in that waits for its redirect. */
internal interface TrackerSignIn {
    /** The page to open in the browser. */
    val page: String

    /** What [redirect], a valid URL, says about this sign-in; null when it belongs to another one. */
    fun answer(redirect: String): TrackerAnswer?
}

/** How a redirect answers a [TrackerSignIn]. */
internal sealed interface TrackerAnswer {
    /** The user said no, which ends the sign-in. */
    data object Refused : TrackerAnswer

    /** The redirect cannot be trusted or read; the sign-in waits for the real one. [reason] never holds a token. */
    data class Invalid(val reason: String) : TrackerAnswer

    /** The user said yes: [account] asks the service for what the account needs. */
    class Granted(val account: suspend () -> TrackerAccount) : TrackerAnswer
}

/** The [Tracker] of each service; [http] is the app's client. */
internal class Trackers(http: HttpClient, clock: () -> Long) {
    private val byService: Map<TrackerService, Tracker> = TrackerService.entries.associateWith { service ->
        when (service) {
            TrackerService.ANILIST -> AniListTracker(AniListClient(http), clock)
            TrackerService.MAL -> MalTracker({ clientId -> MalClient(http, clientId) }, clock)
        }
    }

    private val renewals = TrackerService.entries.associateWith { Mutex() }

    operator fun get(service: TrackerService): Tracker = byService.getValue(service)

    /** Runs [block], which renews the token of [service] and stores it, whole and with no other renewal beside it: a service takes a refresh token only once. */
    suspend fun <T> renewing(service: TrackerService, block: suspend () -> T): T = renewals.getValue(service).withLock { withContext(NonCancellable) { block() } }
}
