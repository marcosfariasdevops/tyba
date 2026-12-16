package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFatal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import okio.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What was last sent per work to [service]: LocalKeys.tracked key to TrackerEntry.fingerprint(). Device-only (ADR 0005). */
public fun trackerPushedPref(service: TrackerService): Pref<Map<String, String>> = Pref(
    "device.trackers.${service.scheme}.pushed",
    PrefScope.DEVICE,
    emptyMap(),
    { lenientJson.encodeToString<Map<String, String>>(it) },
) { runCatching { lenientJson.decodeFromString<Map<String, String>>(it) }.getOrNull() }

/** How one pass went: [sent] is the number of requests that succeeded per service, [failed] the services whose pass stopped early (for a sign-in refusal too). */
public data class TrackerPushReport(val sent: Map<TrackerService, Int>, val failed: Set<TrackerService>)

private val refreshWithin = 1.days

private const val PUSHED_FLUSH_EVERY = 20
private const val TOO_MANY_REQUESTS = 429
private const val SERVER_ERROR = 500

private fun TrackerService.defaultPace(): Duration = when (this) {
    TrackerService.ANILIST -> 2.seconds
    TrackerService.MAL -> 1.seconds
}

private class PushWork(val key: String, val work: TrackedWork, val remoteId: String, val comic: Boolean)

private enum class Sent { OK, AUTH, STOP, SKIP }

// why: Whether the tracker is overloaded or unreachable, so the rest of the pass would fail the same way.
private fun Throwable.stopsPass(): Boolean = when (this) {
    is TrackerApiException -> status == TOO_MANY_REQUESTS || (status ?: 0) >= SERVER_ERROR
    is ResponseException -> response.status.value.let { it == TOO_MANY_REQUESTS || it >= SERVER_ERROR }
    is IOException -> true
    else -> false
}

