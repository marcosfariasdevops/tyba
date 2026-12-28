package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** docs/library.md: the genre, score, year and month filters of the collection, which make a saved view of All works a list by rules. */
class CollectionRulesTest {
    private fun work(id: String, score: Int? = null, finished: String? = null, added: String = "2024-03-05") = TrackedWork(
        "x", id, ContentType.VIDEO, id, status = TrackStatus.COMPLETED, score = score, finishedOn = finished,
        addedAtMillis = LocalDate.parse(added).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(), updatedAtMillis = 1,
    )

    private val rows = listOf(
        work("great", score = 92, finished = "2026-02-01", added = "2026-12-01"),
        work("good", score = 80, finished = "2025-12-31", added = "2026-11-30"),
        work("poor", score = 35, finished = "not a date", added = "2025-12-20"),
        work("unrated"),
    )

    private val facts = CollectionFacts(
        genres = mapOf(SubKey("x", "great") to listOf("Romance", "Slice of Life"), SubKey("x", "good") to listOf("ROMANCE"), SubKey("x", "poor") to listOf("Horror")),
        today = LocalDate(2026, 12, 27),
        zone = TimeZone.UTC,
    )

    private fun genre(name: String) = FacetValue(FacetKind.GENRE, name)

    private fun score(least: Int) = FacetValue(FacetKind.SCORE, least.toString())

    private val thisMonth = FacetValue(FacetKind.ADDED_MONTH, THIS_MONTH)

    private fun picks(include: List<FacetValue> = emptyList(), exclude: List<FacetValue> = emptyList()): FacetSelection = exclude.fold(include.fold(FacetSelection()) { s, v -> s.include(v, collectionFacets) }) { s, v -> s.exclude(v, collectionFacets) }

    private fun ids(vararg include: FacetValue, exclude: List<FacetValue> = emptyList(), facts: CollectionFacts = this.facts) = rows.collection(CollectionFilter(facets = picks(include.toList(), exclude), facts = facts)).map { it.seriesId }

    @Test fun aGenreIsOneWhateverItsCase() {
        assertEquals(listOf("great", "good"), ids(genre("romance")))
        assertEquals(listOf("great"), ids(genre("slice of life")))
        assertEquals(listOf("poor", "unrated"), ids(exclude = listOf(genre("romance"))))
        assertEquals(emptyList(), ids(genre("western")))
    }

    @Test fun aWorkMatchesEveryScoreItReaches() {
        assertEquals(listOf("great", "good"), ids(score(80)))
        assertEquals(listOf("great"), ids(score(90)))
        assertEquals(listOf("great", "good", "poor"), ids(score(30)))
        assertEquals(listOf("great", "good"), ids(score(90), score(80)))
        assertEquals(listOf("poor", "unrated"), ids(exclude = listOf(score(80))))
    }

    @Test fun theYearsAndMonthsAreTheOnesOfTheDates() {
        assertEquals(listOf("great"), ids(FacetValue(FacetKind.FINISHED_YEAR, "2026")))
        assertEquals(listOf("good", "poor", "unrated"), ids(exclude = listOf(FacetValue(FacetKind.FINISHED_YEAR, "2026"))))
        assertEquals(listOf("great", "good"), ids(FacetValue(FacetKind.ADDED_YEAR, "2026")))
        assertEquals(listOf("good"), ids(FacetValue(FacetKind.ADDED_MONTH, "2026-11")))
    }

    @Test fun thisMonthFollowsTheCalendar() {
        assertEquals(listOf("great"), ids(thisMonth))
        assertEquals(listOf("good", "poor", "unrated"), ids(exclude = listOf(thisMonth)))
        assertEquals(emptyList(), ids(thisMonth, facts = facts.copy(today = LocalDate(2027, 1, 1))))
        assertEquals(emptyList(), ids(thisMonth, facts = facts.copy(today = LocalDate(2025, 11, 27))))
        assertEquals(emptyList(), ids(thisMonth, facts = CollectionFacts()))
    }

    @Test fun aRuleNarrowsWithTheOtherFilters() {
        val dropped = rows + work("dropped", score = 95).copy(status = TrackStatus.DROPPED)
        val filter = CollectionFilter(facets = picks(listOf(score(80), statusFacet(TrackStatus.DROPPED))), facts = facts)
        assertEquals(listOf("dropped"), dropped.collection(filter).map { it.seriesId })
    }

