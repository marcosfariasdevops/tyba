package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.AckToken
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

/**
 * What the rows of the Feed's Inbox read and do over [inbox] (docs/ui.md), within what [filter] lets the list show; the work runs in [scope].
 * None of it writes the finished state.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class InboxActs(private val inbox: InboxRepository, private val scope: CoroutineScope, private val filter: Flow<InboxFilter>) {
    /** The pending entries of one group under the filter, read while it is open. */
    fun entries(key: InboxGroupKey): Flow<List<InboxEvent>> = filter.flatMapLatest { inbox.entries(key, it) }

    /** Acknowledges the one entry [event] that was opened; the others of its group stay pending. */
    fun opened(event: InboxEvent) {
        scope.launch { inbox.acknowledge(setOf(event.entryKey), InboxAckOrigin.OPEN) }
    }

    /** Hands [open] the first pending entry of [key] in the work's order: reading order in a series, the oldest of a publisher. */
    fun openFirst(key: InboxGroupKey, open: (InboxEvent) -> Unit) {
        scope.launch {
            val pending = entries(key).first()
            val next = if (key is InboxGroupKey.Series) pending.firstOrNull() else pending.lastOrNull()
            next?.let(open)
        }
    }

    /** Marks the one entry [event] seen, then hands [done] what undoes it. */
    fun markSeen(event: InboxEvent, done: suspend (AckToken) -> Unit) {
        scope.launch { done(inbox.acknowledge(setOf(event.entryKey), InboxAckOrigin.MARK_SEEN)) }
    }

    /** Marks seen the entries of [keys] that pass the filter, or only those older than [olderThanMillis], then hands [done] what undoes it. */
    fun markGroupsSeen(keys: Set<InboxGroupKey>, olderThanMillis: Long? = null, done: suspend (AckToken) -> Unit) {
        scope.launch { done(inbox.acknowledgeAll(keys, olderThanMillis, filter.first())) }
    }

    /** Brings back what [token] marked seen. */
    // why: suspends in the caller's scope, since the snackbar that offers it outlives the screen
    suspend fun undo(token: AckToken) = inbox.undo(token)
}
