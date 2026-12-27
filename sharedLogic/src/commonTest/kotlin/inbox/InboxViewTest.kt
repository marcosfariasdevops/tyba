package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.defaultDispatcher
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** One screen's Inbox: how often it reads the pending events as its filter changes, and what it marks seen (docs/library.md). */
class InboxViewTest {
    private val reads = MutableStateFlow(0)

    /** The Inbox of this graph, counting its reads of every pending copy. */
    private fun TestGraph.counted() = RoomInboxRepository(db, get(), prefs, scope, defaultDispatcher, { INBOX_START + INBOX_DAY }) { rules ->
        reads.update { it + 1 }
        pendingCopiesNow(db, rules)
    }

    private fun <T> Flow<List<T>>.held(scope: CoroutineScope): StateFlow<List<T>?> = stateIn(scope, SharingStarted.Eagerly, null)

    private fun List<InboxGroup>?.entries() = orEmpty().sumOf { it.pendingCount }

    // why: the Feed's filter waits for a pause in typing, which each group opened under a search would wait for again
    @Test fun readsItsFilterOnceForEveryOpenGroup() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        val follows = listOf("c1", "c2", "c3")
        follows.forEach { lib.follow("rss", it) }
        lib.db.inbox().insertIgnore(follows.map { inboxEvent("moon-$it", subCreatorId = it, title = "Moon") })
        val started = MutableStateFlow(0)
        val view = lib.inbox.view(MutableStateFlow(InboxFilter(text = "moon")).onStart { started.update { it + 1 } })
        view.groups.held(backgroundScope).first { it?.size == 3 }

        for (id in follows) {
            assertEquals(listOf("moon-$id"), view.entries(InboxGroupKey.Publisher("rss", id)).held(backgroundScope).first { it != null }.orEmpty().map { it.itemId })
        }

        assertEquals(1, started.value)
    }

    @Test fun typingAndPickingReadManyPendingEntriesOnce() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        val follows = (0 until 20).map { "c$it" }
        follows.forEach { lib.follow("rss", it) }
        // why: 101 has no factor in common with the 20 follows, so the found entries are spread over the groups
        lib.db.inbox().insertIgnore((0 until 5_000).map { inboxEvent("v$it", subCreatorId = "c${it % 20}", title = if (it % 101 == 0) "Moon $it" else "Title $it") })
        val filter = MutableStateFlow(InboxFilter(text = "m"))
        val view = lib.counted().view(filter)
        val groups = view.groups.held(backgroundScope)
        val open: Map<String, StateFlow<List<InboxEvent>?>> = follows.take(3).associateWith { view.entries(InboxGroupKey.Publisher("rss", it)).held(backgroundScope) }

        for (typed in listOf("mo", "moo", "moon")) filter.value = InboxFilter(text = typed)

        assertEquals(20, groups.first { it.entries() == 50 }?.size)
        assertEquals(setOf("v0", "v2020", "v4040"), open.getValue("c0").first { it?.size == 3 }.orEmpty().map { it.itemId }.toSet())
        filter.value = InboxFilter(text = "moon", excludedFollows = setOf(SubKey("rss", "c0")))
        groups.first { it.entries() == 47 }
        open.getValue("c0").first { it?.isEmpty() == true }
        assertEquals(1, reads.value)

        lib.inbox.acknowledge(setOf("rss:v101"), InboxAckOrigin.MARK_SEEN)
        groups.first { it.entries() == 46 }
        open.getValue("c1").first { it?.size == 2 }
        assertEquals(2, reads.value)
    }

    @Test fun marksTheEntriesOfTheFilterItListedLast() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(listOf(inboxEvent("sun", title = "Sun rise"), inboxEvent("moon", title = "Moon rise")))
        val filter = MutableStateFlow(InboxFilter(text = "moon"))
        val view = lib.inbox.view(filter)
        val listed = view.groups.first()

        filter.value = InboxFilter(text = "rise")

        assertEquals(1, view.acknowledge(listed.mapTo(HashSet()) { it.key }).entries)
        assertEquals(listOf("sun"), lib.inbox.entries(listed.single().key).first().map { it.itemId })
    }

    @Test fun namesTheFilterThatListedItsGroups() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(listOf(inboxEvent("sun", title = "Sun")))
        val filter = MutableStateFlow(InboxFilter())
        val listing = lib.inbox.view(filter).listing.stateIn(backgroundScope, SharingStarted.Eagerly, null)
        val all = listing.first { it?.groups?.size == 1 }
        assertEquals(InboxFilter(), all?.filter)

        // why: it lists the same group, and is another listing all the same
        filter.value = InboxFilter(text = "sun")

        assertEquals(all?.copy(filter = InboxFilter(text = "sun")), listing.first { it?.filter?.text == "sun" })
        assertEquals(all?.groups?.single()?.key, lib.db.inbox().list().single().groupKey)
    }

    @Test fun switchesBetweenAFilterAndNone() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(listOf(inboxEvent("sun", title = "Sun"), inboxEvent("moon", title = "Moon")))
        val filter = MutableStateFlow(InboxFilter())
        val view = lib.inbox.view(filter)
        val groups = view.groups.held(backgroundScope)

        groups.first { it.entries() == 2 }
        filter.value = InboxFilter(text = "moon")
        groups.first { it.entries() == 1 }
        filter.value = InboxFilter(text = "mars")
        assertTrue(groups.first { it?.isEmpty() == true }.orEmpty().isEmpty())
        filter.value = InboxFilter()
        groups.first { it.entries() == 2 }
    }
}
