package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackedWorks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.serialization.encodeToString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What was last sent per work to [service]: LocalKeys.tracked key to TrackerEntry.fingerprint(). Device-only (ADR 0097). */
public fun trackerPushedPref(service: TrackerService): Pref<Map<String, String>> = Pref(
    "device.trackers.${service.scheme}.pushed",
    PrefScope.DEVICE,
    emptyMap(),
    { lenientJson.encodeToString<Map<String, String>>(it) },
) { runCatching { lenientJson.decodeFromString<Map<String, String>>(it) }.getOrNull() }

/** How one pass went: [sent] is the number of requests that succeeded per service, [failed] the services whose pass stopped early (for a sign-in refusal too). */
public data class TrackerPushReport(val sent: Map<TrackerService, Int>, val failed: Set<TrackerService>)

private val refreshWithin = 1.days

private fun TrackerService.defaultPace(): Duration = when (this) {
    TrackerService.ANILIST -> 2.seconds
    TrackerService.MAL -> 1.seconds
}

private class PushWork(val key: String, val work: TrackedWork, val remoteId: String, val comic: Boolean)

internal suspend fun Library.pushTrackersOnce(pace: Duration? = null): TrackerPushReport {
    val sent = mutableMapOf<TrackerService, Int>()
    val failed = mutableSetOf<TrackerService>()
    for (service in TrackerService.entries) {
        val pushedPref = trackerPushedPref(service)
        val account = prefValue(trackerAccountPref(service))
        if (account == null) {
            if (prefValue(pushedPref).isNotEmpty()) set(pushedPref, emptyMap())
            continue
        }
        if (account.needsLogin) continue
        val outcome = pushService(service, account, pushedPref, pace ?: service.defaultPace())
        sent[service] = outcome.first
        if (!outcome.second) failed += service
    }
    return TrackerPushReport(sent, failed)
}

private suspend fun Library.pushService(service: TrackerService, signedIn: TrackerAccount, pushedPref: Pref<Map<String, String>>, pace: Duration): Pair<Int, Boolean> {
    var account = signedIn
    var refreshed = false
    var sent = 0
    val pushed = prefValue(pushedPref).toMutableMap()
    val works = trackerPushWorks(service)

    suspend fun refresh(): Boolean {
        val refresh = account.refreshToken ?: return false
        val tokens = MalClient(http, account.clientId).refresh(refresh, clock())
        account = account.copy(token = tokens.access, refreshToken = tokens.refresh, expiresAtMillis = tokens.expiresAtMillis, needsLogin = false)
        set(trackerAccountPref(service), account)
        refreshed = true
        return true
    }

    suspend fun signInAgain(): Pair<Int, Boolean> {
        set(trackerAccountPref(service), account.copy(needsLogin = true))
        return sent to false
    }

    try {
        if (service == TrackerService.MAL && account.refreshToken != null && account.expiresAtMillis - clock() < refreshWithin.inWholeMilliseconds) refresh()
        for (w in works) {
            val record = if (w.key !in pushed) db.trackerRecords().forWork(w.work.source, w.work.seriesId).firstOrNull { it.service == service.scheme } else null
            val entry = trackerEntry(w.work, record)
            val fingerprint = entry.fingerprint()
            if (pushed[w.key] == fingerprint) continue
            if (sent > 0) delay(pace)
            try {
                sendEntry(service, account.token, account.clientId, w, entry)
            } catch (_: TrackerAuthException) {
                // why: a MAL token can die before its stated expiry; one refresh and one retry tell that from a revoked sign-in
                if (service != TrackerService.MAL || refreshed || !refresh()) return signInAgain()
                try {
                    sendEntry(service, account.token, account.clientId, w, entry)
                } catch (_: TrackerAuthException) {
                    return signInAgain()
                }
            }
            sent++
            pushed[w.key] = fingerprint
            set(pushedPref, pushed.toMap())
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: TrackerAuthException) {
        return signInAgain()
    } catch (_: Exception) {
        return sent to false
    }
    return sent to true
}

private suspend fun Library.sendEntry(service: TrackerService, token: String, clientId: String, w: PushWork, entry: TrackerEntry) {
    when (service) {
        TrackerService.ANILIST -> AniListClient(http).save(token, w.remoteId, entry)
        TrackerService.MAL -> MalClient(http, clientId).save(token, w.remoteId, w.comic, entry)
    }
}

private suspend fun Library.trackerPushWorks(service: TrackerService): List<PushWork> {
    val links: Map<String, ExternalId> = db.externalIds().list().filter { it.localKey.startsWith("tracked|") && it.scheme == service.scheme && it.confirmed }.associateBy { it.localKey }
    return db.tracked().list().mapNotNull { work ->
        val key = LocalKeys.tracked(work.source, work.seriesId)
        val link = links[key] ?: return@mapNotNull null
        val comic = when (work.type) {
            ContentType.COMIC -> true
            ContentType.VIDEO, ContentType.LIVE -> false
            ContentType.MUSIC, ContentType.PODCAST -> return@mapNotNull null
        }
        PushWork(key, work, link.id, comic)
    }.sortedBy { it.key }
}

@OptIn(FlowPreview::class)
internal suspend fun Library.runTrackerPush() {
    val accounts = combine(TrackerService.entries.map { pref(trackerAccountPref(it)) }) { it.toList() }
    combine(accounts, db.externalIds().observeTracked(), trackedWorks()) { a, _, _ -> a }
        .debounce(5_000.milliseconds)
        .collectLatest {
            var wait = 1.minutes
            while (true) {
                val report = try {
                    pushTrackersOnce()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (report != null && report.failed.isEmpty()) break
                delay(wait)
                wait = (wait * 2).coerceAtMost(1.hours)
            }
        }
}
