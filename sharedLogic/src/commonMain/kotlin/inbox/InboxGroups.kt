package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxGroupRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey

/**
 * The pending groups of [parts] under [gate], newest event first, then key. A part the gate hides counts nowhere, so a group with only
 * such parts is left out; a blurred part counts. The title comes from a part that shows while there is one.
 */
internal fun inboxGroups(parts: List<InboxGroupRow>, gate: ContentGate): List<InboxGroup> = parts
    .map { it to gate.visibility(it.source, it.contentRating, it.creatorId, stored = true) }
    .filter { (_, visibility) -> visibility != ContentVisibility.HIDE }
    .groupBy { (part, _) -> part.groupKey() }
    .map { (key, kept) ->
        val shown = kept.filter { (_, visibility) -> visibility == ContentVisibility.SHOW }
        InboxGroup(
            key = key,
            title = shown.ifEmpty { kept }.maxOf { (part, _) -> part.title },
            pendingCount = kept.sumOf { (part, _) -> part.pendingCount },
            newestAtMillis = kept.maxOf { (part, _) -> part.newestAtMillis },
            oldestPendingAtMillis = kept.minOf { (part, _) -> part.oldestPendingAtMillis },
            follows = kept.mapTo(HashSet()) { (part, _) -> SubKey(part.subSource, part.subCreatorId) },
            contentTypes = kept.mapTo(HashSet()) { (part, _) -> part.type },
            families = kept.mapTo(HashSet()) { (part, _) -> part.type.feedKind(part.videoSeries) },
            visibility = if (shown.isEmpty()) ContentVisibility.BLUR else ContentVisibility.SHOW,
        )
    }
    .sortedWith(compareByDescending<InboxGroup> { it.newestAtMillis }.thenBy { it.key.orderKey() })

/** What the Inbox holds of one follow: how many entries are [pending], and whether one of them is a live stream published not long ago ([live]). */
public data class FollowNews(val pending: Int, val live: Boolean = false)

// why: no source says when a stream ended, so one that is older than most broadcasts last counts as a plain entry again
internal const val LIVE_NEWS_MILLIS: Long = 12L * 60 * 60 * 1000

/** What is [pending] of one follow at any time: [streams] are the event times of its live streams, which count as live for a while only. */
internal data class FollowPending(val pending: Int, val streams: List<Long>) {
    fun at(now: Long): FollowNews = FollowNews(pending, streams.any { now - it in 0..LIVE_NEWS_MILLIS })

    /** The next time after [now] at which a stream starts or stops being live; null when none does. */
    fun changesAfter(now: Long): Long? = streams.flatMap { listOf(it, it + LIVE_NEWS_MILLIS + 1) }.filter { it > now }.minOrNull()
}

/** What [parts] hold of each follow under [gate]; the entries the gate hides count nowhere, as in [inboxGroups]. */
internal fun followsPending(parts: List<InboxGroupRow>, gate: ContentGate): Map<SubKey, FollowPending> = parts
    .filter { gate.visibility(it.source, it.contentRating, it.creatorId, stored = true) != ContentVisibility.HIDE }
    .groupBy { SubKey(it.subSource, it.subCreatorId) }
    .mapValues { (_, own) -> FollowPending(own.sumOf { it.pendingCount }, own.flatMap { it.streams }) }

// why: the newest alone can be a stream scheduled ahead, which would hide the one that already runs
private val InboxGroupRow.streams: List<Long> get() = streamTimes?.split(',')?.map { it.toLong() }.orEmpty()

/** Whose entries these are, where the follow is of a creator of the entries' own source. */
internal val InboxGroupRow.creatorId: String? get() = subCreatorId.takeIf { subSource == source }

/** The group this event is listed in. */
public val InboxEvent.groupKey: InboxGroupKey
    get() = entry?.let { InboxGroupKey.Series(WorkKey(source, it.seriesId)) } ?: InboxGroupKey.Publisher(subSource, subCreatorId)

/** The group this part belongs to. */
internal fun InboxGroupRow.groupKey(): InboxGroupKey = if (isSeries != 0) {
    InboxGroupKey.Series(WorkKey(groupSource, groupKeyId))
} else {
    InboxGroupKey.Publisher(groupSource, groupKeyId)
}

private fun InboxGroupKey.orderKey(): String = when (this) {
    is InboxGroupKey.Series -> "series:${work.source}:${work.seriesId}"
    is InboxGroupKey.Publisher -> "publisher:$subSource:$subCreatorId"
}
