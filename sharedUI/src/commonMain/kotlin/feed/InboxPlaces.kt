package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxListing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.groupKey

/**
 * The order of the Inbox's cards: newest first, but a work whose entry is marked seen or opened from the list keeps its place, or the check of
 * another work would slide under the pointer (docs/ui.md). A newer entry still brings it up, and an undo finds it where it was. A listing under
 * another filter starts over, since the times held came from entries it may leave out. Used from the main thread alone.
 */
internal class InboxPlaces {
    private val held = HashMap<InboxGroupKey, Long>()
    private var times = emptyMap<InboxGroupKey, Long>()
    private var filter: InboxFilter? = null

    /** Keeps the work of [event] at the place the last listing gave it; call before the entry leaves. */
    fun hold(event: InboxEvent) {
        val key = event.groupKey
        times[key]?.let { held[key] = it }
    }

    /** Lets every work go to its own place, for a list that comes on screen anew. */
    fun clear() = held.clear()

    fun ordered(listing: InboxListing): List<InboxGroup> {
        if (listing.filter != filter) clear()
        filter = listing.filter
        times = listing.groups.associate { it.key to maxOf(it.newestAtMillis, held[it.key] ?: Long.MIN_VALUE) }
        // why: the key settles a tie, so two works of the same time never swap when one of them is held
        return listing.groups.sortedWith(compareByDescending<InboxGroup> { times.getValue(it.key) }.thenBy { it.key.id })
    }
}
