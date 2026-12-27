package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.AckToken
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * What the rows of the Feed's Inbox read and do over [inbox] (docs/ui.md), within what [view] lets the list show and at the [places] of its cards; the work
 * runs in [scope]. None of it writes the finished state.
 */
internal class InboxActs(private val inbox: InboxRepository, private val view: InboxView, private val places: InboxPlaces, private val scope: CoroutineScope) {
    /** The pending entries of one group under the filter: reading order in a series, newest first of a publisher. */
    fun entries(key: InboxGroupKey): Flow<List<InboxEvent>> = view.entries(key)

    /** Acknowledges the one entry [event] that was opened; the others of its group stay pending. */
    fun opened(event: InboxEvent) {
        scope.launch {
            // why: the history the opened entry writes later resolves its copies too, in whatever work they are
            places.hold(inbox.groupsOf(event))
            inbox.acknowledge(setOf(event.entryKey), InboxAckOrigin.OPEN)
        }
    }

    /** Marks the one entry [event] seen, then hands [done] what undoes it. */
    fun markSeen(event: InboxEvent, done: suspend (AckToken) -> Unit) {
        scope.launch {
            places.hold(inbox.groupsOf(event))
            done(inbox.acknowledge(setOf(event.entryKey), InboxAckOrigin.MARK_SEEN))
        }
    }

    /** Marks seen the entries of [keys] that pass the filter, or only those older than [olderThanMillis], then hands [done] what undoes it. */
    fun markGroupsSeen(keys: Set<InboxGroupKey>, olderThanMillis: Long? = null, done: suspend (AckToken) -> Unit) {
        scope.launch { done(view.acknowledge(keys, olderThanMillis)) }
    }

    /** Brings back what [token] marked seen. */
    // why: suspends in the caller's scope, since the snackbar that offers it outlives the screen
    suspend fun undo(token: AckToken) = inbox.undo(token)
}
