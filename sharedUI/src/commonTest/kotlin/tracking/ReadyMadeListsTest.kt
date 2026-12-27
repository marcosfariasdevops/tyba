package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedView
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** docs/library.md: the lists the collection makes of itself, each a query of All works with what it finds. */
class ReadyMadeListsTest {
    private fun work(id: String, status: TrackStatus = TrackStatus.COMPLETED, score: Int? = null, finished: String? = null, added: String = "2024-03-05") = TrackedWork(
        "x", id, ContentType.VIDEO, id, status = status, score = score, finishedOn = finished,
        addedAtMillis = LocalDate.parse(added).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(), updatedAtMillis = 1,
    )

    private val open = ContentGate(max = ContentRating.PORNOGRAPHIC)

    private fun state(works: List<TrackedWork>, genres: Map<String, List<String>> = emptyMap(), adult: Set<String> = emptySet()) = TrackingUiState(
        works,
        ratings = adult.associate { SubKey("x", it) to ContentRating.EROTICA },
        facts = CollectionFacts(genres.mapKeys { (id, _) -> SubKey("x", id) }, LocalDate(2026, 12, 27), TimeZone.UTC),
    )

    private fun List<ReadyMadeList>.found() = map { Triple(it.kind, it.value, it.works.map { w -> w.seriesId }) }

    private val library = state(
        listOf(
            work("a", score = 80, finished = "2026-02-01"),
            work("b", score = 95, finished = "2025-06-01"),
            work("c", finished = "2026-08-01", added = "2026-12-02"),
            work("d", TrackStatus.DROPPED, score = 50, finished = "2023-01-01"),
        ),
        mapOf("a" to listOf("Drama"), "b" to listOf("drama", "Action"), "d" to listOf("Comedy")),
    )

    @Test fun theListsAreTheYearsTheBestTheNewAndTheGenres() {
        assertEquals(
            listOf(
                Triple(ReadyMade.FINISHED_IN_YEAR, "2026", listOf("a", "c")),
                Triple(ReadyMade.FINISHED_IN_YEAR, "2025", listOf("b")),
                Triple(ReadyMade.TOP_RATED, "80", listOf("b", "a")),
                Triple(ReadyMade.ADDED_THIS_MONTH, THIS_MONTH, listOf("c")),
                Triple(ReadyMade.GENRE, "drama", listOf("a", "b")),
                Triple(ReadyMade.GENRE, "action", listOf("b")),
                Triple(ReadyMade.GENRE, "comedy", listOf("d")),
            ),
            library.readyMadeLists(open).found(),
        )
    }

    @Test fun aListSavedAsAViewFindsTheSameWorks() {
        library.readyMadeLists(open).forEach { list ->
            val fit = CollectionPlace(library.rows).fit(SavedView("v", "V", list.query))
            assertFalse(fit.blocked, "${list.kind} ${list.value}")
            assertEquals(list.works, library.rows.orEmpty().collection(fit.query.collectionFilter(library.facts), fit.query.collectionSort()))
        }
    }

    @Test fun aListWithNoWorkIsLeftOut() {
        assertEquals(emptyList(), TrackingUiState().readyMadeLists(open))
        assertEquals(emptyList(), state(listOf(work("a", score = 70))).readyMadeLists(open))
    }

    @Test fun aHiddenWorkIsInNoListAndMakesNone() {
        val state = state(listOf(work("a", score = 90), work("b", score = 90, finished = "2026-01-01", added = "2026-12-01")), mapOf("a" to listOf("Drama"), "b" to listOf("Drama", "Adult")), adult = setOf("b"))
        val left = listOf(Triple(ReadyMade.TOP_RATED, "80", listOf("a")), Triple(ReadyMade.GENRE, "drama", listOf("a")))
        assertEquals(left, state.readyMadeLists(open.copy(sfwMode = true, style = SfwStyle.HIDE)).found())
        assertEquals(5, state.readyMadeLists(open.copy(sfwMode = true, style = SfwStyle.BLUR)).size, "a blurred work is still counted")
    }

    @Test fun onlyTheGenresWithTheMostWorksHaveAList() {
        val works = (1..20).map { work("w$it") }
        val genres = works.withIndex().associate { (i, w) -> w.seriesId to listOfNotNull("rare $i", "common".takeIf { i < 3 }) }
        val lists = state(works, genres).readyMadeLists(open)
        assertEquals(10, lists.size)
        assertEquals("common", lists.first().value)
    }
}
