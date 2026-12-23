package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxListing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import kotlin.test.Test
import kotlin.test.assertEquals

/** The order of the Inbox's cards while entries are marked, undone and published (docs/ui.md). */
class InboxPlacesTest {
    private val places = InboxPlaces()

    /** The order of the works [newest] names, each with the time of its newest entry. */
    private fun order(vararg newest: Pair<String, Long>, filter: InboxFilter = InboxFilter()): List<String> = places
        .ordered(InboxListing(filter, newest.map { (name, at) -> InboxGroup(InboxGroupKey.Publisher("rss", name), name, 1, at, at) }))
        .map { it.title }

    private fun mark(name: String, entry: EntryRef? = null) = places.hold(
        InboxEvent(
            source = "rss",
            itemId = "i",
            creatorId = name,
            creatorName = name,
            type = ContentType.VIDEO,
            title = "",
            url = "",
            entry = entry,
            entryKey = "rss:i",
            subSource = "rss",
            subCreatorId = name,
            generation = 0,
            firstSeenAtMillis = 0,
            discovery = InboxDiscovery.DATED,
        ),
    )

    @Test fun onlyAMarkedWorkKeepsItsPlace() {
        assertEquals(listOf("a", "b"), order("a" to 9, "b" to 5))
        assertEquals(listOf("b", "a"), order("a" to 1, "b" to 5), "nobody marked it, as when the content gate or a rule hides its newest entry")

        mark("b")

        assertEquals(listOf("b", "a"), order("a" to 1, "b" to 0))
    }

    @Test fun aNewerEntryBringsAWorkUp() {
        order("a" to 9, "b" to 5, "c" to 3)
        mark("b")
        assertEquals(listOf("a", "b", "c"), order("a" to 9, "b" to 1, "c" to 3))
        assertEquals(listOf("c", "a", "b"), order("a" to 9, "b" to 1, "c" to 10))
        assertEquals(listOf("b", "c", "a"), order("a" to 9, "b" to 11, "c" to 10))
    }

    @Test fun aClearedWorkComesBackWhereItWas() {
        order("a" to 9, "b" to 5)
        mark("a")
        order("b" to 5)
        assertEquals(listOf("a", "b"), order("a" to 1, "b" to 5))
    }

    @Test fun anotherFilterAndAFreshListStartOver() {
        order("a" to 9, "b" to 5)
        mark("a")
        assertEquals(listOf("b", "a"), order("a" to 1, "b" to 5, filter = InboxFilter(text = "x")))
        assertEquals(listOf("b", "a"), order("a" to 1, "b" to 5))

        order("a" to 9, "b" to 5)
        mark("a")
        places.clear()
        assertEquals(listOf("b", "a"), order("a" to 1, "b" to 5))
    }

    @Test fun worksOfTheSameTimeDoNotSwap() {
        assertEquals(listOf("a", "b", "c"), order("a" to 5, "b" to 5, "c" to 5))
        mark("a")
        assertEquals(listOf("a", "b", "c"), order("b" to 5, "c" to 5, "a" to 1))
        mark("b")
        assertEquals(listOf("a", "b", "c"), order("c" to 5, "a" to 1, "b" to 1))
    }

    @Test fun anEntryOfASeriesHoldsItsWorkNotItsChannel() {
        val saga = InboxGroup(InboxGroupKey.Series(WorkKey("rss", "saga")), "saga", 1, 9, 9)
        val channel = InboxGroup(InboxGroupKey.Publisher("rss", "a"), "a", 1, 5, 5)
        places.ordered(InboxListing(InboxFilter(), listOf(saga, channel)))
        mark("a", EntryRef("saga", "The Saga"))
        val after = places.ordered(InboxListing(InboxFilter(), listOf(channel, saga.copy(newestAtMillis = 1))))
        assertEquals(listOf("saga", "a"), after.map { it.title })
    }
}
