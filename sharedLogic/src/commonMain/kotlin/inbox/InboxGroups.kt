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
    .map { it to gate.visibility(it.source, it.contentRating) }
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
