package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.FilmFacts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ListMark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlinx.datetime.atStartOfDayIn
import org.koin.compose.viewmodel.koinViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

/** docs/library.md: My lists follow everything they are made of, and nothing else makes them again. */
@OptIn(ExperimentalTestApi::class)
class ListRebuildsTest : UiTest() {
    private fun work(id: String, status: TrackStatus = TrackStatus.COMPLETED, score: Int? = 70, finished: String? = "2025-02-01", added: String = "2026-12-02", at: Long = 1, vararg lists: String) = TrackedWork(
        "x", id, ContentType.VIDEO, id, status = status, score = score, progress = 2, total = 9, finishedOn = finished,
        addedAtMillis = LocalDate.parse(added).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(), updatedAtMillis = at,
    ).withTags(lists.toList())

    private val film = filmId("f")

    private fun view(id: String, name: String, vararg facets: ViewFacet, sort: TrackSort = TrackSort.UPDATED) = SavedView(id, name, ViewQuery(facets.toList(), sort = sort.name))

    private val library = TrackingUiState(
        rows = listOf(work("a", at = 3, lists = arrayOf("Cozy")), work("b", TrackStatus.PLANNED, score = 90, finished = null, at = 2, lists = arrayOf("Cozy")), work(film, TrackStatus.PLANNED, score = null, finished = null, added = "2024-03-05")),
        ratings = mapOf(SubKey("x", "a") to ContentRating.SAFE),
        films = mapOf(SubKey("x", film) to FilmFacts(ContentRating.SAFE)),
        marks = mapOf("Cozy" to ListMark(madeAtMillis = 1)),
        facts = CollectionFacts(mapOf(SubKey("x", "a") to listOf("Drama")), LocalDate(2026, 12, 27), TimeZone.UTC),
        views = listOf(view("p", "Planned", ViewFacet(FacetKind.STATUS.name, "PLANNED"), sort = TrackSort.TITLE), view("s", "Gone source", ViewFacet(FacetKind.SOURCE.name, "y"))),
    )

    private val gate = ContentGate(max = ContentRating.EROTICA)

    private var state by mutableStateOf(library)
    private var by by mutableStateOf(gate)
    private var kept: List<WorkList>? = null
    private var made: List<WorkList>? = null

    /** [kept] is what stays on the screen while [state] and [by] change, and [made] is made of them anew each time. */
    private fun ComposeUiTest.show() {
        setContent {
            val lists = rememberAllLists(state, by)
            val fresh = key(state, by) { rememberAllLists(state, by) }
            SideEffect {
                kept = lists
                made = fresh
            }
        }
        waitFor { kept.orEmpty().any { it.kind == WorkListKind.READY && it.name.isNotEmpty() } }
    }

    private fun TrackingUiState.change(id: String, to: (TrackedWork) -> TrackedWork) = copy(rows = rows.orEmpty().map { if (it.seriesId == id) to(it) else it })

    private fun TrackingUiState.facts(to: (CollectionFacts) -> CollectionFacts) = copy(facts = to(facts))

    private val source = InstalledExtension("y", "https://r/index.json", "Y", "1", "{}", "", "sig")

    /** One change of each thing that a list, a rule, a pin, the gate, a blocked view or a condition on a date reads. */
    private val changes: Map<String, (TrackingUiState) -> TrackingUiState> = mapOf(
        "a work is saved" to { s -> s.copy(rows = s.rows.orEmpty() + work("new")) },
        "a work is taken out" to { s -> s.copy(rows = s.rows.orEmpty().drop(1)) },
        "the works come in another order" to { s -> s.copy(rows = s.rows.orEmpty().reversed()) },
        "status" to { s -> s.change("b") { it.copy(status = TrackStatus.CURRENT) } },
        "score" to { s -> s.change("a") { it.copy(score = 95) } },
        "day finished" to { s -> s.change("a") { it.copy(finishedOn = "2024-02-01") } },
        "day added" to { s -> s.change("a") { it.copy(addedAtMillis = 1) } },
        "title" to { s -> s.change("b") { it.copy(title = "z") } },
        "type" to { s -> s.change("a") { it.copy(type = ContentType.COMIC) } },
        "poster" to { s -> s.change("a") { it.copy(poster = "https://x.example.com/a.jpg") } },
        "an entry is finished" to { s -> s.change("a") { it.copy(progress = 3) } },
        "the source lists more entries" to { s -> s.change("a") { it.copy(total = 10) } },
        "changed last" to { s -> s.change("a") { it.copy(updatedAtMillis = 9) } },
        "lists of a work" to { s -> s.change("a") { it.withTags(listOf("Calm")) } },
        "genres" to { s -> s.facts { it.copy(genres = mapOf(SubKey("x", "a") to listOf("Comedy"))) } },
        "the month ends" to { s -> s.facts { it.copy(today = LocalDate(2027, 1, 1)) } },
        "time zone" to { s -> s.facts { it.copy(zone = UtcOffset(hours = -12).asTimeZone()) }.change("b") { it.copy(addedAtMillis = LocalDate(2026, 12, 1).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()) } },
        "rating of a work" to { s -> s.copy(ratings = mapOf(SubKey("x", "a") to ContentRating.PORNOGRAPHIC)) },
        "rating of a film" to { s -> s.copy(films = mapOf(SubKey("x", film) to FilmFacts(ContentRating.PORNOGRAPHIC))) },
        "a list is made" to { s -> s.copy(marks = s.marks + ("Later" to ListMark(madeAtMillis = 5))) },
        "a list is renamed" to { s -> s.copy(rows = s.rows.orEmpty().map { w -> if (w.tags.isEmpty()) w else w.withTags(listOf("Calm")) }, marks = mapOf("Calm" to ListMark(madeAtMillis = 1))) },
        "a list is pinned" to { s -> s.copy(marks = mapOf("Cozy" to ListMark(pinned = true, madeAtMillis = 1))) },
        "a view is saved" to { s -> s.copy(views = s.views + view("n", "New")) },
        "a view is renamed" to { s -> s.copy(views = s.views.map { it.copy(name = it.name + "!") }) },
        "a view asks something else" to { s -> s.copy(views = listOf(view("p", "Planned", ViewFacet(FacetKind.STATUS.name, "COMPLETED")))) },
        "a view is deleted" to { s -> s.copy(views = s.views.take(1)) },
        "a list by rules is pinned" to { s -> s.copy(pinnedRules = setOf("p")) },
        "the source of a blocked list is installed" to { s -> s.copy(installed = listOf(source)) },
    )

