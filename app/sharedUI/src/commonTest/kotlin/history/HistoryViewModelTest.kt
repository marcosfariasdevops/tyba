package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.ChannelStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.DeviceChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.DeviceFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.FakeHistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.WatchStats
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.family
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionHistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** HistoryViewModel over FakeHistoryRepository (docs/ui.md): what History shows, and the state that survives process death in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val graph = testGraph()

    private fun row(id: String, title: String, at: Long, device: String? = null) = HistoryEntry("s", id, ContentType.VIDEO, title, "u", lastWatchedAtMillis = at, deviceId = device)

    private val paused = MutableStateFlow(false)

    private fun historyViewModel(repo: FakeHistoryRepository, handle: SavedStateHandle = SavedStateHandle()) = sectionHistoryViewModel(graph, handle, repo, { paused }).also { made += it }

    private fun TestScope.viewModel(repo: FakeHistoryRepository, handle: SavedStateHandle = SavedStateHandle()): HistoryViewModel = historyViewModel(repo, handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private suspend fun HistoryViewModel.titles() = uiState.first { it.entries != null }.entries.orEmpty().map { it.title }

    @Test fun aSavedPeriodThatNoLongerExistsFallsBackToTheDefault() = runTest {
        val vm = viewModel(FakeHistoryRepository(), SavedStateHandle(mapOf("stats" to true, "period" to "GONE")))
        assertEquals(StatsPeriod.WEEK, vm.uiState.first { it.showStats }.period)
    }

    @Test fun entriesAreNullUntilTheFirstQueryAnswers() {
        assertNull(historyViewModel(FakeHistoryRepository(listOf(row("a", "A", 1)))).uiState.value.entries)
    }

    @Test fun listsNewestFirst() = runTest {
        val vm = viewModel(FakeHistoryRepository(listOf(row("a", "Older", 1), row("b", "Newer", 2))))
        assertEquals(listOf("Newer", "Older"), vm.titles())
    }

    @Test fun theQueryFiltersAndIsRestoredFromTheSavedState() = runTest {
        val repo = FakeHistoryRepository(listOf(row("a", "Gardening basics", 1), row("b", "Rust compiler tour", 2)))
        val handle = SavedStateHandle()
        val vm = viewModel(repo, handle)
        vm.search("rust")
        assertEquals("rust", vm.query)
        assertEquals(listOf("Rust compiler tour"), vm.uiState.first { it.entries?.size == 1 }.entries?.map { it.title })
        val restored = viewModel(repo, handle.restored())
        assertEquals("rust", restored.query)
        assertEquals(listOf("Rust compiler tour"), restored.titles())
    }

    @Test fun theFiltersNarrowTheEntriesAndSayWhetherAnyAreHeld() = runTest {
        val repo = FakeHistoryRepository(listOf(row("a", "Gardening basics", 1), row("b", "Dune", 2).copy(type = ContentType.BOOK)))
        val vm = viewModel(repo)
        assertEquals(setOf(FeedKind.VIDEOS, FeedKind.BOOKS), vm.uiState.first { it.entries != null }.filter.offers[FacetKind.MEDIA].orEmpty().map { it.family }.toSet())
        vm.filters.pickMedia(FeedKind.BOOKS)
        assertEquals(listOf("Dune"), vm.uiState.first { it.entries?.size == 1 }.entries?.map { it.title })
        vm.filters.pickMedia(FeedKind.COMICS)
        assertTrue(vm.uiState.first { it.entries?.isEmpty() == true }.held)
    }

    @Test fun aFilmItsSourceMarksIsFilteredApartFromTheVideos() = runTest {
        val vm = viewModel(FakeHistoryRepository(listOf(row("a", "Gardening basics", 1), row("b", "Harbor", 2).copy(kind = ItemKind.WORK))))
        assertEquals(listOf(FeedKind.VIDEOS, FeedKind.FILMS), vm.uiState.first { it.entries != null }.filter.offers[FacetKind.MEDIA].orEmpty().map { it.family })
        vm.filters.pickMedia(FeedKind.FILMS)
        assertEquals(listOf("Harbor"), vm.uiState.first { it.entries?.size == 1 }.entries?.map { it.title })
    }

    @Test fun theFiltersNarrowTheEntriesOnTheDefaultDispatcher() = runTest {
        val repo = FakeHistoryRepository(listOf(row("a", "Gardening basics", 1), row("b", "Dune", 2).copy(type = ContentType.BOOK)))
        // why: work handed to this dispatcher waits for runCurrent, while Main runs at once
        val vm = sectionHistoryViewModel(graph, history = repo, paused = { paused }, default = StandardTestDispatcher(testScheduler)).also { made += it }
        backgroundScope.launch { vm.uiState.collect {} }
        try {
            assertNull(vm.uiState.value.entries)
            runCurrent()
            assertEquals(2, vm.uiState.value.entries?.size)
            vm.filters.pickMedia(FeedKind.BOOKS)
            assertEquals(2, vm.uiState.value.entries?.size)
            runCurrent()
            assertEquals(listOf("Dune"), vm.uiState.value.entries?.map { it.title })
        } finally {
            // why: reset joins the ViewModel's work, which ends only once this dispatcher has run its cancellation
            vm.viewModelScope.cancel()
            runCurrent()
        }
    }

    @Test fun aDeviceChipFiltersAndFallsBackToAllOnceItsDeviceGoes() = runTest {
        val repo = FakeHistoryRepository(
            listOf(row("a", "On A", 1, device = "a"), row("b", "On B", 2, device = "b")),
            listOf(DeviceChoice(DeviceFilter.On("a"), null, thisDevice = true), DeviceChoice(DeviceFilter.On("b"), "Laptop")),
        )
        val vm = viewModel(repo)
        vm.selectDevice(DeviceFilter.On("b"))
        val onB = vm.uiState.first { it.device == DeviceFilter.On("b") && it.entries?.size == 1 }
        assertEquals(listOf("On B"), onB.entries?.map { it.title })
        repo.devices.value = listOf(DeviceChoice(DeviceFilter.On("a"), null, thisDevice = true))
        val all = vm.uiState.first { it.device == DeviceFilter.All && it.entries?.size == 2 }
        assertEquals(listOf("On B", "On A"), all.entries?.map { it.title })
    }

    @Test fun theDeviceChipIsKeptInTheSavedState() = runTest {
        val repo = FakeHistoryRepository(devices = listOf(DeviceChoice(DeviceFilter.On("a"), null, thisDevice = true), DeviceChoice(DeviceFilter.Unknown, null)))
        val handle = SavedStateHandle()
        viewModel(repo, handle).selectDevice(DeviceFilter.Unknown)
        val restored = viewModel(repo, handle.restored())
        assertEquals(DeviceFilter.Unknown, restored.uiState.first { it.devices.isNotEmpty() }.device)
    }

    @Test fun statsLoadOnlyWhileOpenAndForThePeriodPicked() = runTest {
        val repo = FakeHistoryRepository(listOf(row("a", "A", 1)))
        val stats = WatchStats(60_000, 1, listOf(ChannelStats("s", "c", "Channel", 60_000, 1, 1)), emptyList())
        repo.stats.value = stats
        val vm = viewModel(repo)
        vm.uiState.first { it.entries != null }
        assertTrue(repo.statsAsked.isEmpty())
        vm.showStats(true)
        vm.selectPeriod(StatsPeriod.MONTH)
        val open = vm.uiState.first { it.showStats && it.period == StatsPeriod.MONTH && it.stats != null }
        assertEquals(stats, open.stats)
        assertEquals(StatsPeriod.MONTH to DeviceFilter.All, repo.statsAsked.last())
        vm.showStats(false)
        assertNull(vm.uiState.first { !it.showStats }.stats)
    }

    @Test fun aRunOpensAndClosesAndStaysOpenInTheSavedState() = runTest {
        val repo = FakeHistoryRepository()
        val handle = SavedStateHandle()
        val vm = viewModel(repo, handle)
        vm.toggleRun("run/s/series/c3")
        assertEquals(setOf("run/s/series/c3"), vm.uiState.first { it.expanded.isNotEmpty() }.expanded)
        assertEquals(setOf("run/s/series/c3"), viewModel(repo, handle.restored()).uiState.first { it.expanded.isNotEmpty() }.expanded)
        vm.toggleRun("run/s/series/c3")
        assertTrue(vm.uiState.first { it.expanded.isEmpty() }.expanded.isEmpty())
    }

    @Test fun removeTakesEveryRowGivenAndClearTakesAll() = runTest {
        val repo = FakeHistoryRepository(listOf(row("a", "A", 1), row("b", "B", 2), row("c", "C", 3)))
        val vm = viewModel(repo)
        vm.remove(repo.rows.value.filter { it.itemId != "c" })
        assertEquals(listOf("C"), vm.uiState.first { it.entries?.size == 1 }.entries?.map { it.title })
        vm.clear()
        assertEquals(emptyList(), vm.uiState.first { it.entries?.isEmpty() == true }.entries)
    }

    @Test fun pausingShowsInTheState() = runTest {
        val vm = viewModel(FakeHistoryRepository())
        assertEquals(false, vm.uiState.first { it.entries != null }.paused)
        paused.value = true
        assertTrue(vm.uiState.first { it.paused }.paused)
    }

    @Test fun eachEntryCarriesItsItemStateByItsKey() = runTest {
        val state = viewModel(FakeHistoryRepository(listOf(row("a", "A", 1)))).uiState.first { it.entries != null }
        assertEquals("A", state.items.getValue("s/a").item.title)
    }

    @Test fun theViewButtonsPickIsStoredForHistory() = runTest {
        val vm = viewModel(FakeHistoryRepository(listOf(row("a", "A", 1))))
        vm.setDensity(FeedDensity(list = true))
        assertTrue(vm.uiState.first { it.density.list }.density.list)
    }
}
