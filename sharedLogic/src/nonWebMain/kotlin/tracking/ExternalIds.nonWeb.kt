package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase

// why: an automatic id never beats one the user or the service gave, and the extension's own claim beats a guess from the url
private fun ExternalIdOrigin.rank(): Int = when (this) {
    ExternalIdOrigin.URL -> 0
    ExternalIdOrigin.EXTENSION -> 1
    ExternalIdOrigin.SERVICE -> 2
    ExternalIdOrigin.USER -> 3
}

/** Stores automatic [ids] ([origin] URL or EXTENSION, unconfirmed) for [localKey]; a USER, SERVICE or confirmed row, or a higher origin, stays. */
internal suspend fun rememberExternalIds(db: TybaDatabase, clock: () -> Long, localKey: String, ids: Map<String, String>, origin: ExternalIdOrigin) {
    for ((scheme, id) in ids) {
        val old = db.externalIds().get(localKey, scheme)
        if (old != null && (old.confirmed || old.origin.rank() > origin.rank())) continue
        // why: the same id again would only bump the time and send a sync change on every refresh
        if (old != null && old.id == id && old.origin == origin) continue
        db.externalIds().put(ExternalId(localKey, scheme, id, origin, confirmed = false, updatedAtMillis = clock()))
    }
}

/** The platform id in [url], if any, for [key] with origin URL. */
internal suspend fun rememberUrlId(db: TybaDatabase, clock: () -> Long, key: MemberKey, url: String?) {
    val ref = url?.let(::externalIdOf) ?: return
    rememberExternalIds(db, clock, LocalKeys.member(key), mapOf(ref.scheme to ref.id), ExternalIdOrigin.URL)
}

/** What a channel header read from the source says: the id in its url (URL) and the ids it declares (EXTENSION). */
internal suspend fun rememberCreatorIds(db: TybaDatabase, clock: () -> Long, source: String, creator: Creator, creatorId: String = creator.id) {
    val key = MemberKey(source, SubscriptionKind.CHANNEL, creatorId)
    rememberUrlId(db, clock, key, creator.url)
    rememberExternalIds(db, clock, LocalKeys.member(key), creator.externalIds, ExternalIdOrigin.EXTENSION)
}

/** What a series header read from the source says: the id in its url (URL) and the ids it declares (EXTENSION). */
internal suspend fun rememberSeriesIds(db: TybaDatabase, clock: () -> Long, source: String, series: Series, seriesId: String = series.id) {
    val key = MemberKey(source, SubscriptionKind.SERIES, seriesId)
    rememberUrlId(db, clock, key, series.url)
    rememberExternalIds(db, clock, LocalKeys.member(key), series.externalIds, ExternalIdOrigin.EXTENSION)
}
