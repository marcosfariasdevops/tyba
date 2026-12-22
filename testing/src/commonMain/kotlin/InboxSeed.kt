package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent

/** This item as a pending Inbox event of the follow it came from, first seen when it was fetched. */
public fun FeedItem.pendingEvent(): InboxEvent = InboxEvent(
    source = source,
    itemId = itemId,
    creatorId = creatorId,
    creatorName = creatorName,
    type = type,
    title = title,
    url = url,
    thumbnail = thumbnail,
    publishedAtMillis = publishedAtMillis,
    entry = entry,
    contentRating = contentRating,
    kind = kind,
    entryKey = "$source:$itemId",
    subSource = source,
    subCreatorId = creatorId,
    generation = 0,
    firstSeenAtMillis = fetchedAtMillis,
    discovery = if (publishedAtMillis == null) InboxDiscovery.UNDATED else InboxDiscovery.DATED,
)

/** Stores [items] in the feed and, pending, in the Inbox of their follows, as the refresh round that found them would. */
public suspend fun TestGraph.publish(items: List<FeedItem>) {
    db.feed().upsertAll(items)
    db.followStates().upsertAll(items.map { it.source to it.creatorId }.distinct().map { (source, creatorId) -> FollowState(source, creatorId, baselineComplete = true, baselineAtMillis = 0) })
    db.inbox().insertIgnore(items.map { it.pendingEvent() })
}
