package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.compareTo
import kotlinx.serialization.Serializable

/** One row's latest change as it travels to a peer. */
@Serializable
public data class Change(
    val table: String,
    val pk: String,
    val ts: Long,
    val device: String,
    val deleted: Boolean,
    val row: String? = null,
    /** The sender's log position of this change. A parent sent ahead of its rows has one past its page's `upTo`, which is what the receiver keeps as its cursor. */
    val seq: Long = 0,
)

/** What [SyncStore.apply] did with a batch. */
public data class Applied(
    val applied: Int,
    val skipped: Int,
    val rejected: Int,
    val orphansRemoved: Int,
    // why: the lowest seq among changes rejected for a timestamp over a day ahead of this clock, so the cursor can stop before it; null when none
    val clockAheadSeq: Long? = null,
    /**
     * Changes that wait on a page that is not the last: a row whose parent is not here, and the deletion of a row that merges by name.
     * Not written, to be applied again with the next page.
     */
    val held: List<Change> = emptyList(),
)

/** A synced row: its table and its primary key as a JSON array. */
public data class RowKey(val table: String, val pk: String)

/**
 * A row this device could not tell was deleted elsewhere after its [type] was off past the tombstone lifetime (docs/library.md): kept here and not
 * sent until the user restores or deletes it. [device] wrote it last (this device's id, or a third device's); [label] names it for the list.
 * A row about something of a [source] says so for the content gate, with the [rating] it stores and the channel or series it is of ([refId]); one a person made, such as a group, has none.
 */
public data class ReviewRow(val type: SyncType, val key: RowKey, val device: String, val label: String, val source: String? = null, val rating: ContentRating? = null, val refId: String? = null)

public const val TOMBSTONE_MAX_AGE_MILLIS: Long = 90L * 24 * 60 * 60 * 1000
