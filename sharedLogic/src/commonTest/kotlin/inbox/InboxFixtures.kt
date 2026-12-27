package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

internal const val INBOX_START: Long = 1_800_000_000_000L
internal const val INBOX_HOUR: Long = 3_600_000L
internal const val INBOX_DAY: Long = 24 * INBOX_HOUR

internal fun inboxEvent(
    id: String,
    source: String = "rss",
    subSource: String = source,
    subCreatorId: String = "c1",
    generation: Int = 0,
    creatorName: String = "C1",
    title: String = id,
    publishedAtMillis: Long? = null,
    firstSeenAtMillis: Long = INBOX_START,
    entry: EntryRef? = null,
    entryKey: String = "$source:$id",
    ackAtMillis: Long? = null,
    ackOrigin: InboxAckOrigin? = null,
    contentRating: ContentRating? = null,
): InboxEvent = InboxEvent(
    source = source,
    itemId = id,
    creatorId = subCreatorId,
    creatorName = creatorName,
    type = if (entry != null) ContentType.COMIC else ContentType.VIDEO,
    title = title,
    url = "https://x/$id",
    publishedAtMillis = publishedAtMillis,
    entry = entry,
    contentRating = contentRating,
    entryKey = entryKey,
    subSource = subSource,
    subCreatorId = subCreatorId,
    generation = generation,
    firstSeenAtMillis = firstSeenAtMillis,
    discovery = if (publishedAtMillis == null) InboxDiscovery.UNDATED else InboxDiscovery.DATED,
    ackAtMillis = ackAtMillis,
    ackOrigin = ackOrigin,
)

internal fun chapterEvent(
    number: Double,
    id: String,
    publishedAtMillis: Long,
    firstSeenAtMillis: Long = INBOX_START,
): InboxEvent = inboxEvent(
    id = id,
    source = "manga",
    subSource = "manga",
    subCreatorId = "show",
    creatorName = "Show",
    title = "Ch. $number",
    publishedAtMillis = publishedAtMillis,
    firstSeenAtMillis = firstSeenAtMillis,
    entry = EntryRef("series-1", "Show", sectionId = "s1", section = 1, number = number),
    entryKey = "manga:series-1:s1/1:$number",
)

internal suspend fun TestGraph.follow(source: String, creatorId: String, generation: Int = 0, name: String = creatorId) {
    db.subscriptions().upsert(Subscription(source, creatorId, name))
    db.followStates().upsert(FollowState(source, creatorId, generation = generation, baselineComplete = true, baselineAtMillis = INBOX_START))
}
