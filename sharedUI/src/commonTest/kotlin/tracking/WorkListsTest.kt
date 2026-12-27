package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ListMark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** docs/library.md: what My lists makes of the tags of the saved works and of the marks kept beside them. */
class WorkListsTest {
    private fun work(id: String, at: Long, vararg lists: String) = TrackedWork("x", id, ContentType.VIDEO, id, addedAtMillis = 1, updatedAtMillis = at).withTags(lists.toList())

    private val works = listOf(work("a", 1, "Cozy"), work("b", 4, "Cozy", "films"), work("c", 3, "Cozy"), work("d", 2, "Cozy"))

    private val marks = mapOf("Cozy" to ListMark(pinned = true, madeAtMillis = 1), "Later" to ListMark(madeAtMillis = 9))

    @Test fun aListHasItsWorksTheLastChangedFirstAndThreeOfTheirCovers() {
        val cozy = handLists(works, works, marks).first { it.name == "Cozy" }
        assertEquals(listOf("b", "c", "d", "a"), cozy.works.map { it.seriesId })
        assertEquals(listOf("b", "c", "d"), cozy.covers.map { it.seriesId })
        assertEquals(4, cozy.count)
        assertEquals(4, cozy.changedAtMillis)
        assertTrue(cozy.pinned)
        assertEquals("HAND:Cozy", cozy.id)
    }

    @Test fun theOrdersAreByChangeByNameAndBySize() {
        val lists = handLists(works, works, marks)
        assertEquals(listOf("Later", "Cozy", "films"), lists.inOrder(ListSort.CHANGED).map { it.name })
        assertEquals(listOf("Cozy", "films", "Later"), lists.inOrder(ListSort.NAME).map { it.name })
        assertEquals(listOf("Cozy", "films", "Later"), lists.inOrder(ListSort.SIZE).map { it.name })
    }

    @Test fun theSearchLooksInTheNamesAlone() {
        val lists = handLists(works, works, marks + ("Ação e aventura" to ListMark()))
        assertEquals(listOf("Ação e aventura"), lists.named("acao").map { it.name })
        assertEquals(lists, lists.named(" "))
        assertEquals(emptyList(), lists.named("harbor"))
    }

    @Test fun aHiddenWorkIsInNoCountAndNoCoverAndAListOfHiddenWorksIsNotTold() {
        val state = TrackingUiState(rows = works + work("e", 8, "Cozy", "Night"), ratings = mapOf(SubKey("x", "e") to ContentRating.PORNOGRAPHIC), marks = mapOf("Night" to ListMark(pinned = true)))
        val lists = state.lists(ContentGate(max = ContentRating.SUGGESTIVE)).orEmpty()
        assertEquals(listOf("Cozy", "films"), lists.map { it.name })
        assertEquals(4, lists.first().count)
        assertFalse(lists.first().works.any { it.seriesId == "e" })
        assertTrue(state.hasList("Night"))
        assertFalse(state.hasList("night"))
    }

    @Test fun thereAreNoListsToTellOfUntilTheWorksAreKnown() {
        assertNull(TrackingUiState(marks = marks).lists(ContentGate()))
        assertEquals(listOf("Cozy", "Later"), TrackingUiState(rows = emptyList(), marks = marks).lists(ContentGate())?.map { it.name })
    }
}