    @Test fun anItemOfNoSavedWorkFitsNoRuleItIsAskedFor() {
        val item = ContinueItem(HistoryEntry("y", "talk", ContentType.PODCAST, "talk", "u", lastWatchedAtMillis = 1))
        fun continues(facets: FacetSelection) = listOf(item).continuing(CollectionFilter(facets = facets, facts = facts), emptyList()).size
        assertEquals(0, continues(picks(listOf(score(10)))))
        assertEquals(0, continues(picks(listOf(genre("romance")))))
        assertEquals(1, continues(picks(exclude = listOf(genre("romance")))))
    }

    private fun offers(works: List<TrackedWork> = rows, facts: CollectionFacts = this.facts, vararg picks: FacetSelection) = collectionOffers(CollectionList(), works, picks.toList(), facts).mapValues { (_, values) -> values.map { it.id } }

    @Test fun theFiltersOfferWhatTellsTheWorksApart() {
        assertEquals(
            mapOf(
                FacetKind.GENRE to listOf("horror", "romance", "slice of life"),
                FacetKind.SCORE to listOf("90", "80", "70", "60", "50"),
                FacetKind.FINISHED_YEAR to listOf("2026", "2025"),
                FacetKind.ADDED_YEAR to listOf("2026", "2025", "2024"),
                FacetKind.ADDED_MONTH to listOf(THIS_MONTH, "2026-12", "2026-11", "2025-12", "2024-03"),
            ),
            offers(),
        )
        assertEquals(emptyMap(), offers(rows.take(1)), "one work has nothing to tell it apart from")
    }

    @Test fun aRuleThatFindsNothingIsStillOffered() {
        val picked = picks(listOf(genre("western")), listOf(score(30)))
        assertEquals(mapOf(FacetKind.GENRE to listOf("western"), FacetKind.SCORE to listOf("30")), offers(rows.takeLast(1), CollectionFacts(), picked))
    }

    @Test fun onlyTheMostCommonGenresAreOffered() {
        val works = (1..60).map { work("w$it") }
        val many = CollectionFacts(works.withIndex().associate { (i, w) -> SubKey("x", w.seriesId) to listOfNotNull("rare $i", "common".takeIf { i < 9 }) })
        val offered = offers(works, many).getValue(FacetKind.GENRE)
        assertEquals(30, offered.size)
        assertTrue("common" in offered)
    }

    @Test fun theStateGivesItsFactsToTheFilterThatAsksForThem() {
        val romance = picks(listOf(genre("romance")))
        val state = TrackingUiState(rows, picks = CollectionFilter(facets = romance), facts = facts)
        assertEquals(listOf("great", "good"), rows.collection(state.filter(CollectionList())).map { it.seriesId })
        assertEquals(CollectionFilter(), TrackingUiState(rows, facts = facts).filter(CollectionList()))
    }

    private fun fit(vararg facets: ViewFacet) = CollectionPlace(rows).fit(SavedView("v", "V", ViewQuery(facets.toList())))

    @Test fun aViewKeepsItsRulesOnADeviceWithNoWorkThatFitsThem() {
        val rules = listOf(FacetKind.GENRE to "western", FacetKind.SCORE to "10", FacetKind.FINISHED_YEAR to "1999", FacetKind.ADDED_YEAR to "2031", FacetKind.ADDED_MONTH to THIS_MONTH, FacetKind.ADDED_MONTH to "2020-02")
        rules.forEach { (kind, id) ->
            val fit = fit(ViewFacet(kind.name, id))
            assertFalse(fit.blocked, "$kind $id")
            assertEquals(emptyList(), fit.gone)
            assertEquals(emptyList(), rows.collection(fit.query.collectionFilter(facts.copy(today = null))).filter { kind != FacetKind.SCORE }, "$kind $id")
        }
    }

    @Test fun aRuleThisVersionCannotReadBlocksTheViewAlsoWhenItLeavesOut() {
        val unknown = listOf(FacetKind.GENRE to "Romance", FacetKind.GENRE to " ", FacetKind.SCORE to "85", FacetKind.SCORE to "top", FacetKind.FINISHED_YEAR to "last", FacetKind.ADDED_YEAR to "~this-year", FacetKind.ADDED_MONTH to "2026-13", FacetKind.ADDED_MONTH to "2026")
        unknown.forEach { (kind, id) ->
            assertTrue(fit(ViewFacet(kind.name, id)).blocked, "$kind $id")
            assertTrue(fit(ViewFacet(kind.name, id, excluded = true)).blocked, "$kind $id left out")
        }
    }
}
