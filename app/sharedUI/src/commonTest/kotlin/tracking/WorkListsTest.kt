package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ListMark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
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

    private fun view(id: String, name: String, vararg facets: ViewFacet, sort: TrackSort = TrackSort.UPDATED) = SavedView(id, name, ViewQuery(facets.toList(), sort = sort.name))

    private fun tag(name: String) = ViewFacet(FacetKind.WORK_TAG.name, name)

    private val open = ContentGate(max = ContentRating.PORNOGRAPHIC)

    @Test fun aSavedViewIsAListByRulesOfWhatItFindsInItsOwnOrder() {
        val state = TrackingUiState(rows = works, marks = marks, views = listOf(view("v", "Calm", tag("Cozy"), sort = TrackSort.TITLE), view("w", "Every work")), pinnedRules = setOf("v"))
        val lists = state.allLists(open).orEmpty()
        assertEquals(listOf("HAND:Cozy", "HAND:films", "HAND:Later", "RULES:v", "RULES:w"), lists.map { it.id })
        val calm = lists.first { it.key == "v" }
        assertEquals(listOf("a", "b", "c", "d"), calm.works.map { it.seriesId })
        assertTrue(calm.pinned)
        assertEquals(4, calm.changedAtMillis)
        assertEquals(state.lists(open)?.map { it.id }, listOf("HAND:Cozy", "HAND:films", "HAND:Later"), "a work is put in hand-made lists alone")
    }

    @Test fun aListByRulesThisDeviceCannotShowHoldsNoWork() {
        val state = TrackingUiState(rows = works, views = listOf(view("v", "Lost", tag("Gone")), view("n", "Newer", ViewFacet("MOOD", "calm"))))
        val lists = state.allLists(open).orEmpty().filter { it.kind == WorkListKind.RULES }
        assertEquals(listOf(true, true), lists.map { it.blocked })
        assertEquals(listOf(0, 0), lists.map { it.count })
    }

    @Test fun aListByRulesOfHiddenWorksAloneIsNotTold() {
        val state = TrackingUiState(rows = works + work("e", 8, "Night"), ratings = mapOf(SubKey("x", "e") to ContentRating.PORNOGRAPHIC), views = listOf(view("v", "Late", tag("Night")), view("w", "Every work")))
        val lists = state.allLists(ContentGate(max = ContentRating.SUGGESTIVE)).orEmpty().filter { it.kind == WorkListKind.RULES }
        assertEquals(listOf("Every work"), lists.map { it.name })
        assertEquals(4, lists.single().count)
    }

    @Test fun aReadyMadeListIsLeftOutOnceAViewAsksTheSame() {
        val state = TrackingUiState(rows = works.map { it.copy(score = 90) })
        val ready = state.readyMadeLists(open).map { "Best" to it }
        assertEquals(listOf("READY:TOP_RATED/80"), state.allLists(open, ready).orEmpty().filter { it.kind == WorkListKind.READY }.map { it.id })
        val best = ready.single().second
        val saved = state.copy(views = listOf(SavedView("v", "My best", best.query))).allLists(open, ready).orEmpty()
        assertEquals(listOf("RULES:v"), saved.filter { it.kind != WorkListKind.HAND }.map { it.id })
        assertEquals(best.works, saved.last().works)
    }

    @Test fun theChipsSplitTheListsByWhatFillsThem() {
        val lists = TrackingUiState(rows = works.map { it.copy(score = 90) }, views = listOf(view("w", "Every work"))).let { it.allLists(open, it.readyMadeLists(open).map { r -> "Best" to r }) }.orEmpty()
        assertEquals(lists, lists.filledBy(ListFilter.ALL))
        assertEquals(setOf(WorkListKind.HAND), lists.filledBy(ListFilter.HAND).map { it.kind }.toSet())
        assertEquals(setOf(WorkListKind.RULES, WorkListKind.READY), lists.filledBy(ListFilter.RULES).map { it.kind }.toSet())
        val hand = lists.filledBy(ListFilter.HAND)
        assertEquals(hand, hand.filledBy(ListFilter.RULES), "with one kind of list there is nothing to choose")
    }

    @Test fun aListByRulesOfAnEmptyListIsEmptyAndNotLost() {
        val later = TrackingUiState(rows = works, marks = marks, views = listOf(view("v", "Soon", tag("Later")))).allLists(open).orEmpty().first { it.key == "v" }
        assertFalse(later.blocked)
        assertEquals(0, later.count)
    }
}
