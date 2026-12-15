package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry

/** Played entries kept above the pointer; the oldest are trimmed when advancing. */
public const val MAX_PLAYED: Int = 50

/** Index of the pointer row, or -1 when nothing has been played from the queue yet. */
public fun List<QueueEntry>.pointerIndex(): Int = indexOfFirst { it.current }

public fun List<QueueEntry>.played(): List<QueueEntry> = take(pointerIndex().coerceAtLeast(0))

public fun List<QueueEntry>.upNext(): List<QueueEntry> = drop(pointerIndex() + 1)

/** What an enqueue or play-next did, so the UI can say it. */
public enum class QueueOutcome {
    /** A new row, or a played one moved back to up next. */
    Added,

    /** Already up next; nothing changed. */
    AlreadyQueued,

    /** An up-next row moved to right after the pointer. */
    MovedNext,

    /** Already right after the pointer; nothing changed. */
    AlreadyNext,
}

/** [previousIndex] is where an existing row sat before it moved, for undo; [upNextWasEmpty] tells a play next on an empty queue from a real jump. */
public data class QueueResult(val outcome: QueueOutcome, val previousIndex: Int? = null, val upNextWasEmpty: Boolean = false)
