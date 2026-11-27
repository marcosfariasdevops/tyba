package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.externalIds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.removeExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setExternalId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Searches [service] for [query] (ADR 0072: only when the user asks, with the text they confirmed); [comic] picks manga over anime. */
public suspend fun Library.searchTracker(service: TrackerService, query: String, comic: Boolean): List<TrackerMatch> {
    val account = checkNotNull(prefValue(trackerAccountPref(service))) { "Not signed in to $service" }
    return when (service) {
        TrackerService.ANILIST -> AniListClient(http).search(query, comic, account.token)
        TrackerService.MAL -> MalClient(http, account.clientId).search(query, comic, account.token)
    }
}

/** Links [work] to [id] on [service], as the user's confirmed choice; the push (ADR 0097) sends it. */
public suspend fun Library.linkTracker(work: TrackedWork, service: TrackerService, id: String) {
    setExternalId(LocalKeys.tracked(work.source, work.seriesId), service.scheme, id)
}

/** Removes the link of [work] to [service]. */
public suspend fun Library.unlinkTracker(work: TrackedWork, service: TrackerService) {
    removeExternalId(LocalKeys.tracked(work.source, work.seriesId), service.scheme)
}

/** The tracker ids [source]/[seriesId] is linked to, by service. */
public fun Library.trackerLinks(source: String, seriesId: String): Flow<Map<TrackerService, String>> =
    externalIds(LocalKeys.tracked(source, seriesId)).map { rows -> trackerLinksOf(rows) }

private fun trackerLinksOf(rows: List<ExternalId>): Map<TrackerService, String> =
    TrackerService.entries.mapNotNull { s -> rows.firstOrNull { it.scheme == s.scheme }?.let { s to it.id } }.toMap()
