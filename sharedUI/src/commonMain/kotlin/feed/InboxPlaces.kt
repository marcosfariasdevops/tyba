package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxListing

/**
 * The order of the Inbox's cards: newest first, but a work whose entry is marked seen or opened from the list keeps its place, with the works that
 * hold a copy of that entry, or the check of another work would slide under the pointer (docs/ui.md). A newer entry still brings it up, and an undo finds it where it was. A listing under
 * another filter starts over, since the times held came from entries it may leave out. Used from the main thread alone.
 */
internal class InboxPlaces {
    private val held = HashMap<InboxGroupKey, Long>()
    private var times = emptyMap<InboxGroupKey, Long>()
    private var filter: InboxFilter? = null

    /** Keeps the works of [keys] at the places the last listing gave them; call before their entry leaves. */
    fun hold(keys: Set<InboxGroupKey>) {
        for (key in keys) times[key]?.let { held[key] = it }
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