    @Test fun aChangeOfAnythingTheListsReadMakesThemAgain() = runComposeUiTest {
        show()
        for ((name, change) in changes) {
            val before = kept
            state = change(library)
            waitForIdle()
            assertNotEquals(before, kept, name)
            assertEquals(made, kept, name)
            state = library
            waitForIdle()
            assertEquals(before, kept, "$name, taken back")
        }
    }

    @Test fun aChangeOfTheGateMakesTheListsAgain() = runComposeUiTest {
        show()
        val adult = library.copy(ratings = mapOf(SubKey("x", "a") to ContentRating.EROTICA))
        val gates = mapOf(
            "age limit" to (adult to gate.copy(max = ContentRating.SAFE)),
            "SFW mode that hides" to (adult to gate.copy(sfwMode = true, style = SfwStyle.HIDE)),
            "an adult source" to (library.copy(ratings = emptyMap()) to gate.copy(max = ContentRating.SAFE, adultSources = setOf("x"))),
            "an extension with an adult source" to (library.copy(ratings = emptyMap()) to gate.copy(max = ContentRating.SAFE, storedAdultSources = setOf("x"))),
            "a mixed source" to (library.copy(ratings = emptyMap()) to gate.copy(max = ContentRating.SAFE, mixedSources = setOf("x"))),
        )
        for ((name, change) in gates) {
            state = change.first
            by = gate
            waitForIdle()
            val before = kept
            by = change.second
            waitForIdle()
            assertNotEquals(before, kept, name)
            assertEquals(made, kept, name)
        }
    }

    @Test fun whatNoListReadsLeavesThemAsTheyAre() = runComposeUiTest {
        show()
        val before = kept
        val opened = HistoryEntry("x", "a-3", ContentType.VIDEO, "Three", "https://x.example.com/a/3", "a", "a", null, 60_000, 600_000, 5, false, entry = EntryRef("a", "a"))
        val others = mapOf<String, (TrackingUiState) -> TrackingUiState>(
            "the entry opened last" to { it.copy(reading = mapOf(SubKey("x", "a") to opened)) },
            "what to continue" to { it.copy(continuing = listOf(ContinueItem(opened, it.rows?.first()))) },
            "a custom cover" to { it.copy(covers = mapOf(("x" to "a") to KeptImage("k") { null })) },
            "a search" to { it.copy(picks = CollectionFilter(query = "a")) },
            "the filter editor" to { it.copy(draft = CollectionFilter()) },
            "the order of All" to { it.copy(sort = TrackSort.TITLE) },
            "a dialog" to { it.copy(stats = true, renaming = true, deleting = true, listing = SubKey("x", "a"), editing = FilmEdit(SubKey("x", film))) },
            "a score scale" to { it.copy(scales = it.scales.mapValues { ScoreScale.STARS_5 }) },
            "the number of sources" to { it.copy(sources = mapOf(SubKey("x", "a") to 2)) },
            "the same works read again" to { s -> s.copy(rows = s.rows?.map { it.copy() }, ratings = s.ratings.toMap(), facts = s.facts.copy(genres = s.facts.genres.toMap())) },
        )
        for ((name, change) in others) {
            state = change(library)
            waitForIdle()
            assertSame(before, kept, name)
        }
    }

    @Test fun aProgressSaveOfASavedWorkMakesNoListAgain() = runComposeUiTest {
        val graph = testGraph()
        val episode = PlayItem("x", "a-1", ContentType.VIDEO, "One", "https://x.example.com/a/1", "a", "Alpha", null, entry = EntryRef("a", "Alpha"))
        runBlocking {
            graph.tracking.save(work("a", TrackStatus.CURRENT, score = 90))
            graph.history.recordProgress(episode, 60_000, 6_000_000, live = false)
        }
        var shown: TrackingUiState? = null
        setContent {
            TestHost(graph) {
                val collection by koinViewModel<TrackingViewModel>().uiState.collectAsStateWithLifecycle()
                val lists = rememberAllLists(collection, gate)
                SideEffect {
                    kept = lists
                    shown = collection
                }
            }
        }
        fun position() = shown?.reading?.get(SubKey("x", "a"))?.positionMillis
        waitFor { position() == 60_000L && kept.orEmpty().any { it.kind == WorkListKind.READY && it.name.isNotEmpty() } }
        val before = kept
        for (at in listOf(65_000L, 70_000L)) {
            runBlocking { graph.history.recordProgress(episode, at, 6_000_000, live = false) }
            waitFor { position() == at }
            assertSame(before, kept, "saved at $at")
        }
    }
}