/** Sends the tracked works linked to AniList and MyAnimeList to those services (ADR 0005), each work again only when its entry changed. */
internal class TrackerPush(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val http: HttpClient,
    /** [Clock]. */
    private val clock: () -> Long,
    private val tracking: TrackingRepository,
) {
    /** One pass over every signed-in service: sends each linked work whose entry changed since it was last sent. */
    suspend fun pushOnce(pace: Duration? = null): TrackerPushReport {
        val sent = mutableMapOf<TrackerService, Int>()
        val failed = mutableSetOf<TrackerService>()
        for (service in TrackerService.entries) {
            val pushedPref = trackerPushedPref(service)
            val account = prefs.prefValue(trackerAccountPref(service))
            if (account == null) {
                if (prefs.prefValue(pushedPref).isNotEmpty()) prefs.set(pushedPref, emptyMap())
                continue
            }
            if (account.needsLogin) continue
            val outcome = pushService(service, account, pushedPref, pace ?: service.defaultPace())
            sent[service] = outcome.first
            if (!outcome.second) failed += service
        }
        return TrackerPushReport(sent, failed)
    }

    private suspend fun pushService(service: TrackerService, signedIn: TrackerAccount, pushedPref: Pref<Map<String, String>>, pace: Duration): Pair<Int, Boolean> {
        val accountPref = trackerAccountPref(service)
        var stored = signedIn
        var account = signedIn
        var superseded = false
        var refreshed = false
        var sent = 0
        var attempted = 0
        var unflushed = 0
        val pushed = prefs.prefValue(pushedPref).toMutableMap()
        var persisted: Map<String, String> = pushed.toMap()
        val works = trackerPushWorks(service)

        // why: the account may have been signed out or in again meanwhile; a write from the copy read at the start would undo that
        suspend fun store(new: TrackerAccount): Boolean {
            if (!prefs.setIf(accountPref, stored, new)) {
                superseded = true
                return false
            }
            stored = new
            account = new
            return true
        }

        suspend fun refresh(): Boolean {
            val refresh = account.refreshToken ?: return false
            val tokens = MalClient(http, account.clientId).refresh(refresh, clock())
            if (!store(account.copy(token = tokens.access, refreshToken = tokens.refresh, expiresAtMillis = tokens.expiresAtMillis, needsLogin = false))) return false
            refreshed = true
            return true
        }

        suspend fun signInAgain(): Pair<Int, Boolean> {
            if (!store(account.copy(needsLogin = true))) return sent to true
            return sent to false
        }

        suspend fun flush() {
            if (pushed == persisted) return
            persisted = pushed.toMap()
            prefs.set(pushedPref, persisted)
        }

        suspend fun trySend(w: PushWork, entry: TrackerEntry): Sent = runCatchingContained {
            sendEntry(service, account.token, account.clientId, w, entry)
            Sent.OK
        }.getOrElse { e ->
            // why: an Error out of one work's send (a stack overflow in a reply) belongs to that work: it is logged and skipped like a refusal, so it does not end the pass or the MAL pass after it; a VM failure leaves
            if (e.isFatal()) throw e
            if (e !is Exception) CrashReports.error("trackers", e)
            // why: only a refusal of this one work is skipped; overload and network errors end the pass so the runner backs off
            when {
                e is TrackerAuthException -> Sent.AUTH
                e.stopsPass() -> Sent.STOP
                else -> Sent.SKIP
            }
        }

        try {
            runCatchingExceptions {
                if (service == TrackerService.MAL && account.refreshToken != null && account.expiresAtMillis - clock() < refreshWithin.inWholeMilliseconds) refresh()
                if (superseded) return sent to true
                for (w in works) {
                    val record = if (w.key !in pushed) db.trackerRecords().forWork(w.work.source, w.work.seriesId).firstOrNull { it.service == service.scheme } else null
                    val entry = trackerEntry(w.work, record)
                    val fingerprint = entry.fingerprint()
                    if (pushed[w.key] == fingerprint) continue
                    if (attempted++ > 0) delay(pace)
                    var outcome = trySend(w, entry)
                    if (outcome == Sent.AUTH) {
                        // why: a MAL token can die before its stated expiry; one refresh and one retry tell that from a revoked sign-in
                        if (service != TrackerService.MAL || refreshed || !refresh()) return signInAgain()
                        outcome = trySend(w, entry)
                        if (outcome == Sent.AUTH) return signInAgain()
                    }
                    when (outcome) {
                        Sent.STOP -> return sent to false
                        Sent.SKIP -> continue
                        else -> Unit
                    }
                    sent++
                    pushed[w.key] = fingerprint
                    if (++unflushed % PUSHED_FLUSH_EVERY == 0) flush()
                }
            }.onFailure { e ->
                // why: a failed refresh or read ends this pass; the runner retries it with backoff
                return if (e is TrackerAuthException) signInAgain() else sent to false
            }
        } finally {
            if (!superseded) withContext(NonCancellable) { flush() }
        }
        return sent to true
    }

    private suspend fun sendEntry(service: TrackerService, token: String, clientId: String, w: PushWork, entry: TrackerEntry) {
        when (service) {
            TrackerService.ANILIST -> AniListClient(http).save(token, w.remoteId, entry)
            TrackerService.MAL -> MalClient(http, clientId).save(token, w.remoteId, w.comic, entry)
        }
    }

    private suspend fun trackerPushWorks(service: TrackerService): List<PushWork> {
        val links: Map<String, ExternalId> = db.externalIds().list().filter { it.localKey.startsWith("tracked|") && it.scheme == service.scheme && it.confirmed }.associateBy { it.localKey }
        return db.tracked().list().mapNotNull { work ->
            val key = LocalKeys.tracked(work.source, work.seriesId)
            val link = links[key] ?: return@mapNotNull null
            val comic = when (work.type) {
                ContentType.COMIC -> true
                ContentType.VIDEO, ContentType.LIVE -> false
                ContentType.MUSIC, ContentType.PODCAST, ContentType.BOOK, ContentType.AUDIOBOOK -> return@mapNotNull null
            }
            PushWork(key, work, link.id, comic)
        }.sortedBy { it.key }
    }

    /** Pushes whenever an account, a link or a tracked work changes, retrying a failed pass with backoff; runs until cancelled. */
    @OptIn(FlowPreview::class)
    suspend fun run() {
        val accounts = combine(TrackerService.entries.map { prefs.pref(trackerAccountPref(it)) }) { it.toList() }
        combine(accounts, db.externalIds().observeTracked(), tracking.works()) { a, _, _ -> a }
            .debounce(5_000.milliseconds)
            .collectLatest {
                var wait = 1.minutes
                while (true) {
                    // why: this loop starts with the app, so an Error out of one push (a stack overflow in a tracker's reply) would end it, the start-up coroutine it shares and, on Android, the process, on every launch; it is logged and the push waits its backoff like a failed one. Only a VM failure leaves
                    val report = runCatchingContained { pushOnce() }.onFailure { e ->
                        // why: a fatal Error is not logged here, unlike the other isFatal sites: it leaves for the platform's uncaught handler, which records it (TybaApp, CrashLog), and CrashReports.error is for an error that was caught and handled
                        if (e.isFatal()) throw e
                        if (e !is Exception) CrashReports.error("trackers", e)
                    }.getOrNull()
                    if (report != null && report.failed.isEmpty()) break
                    delay(wait)
                    wait = (wait * 2).coerceAtMost(1.hours)
                }
            }
    }
}
