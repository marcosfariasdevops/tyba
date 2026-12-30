package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSourceLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.canFollow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.rememberUrlId

/**
 * The follow that stands for the work of each followed source in [links] (ADR 0030): the one of its first followed source, in the order of preference. A
 * subscription that is not here stands for itself.
 */
internal fun workFollows(subscriptions: List<Subscription>, links: List<WorkSourceLink>): Map<SubKey, Subscription> {
    val series = subscriptions.filter { it.kind == SubscriptionKind.SERIES }.associateBy { it.key }
    return links.groupBy { WorkKey(it.homeSource, it.homeSeriesId) }.values.flatMap { sources ->
        val followed = sources.sortedWith(compareBy({ it.position }, { it.source }, { it.seriesId })).mapNotNull { series[SubKey(it.source, it.seriesId)] }
        followed.map { it.key to followed.first() }
    }.toMap()
}

/** The followed sources of the work that the series [seriesId] of [source] is of, the preferred first; its own follow alone, if any, when it was never joined. */
internal suspend fun followsOfWork(db: TybaDatabase, source: String, seriesId: String): List<Subscription> {
    val home = db.workSources().homeOf(source, seriesId)
    val own = db.subscriptions().get(source, seriesId)
    if (home == null || (own != null && own.kind != SubscriptionKind.SERIES)) return listOfNotNull(own)
    return db.workSources().linksOf(home.source, home.seriesId).mapNotNull { db.subscriptions().get(it.source, it.seriesId) }.filter { it.kind == SubscriptionKind.SERIES }
}

/**
 * Before the source [leaving] is taken out of a work of which [left] stay: when it was the only one followed, the first of them that can be is followed too, with
 * its settings and groups; always-archive starts anew, as it takes only what comes after it was set, so the work goes on being followed. Its entries come with the next round, which posts nothing of a follow it reads for the first time.
 */
internal suspend fun keepFollowed(db: TybaDatabase, leaving: WorkKey, left: List<WorkSource>, now: Long) {
    val follow = db.subscriptions().get(leaving.source, leaving.seriesId)?.takeIf { it.kind == SubscriptionKind.SERIES } ?: return
    if (left.any { db.subscriptions().get(it.source, it.seriesId) != null }) return
    val next = left.firstOrNull { canFollow(it.source) } ?: return
    val row = Subscription(next.source, next.seriesId, next.name, url = next.url, avatar = next.poster, addedAtMillis = now, kind = SubscriptionKind.SERIES, notify = follow.notify, showInInbox = follow.showInInbox, showInUpcoming = follow.showInUpcoming, alwaysArchiveSinceMillis = follow.alwaysArchiveSinceMillis?.let { now })
    db.subscriptions().insertIgnore(listOf(row))
    rememberUrlId(db, { now }, row.memberKey, row.url)
    InboxRecorder(db).followed(next.source, next.seriesId)
    db.groups().addMembers(db.groups().listMembers().filter { it.source == leaving.source && it.creatorId == leaving.seriesId }.map { GroupMember(it.groupId, next.source, next.seriesId) })
}
