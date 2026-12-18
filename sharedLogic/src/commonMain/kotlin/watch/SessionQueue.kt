package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import kotlinx.serialization.Serializable

/** One media reference in the shared session queue; no content, history or personal queue rows travel. */
@Serializable
public data class SessionQueueEntry(
    val id: Long,
    val item: WireItem,
    /** Participant id that added it (the proposer when the host accepted a suggestion). */
    val addedBy: String,
    /** Participant id to probe outcome: absent = not probed yet, null = can load, a failure = cannot load. */
    val availability: Map<String, LoadFailure?> = emptyMap(),
)

/** A guest's proposed queue item waiting for the host to accept or reject it. */
@Serializable
public data class QueueSuggestion(
    val id: Long,
    val item: WireItem,
    val suggestedBy: String,
    val availability: Map<String, LoadFailure?> = emptyMap(),
)

/** What the host set after the last item ends. */
@Serializable
public enum class SessionRepeat { OFF, ITEM, QUEUE }

/** Whether [this] is a media type the shared queue can hold. */
public val ContentType.isSessionQueueable: Boolean
    get() = this == ContentType.VIDEO || this == ContentType.MUSIC || this == ContentType.LIVE || this == ContentType.COMIC || this == ContentType.BOOK

public fun sameQueueItem(a: WireItem?, b: WireItem?): Boolean = a != null && b != null && a.source == b.source && a.itemId == b.itemId && a.type == b.type

/** The entry the session is currently playing, if it is in the queue. */
public val SessionState.currentQueueEntry: SessionQueueEntry?
    get() = queue.firstOrNull { it.id == currentQueueId }

/** Selects the existing queue entry for [item] or inserts it right after the current entry. */
internal fun SessionState.openQueueItem(item: WireItem, sender: String): SessionState {
    val existing = queue.firstOrNull { sameQueueItem(it.item, item) }
    if (existing != null) return copy(currentQueueId = existing.id)
    val id = nextQueueId
    val entry = SessionQueueEntry(id = id, item = item, addedBy = sender)
    val at = currentQueueId?.let { current -> queue.indexOfFirst { it.id == current }.takeIf { it >= 0 }?.plus(1) } ?: queue.size
    val next = queue.toMutableList().apply { add(at.coerceIn(0, size), entry) }
    return copy(queue = next, currentQueueId = id, nextQueueId = id + 1)
}

/** Updates the current queue entry to [item] for a chapter turn, or opens it when it is another entry. */
internal fun SessionState.turnQueueItem(item: WireItem, sender: String): SessionState {
    val existing = queue.firstOrNull { sameQueueItem(it.item, item) }
    if (existing != null) return copy(currentQueueId = existing.id)
    val current = queue.firstOrNull { it.id == currentQueueId }
        ?: return openQueueItem(item, sender)
    return copy(queue = queue.map { if (it.id == current.id) it.copy(item = item, availability = emptyMap()) else it })
}

/** Records a participant's probe for a queue entry or suggestion. */
internal fun SessionState.withAvailability(participantId: String, entryId: Long, failure: LoadFailure?): SessionState {
    if (participants.none { it.id == participantId }) return this
    val entry = queue.firstOrNull { it.id == entryId }
    if (entry != null) {
        if (entry.availability.containsKey(participantId) && entry.availability[participantId] == failure) return this
        return copy(
            revision = revision + 1,
            queue = queue.map {
                if (it.id == entryId) it.copy(availability = it.availability + (participantId to failure)) else it
            },
        )
    }
    val suggestion = suggestions.firstOrNull { it.id == entryId } ?: return this
    if (suggestion.availability.containsKey(participantId) && suggestion.availability[participantId] == failure) return this
    return copy(
        revision = revision + 1,
        suggestions = suggestions.map {
            if (it.id == entryId) it.copy(availability = it.availability + (participantId to failure)) else it
        },
    )
}

/** The new full queue order after moving [id] by [delta] positions, or null when it cannot move that way. */
public fun List<SessionQueueEntry>.movedQueueOrder(id: Long, delta: Int): List<Long>? {
    val ids = map { it.id }.toMutableList()
    val at = ids.indexOf(id)
    val to = at + delta
    if (at < 0 || to !in ids.indices) return null
    ids.removeAt(at)
    ids.add(to, id)
    return ids
}
