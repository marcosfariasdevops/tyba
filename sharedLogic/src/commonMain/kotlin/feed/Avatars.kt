package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagsText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.rememberCreatorIds

public const val AVATAR_CONCURRENCY: Int = 2

/** Pause between avatar calls to a source under heavy load. */
public const val HEAVY_AVATAR_PAUSE_MILLIS: Long = 2_000

/** Saves the description and tags of [c] on the subscription, if there is one (docs/library.md), and the external ids it gives (ADR 0006). */
internal suspend fun storeDetails(db: TybaDatabase, clock: () -> Long, source: String, creatorId: String, c: Creator) {
    db.subscriptions().setDetails(source, creatorId, c.description.orEmpty(), tagsText(c.tags))
    rememberCreatorIds(db, clock, source, c, creatorId)
}
