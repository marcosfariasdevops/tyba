package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the rows a list holds offer to its filters, and what a pick leaves of them. */
class FacetRowsTest {
    private val either = FacetCapabilities(exclude = true)
    private val comics = familyFacet(FeedKind.COMICS)
    private val videos = familyFacet(FeedKind.VIDEOS)

    private fun source(id: String) = FacetValue(FacetKind.SOURCE, id)

    private val rows = FacetRows(listOf("a" to comics, "b" to videos, "a" to videos)) { (from, media) -> listOf(media, source(from)) }

    @Test fun aFacetThatWouldKeepEveryRowIsNotOffered() {
        val one = FacetRows(listOf("a" to comics, "a" to videos)) { (from, media) -> listOf(media, source(from)) }
        assertEquals(setOf(FacetKind.MEDIA), one.offered(FacetFilterState()).offers.keys)
        assertEquals(emptyMap(), FacetRows(emptyList<FacetValue>()) { listOf(it) }.offered(FacetFilterState()).offers)
    }

    @Test fun aValueOnlySomeRowsHaveIsOffered() {
        val linked = FacetValue(FacetKind.STATUS, "LINKED")
        assertEquals(mapOf(FacetKind.STATUS to listOf(linked)), FacetRows(listOf(true, false)) { if (it) listOf(linked) else emptyList() }.offered(FacetFilterState()).offers)
    }

    @Test fun aPickThatFindsNothingStaysOnOffer() {
        val state = FacetFilterState(FacetSelection().include(source("gone"), either))
        assertEquals(listOf(source("a"), source("b"), source("gone")), rows.offered(state).offers[FacetKind.SOURCE])
        assertEquals(emptyList(), rows.narrowed(state.picks))
    }

    @Test fun theGivenOrderComesFirst() {
        assertEquals(listOf(source("b"), source("a")), rows.offered(FacetFilterState(), mapOf(FacetKind.SOURCE to listOf("b"))).offers[FacetKind.SOURCE])
    }

    @Test fun picksNarrowAcrossFacetsAndAnExclusionWins() {
        assertEquals(listOf("a" to videos), rows.narrowed(FacetSelection().include(source("a"), either).include(videos, either)))
        assertEquals(listOf("b" to videos), rows.narrowed(FacetSelection().exclude(source("a"), either)))
        assertEquals(3, rows.narrowed(FacetSelection()).size)
    }
}
