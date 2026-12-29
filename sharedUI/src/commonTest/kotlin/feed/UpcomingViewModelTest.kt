package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Confidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.FORECAST_MONTHS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArtUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.TestCore
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Upcoming's state (#2295): the agenda and the month, what is picked, the filters, and the follows hidden from it. */
@OptIn(ExperimentalCoroutinesApi::class)
class UpcomingViewModelTest : UiTest() {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val made = mutableListOf<UpcomingViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    // why: the graph has the real clock, which the calendar reads its today from
    private val now = System.currentTimeMillis()
    private val graph: TestGraph = testGraph()
    private val seed = UpcomingSeed(graph, now)

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle()): UpcomingViewModel {
        val core = TestCore(graph)
        return UpcomingViewModel(graph.get(), graph.subscriptions, graph.prefs, core.gate, core.sources, WorkArtUseCase(graph.subscriptions, graph.artwork), { now }, handle).also { vm ->
            made += vm
            backgroundScope.launch { vm.uiState.collect {} }
        }
    }

    private fun UpcomingUiState.follows() = agenda.flatMap { it.expected + it.daily }.map { it.follow.creatorId }.distinct().sorted()

    private suspend fun UpcomingViewModel.listing(vararg follows: String) = uiState.first { it.calendar != null && it.follows() == follows.sorted() }

    private fun UpcomingViewModel.pick(vararg values: Pair<FacetValue, Polarity>) {
        filters.toggleEditor()
        values.forEach { (value, polarity) -> filters.edit(value, polarity) }
        filters.apply()
    }

    @Test fun theAgendaListsWhatIsExpectedAndOffersItsTypes() = runTest {
        seed.monthly()
        seed.weekly()

        val state = viewModel().listing("monthly", "weekly")

        assertEquals(UpcomingView.AGENDA, state.view)
        assertEquals(true, state.following)
        assertEquals(setOf(FeedKind.COMICS.name, FeedKind.VIDEOS.name), state.filters.offers.getValue(FacetKind.MEDIA).map { it.id }.toSet())
        assertNull(state.filters.offers[FacetKind.SOURCE], "one source narrows nothing")
        assertEquals(Confidence.entries.map { it.name }, state.filters.offers.getValue(FacetKind.CONFIDENCE).map { it.id })
    }

    @Test fun theFiltersAndTheSearchNarrowItAndClear() = runTest {
        seed.monthly()
        seed.weekly()
        val vm = viewModel()
        vm.listing("monthly", "weekly")

        vm.pick(FacetValue(FacetKind.CONFIDENCE, Confidence.ESTIMATE.name) to Polarity.EXCLUDE)
        assertEquals(1, vm.listing("weekly").narrowing.excluded.values.sumOf { it.size })
        vm.clearFilters()
        vm.listing("monthly", "weekly")

        vm.search("lantern")
        vm.listing("monthly")
        vm.search("")
        vm.pick(startedFacet to Polarity.INCLUDE)
        vm.listing()
        vm.showEverything()
        vm.listing("monthly", "weekly")
    }

    @Test fun listingDailyFollowsOneByOneIsNoFilterToClear() = runTest {
        seed.daily()
        val vm = viewModel()
        assertEquals(1, vm.listing("daily").agenda.first().daily.size)

        vm.pick(dailyFacet to Polarity.INCLUDE)

        val state = vm.uiState.first { it.oneByOne }
        assertTrue(state.agenda.all { it.daily.isEmpty() })
        assertTrue(state.narrowing.included.values.all { it.isEmpty() })
        vm.clearFilters()
        assertTrue(dailyFacet in vm.filters.now.picks.included.getValue(FacetKind.STATUS))
    }

    @Test fun aMonthTurnsAsFarAsItGoesAndBackToToday() = runTest {
        seed.weekly()
        val vm = viewModel()
        vm.show(UpcomingView.MONTH)
        val first = vm.uiState.first { it.view == UpcomingView.MONTH && it.calendar != null }
        assertEquals(first.today, first.day)

        repeat(FORECAST_MONTHS + 1) { vm.turn(1) }
        val last = vm.uiState.first { !it.hasNext }
        assertEquals(first.today.month(FORECAST_MONTHS), last.month)
        assertEquals(last.month, last.day, "another month opens on its first day")

        vm.showToday()
        assertEquals(first.today, vm.uiState.first { it.month == first.month }.day)
        vm.turn(-1)
        val before = vm.uiState.first { it.month < first.month && it.calendar?.days?.isNotEmpty() == true }
        assertTrue(before.calendar!!.days.any { it.released.isNotEmpty() }, "a past month has what came out")
    }

    @Test fun aReleasePickedStaysPickedAfterTheProcessDied() = runTest {
        seed.monthly()
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        val release = vm.listing("monthly").agenda.first().expected.first()

        vm.open(release)

        assertEquals(release.picked, vm.uiState.first { it.details != null }.details?.picked)
        val again = viewModel(SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null))
        assertEquals(release.picked, again.uiState.first { it.details != null }.details?.picked)
        again.close()
        assertNull(again.uiState.first { it.details == null }.details)
    }

    @Test fun aPagesNextReleaseOpensWhateverWasShown() = runTest {
        seed.monthly()
        seed.weekly()
        val vm = viewModel()
        vm.show(UpcomingView.MONTH)
        vm.filters.pickMedia(FeedKind.VIDEOS)
        vm.search("slow")

        vm.focus(SubKey(UPCOMING_SOURCE, "monthly"))

        val state = vm.uiState.first { it.details != null }
        assertEquals("monthly", state.details?.follow?.creatorId)
        assertEquals(UpcomingView.AGENDA, state.view)
        assertEquals("", vm.query)
    }

    @Test fun aHiddenFollowLeavesAndComesBack() = runTest {
        seed.monthly()
        seed.weekly()
        val vm = viewModel()
        val follow = vm.listing("monthly", "weekly").agenda.flatMap { it.expected }.first { it.follow.creatorId == "weekly" }.follow

        vm.setShown(follow, false)
        vm.listing("monthly")
        assertEquals(listOf("weekly"), vm.uiState.first { it.hidden.isNotEmpty() }.hidden.map { it.creatorId })

        vm.setShown(follow, true)
        assertTrue(vm.listing("monthly", "weekly").hidden.isEmpty())
    }

    @Test fun aFollowCanNotifyByItself() = runTest {
        seed.monthly()
        val vm = viewModel()
        val follow = vm.listing("monthly").agenda.first().expected.first().follow

        vm.setNotify(follow, true)
        assertNotNull(vm.uiState.first { s -> s.agenda.any { a -> a.expected.any { it.follow.notify == NotifyMode.ALWAYS } } })
        vm.setNotify(follow, false)
        vm.uiState.first { s -> s.agenda.any { a -> a.expected.any { it.follow.notify == NotifyMode.DEFAULT } } }
    }

    @Test fun nothingFollowedIsKnownOnceItIsRead() = runTest { assertFalse(viewModel().uiState.first { it.following != null }.following!!) }

    @Test fun aNewDayStartsAtMidnight() = runTest {
        val start = millisAt(LocalDate(2026, 12, 16), 0)
        // why: the virtual time is the clock, so the wait for midnight is over at once
        val seen = days(TimeZone.UTC) { start + testScheduler.currentTime }.take(3).toList()

        assertEquals(3, seen.distinct().size)
    }

    @Test fun aDayThatStartedWhileTheComputerSleptShowsWithinMinutes() = runTest {
        val start = millisAt(LocalDate(2026, 12, 16), 22)
        // why: a wait stands still while the computer sleeps, and the clock does not
        val asleep = 9 * 3_600_000L
        val seen = days(TimeZone.UTC) { start + testScheduler.currentTime + if (testScheduler.currentTime > 0) asleep else 0 }.take(2).toList()

        assertEquals(2, seen.distinct().size)
        assertTrue(testScheduler.currentTime <= 10 * 60_000, "waited ${testScheduler.currentTime} ms")
    }
}
