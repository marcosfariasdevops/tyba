package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadSubtitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.FakeDownloads
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionInstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** DownloadsViewModel over a fake repository (docs/ui.md): what Downloads shows, and the state that survives process death in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloadsViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val graph = testGraph()

    private fun chapter(id: String, number: Double, status: DownloadStatus = DownloadStatus.DONE) = DownloadEntry(
        "s", id, ContentType.COMIC, "Chapter $id", "u", kind = DownloadKind.MANUAL, status = status, createdAtMillis = 1, entry = EntryRef("A", "Series A", "v1", 1, number),
    )

    private val cap = MutableStateFlow(5L)

    private fun downloadsViewModel(repo: FakeDownloads, handle: SavedStateHandle = SavedStateHandle()) = DownloadsViewModel(
        repo,
        { cap },
        handle,
        graph.prefs,
        sectionItemStatus(graph),
        sectionInstalledSources(graph),
        sectionDensity(graph),
        sectionContentGate(graph),
        sectionItemActions(graph),
        graph.get(),
        UnconfinedTestDispatcher(),
    ).also { made += it }

    private fun TestScope.viewModel(repo: FakeDownloads, handle: SavedStateHandle = SavedStateHandle()): DownloadsViewModel = downloadsViewModel(repo, handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun rowsAreNullUntilTheFirstQueryAnswers() {
        assertNull(downloadsViewModel(FakeDownloads(listOf(chapter("1", 1.0)))).uiState.value.rows)
    }

    @Test fun rowsComeWithTheirSeriesAndTheCap() = runTest {
        val vm = viewModel(FakeDownloads(listOf(chapter("1", 1.0), chapter("2", 2.0))))
        val state = vm.uiState.first { it.rows != null }
        assertEquals(2, state.rows?.size)
        assertEquals(listOf("s/A"), state.series.map { it.key })
        assertEquals(5L, state.cap)
    }

    @Test fun theFreeSpaceIsAskedAgainOnceTheFilesHaveGrown() = runTest {
        val running = chapter("1", 1.0, DownloadStatus.RUNNING)
        val repo = FakeDownloads(listOf(running), free = 900)
        val vm = viewModel(repo)
        assertEquals(900, vm.uiState.first { it.free != null }.free)
        repo.free = 100
        repo.rows.value = listOf(running.copy(downloadedBytes = 1))
        assertEquals(900, vm.uiState.first { it.rows?.single()?.downloadedBytes == 1L }.free)
        repo.rows.value = listOf(running.copy(downloadedBytes = 80_000_000))
        assertEquals(100, vm.uiState.first { it.free != 900L }.free)
    }

    @Test fun theFreeSpaceIsAskedAgainOnceTheDownloadsHaveMoved() = runTest {
        val repo = FakeDownloads(listOf(chapter("1", 1.0)), free = 900)
        val vm = viewModel(repo)
        assertEquals(900, vm.uiState.first { it.free != null }.free)
        repo.free = 100
        graph.prefs.set(DownloadLocationPref, "/media/card")
        assertEquals(100, vm.uiState.first { it.free != 900L }.free)
    }

    @Test fun theFiltersTheSearchAndTheOrderAreKeptInTheSavedState() = runTest {
        val repo = FakeDownloads(listOf(chapter("1", 1.0), chapter("2", 2.0, DownloadStatus.QUEUED)))
        val handle = SavedStateHandle()
        val active = FacetValue(FacetKind.STATUS, DownloadState.ACTIVE.name)
        viewModel(repo, handle).run {
            filters.toggleEditor()
            filters.edit(active, Polarity.INCLUDE)
            filters.apply()
            search("series a")
            sortBy(DownloadSort.SIZE)
        }
        val restored = viewModel(repo, handle.restored())
        val state = restored.uiState.first { it.rows != null }
        assertEquals("series a", restored.query)
        assertEquals(setOf(active), state.filter.picks.included[FacetKind.STATUS])
        assertEquals(DownloadSort.SIZE, state.sort)
        assertTrue(state.narrowed)
    }

    @Test fun theFiltersOfferOnlyWhatTheRowsTellApart() = runTest {
        val state = viewModel(FakeDownloads(listOf(chapter("1", 1.0), chapter("2", 2.0, DownloadStatus.FAILED)))).uiState.first { it.rows != null }
        assertEquals(mapOf(FacetKind.STATUS to listOf("DONE", "FAILED")), state.filter.offers.mapValues { (_, values) -> values.map { it.id } })
    }

    @Test fun anOpenSeriesIsKeptInTheSavedStateAndClosesWhenItsLastChapterGoes() = runTest {
        val repo = FakeDownloads(listOf(chapter("1", 1.0)))
        val handle = SavedStateHandle()
        val vm = viewModel(repo, handle)
        vm.select("s/A")
        assertEquals("s/A", vm.uiState.first { it.selectedKey != null }.selectedKey)
        assertEquals("s/A", viewModel(repo, handle.restored()).uiState.first { it.selectedKey != null }.selected?.key)
        repo.rows.value = emptyList()
        assertNull(vm.uiState.first { it.rows?.isEmpty() == true }.selectedKey)
    }

    @Test fun anOpenSeriesOfEpisodesStaysOpenWithOneLeftAndClosesWithNone() = runTest {
        fun episode(id: String, number: Double) = chapter(id, number).copy(type = ContentType.VIDEO)
        val repo = FakeDownloads(listOf(episode("1", 1.0), episode("2", 2.0)))
        val handle = SavedStateHandle()
        val vm = viewModel(repo, handle)
        vm.select("play:s/A")
        assertEquals(2, vm.uiState.first { it.selected != null }.selected?.rows?.size)
        repo.rows.value = listOf(episode("2", 2.0))
        val left = vm.uiState.first { it.rows?.size == 1 }
        assertEquals(listOf("2"), left.selected?.rows?.map { it.itemId })
        assertEquals("play:s/A", viewModel(repo, handle.restored()).uiState.first { it.rows != null }.selectedKey)
        vm.select(null)
        assertEquals(listOf("2"), vm.uiState.first { it.selectedKey == null }.shown.items.map { it.itemId })
        vm.select("play:s/A")
        repo.rows.value = emptyList()
        assertNull(vm.uiState.first { it.rows?.isEmpty() == true }.selectedKey)
    }

    @Test fun aStateBuiltBeforeATapDoesNotCloseTheSeriesItOpens() = runTest {
        // why: on this Main a built state waits its turn, so the tap can come before it arrives
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val repo = FakeDownloads(listOf(chapter("1", 1.0)))
            val vm = viewModel(repo)
            runCurrent()
            repo.rows.value = listOf(chapter("1", 1.0), chapter("2", 2.0))
            vm.select("s/A")
            runCurrent()
            assertEquals("s/A", vm.uiState.value.selectedKey)
        } finally {
            // why: reset joins the ViewModel's work, which needs a Main that runs it
            Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        }
    }

    @Test fun deletingOneRowAsksFirstAndAnOpenDialogIsRestored() = runTest {
        val repo = FakeDownloads(listOf(chapter("1", 1.0), chapter("2", 2.0)))
        val handle = SavedStateHandle()
        val vm = viewModel(repo, handle)
        vm.askDelete(repo.rows.value.first())
        assertEquals("1", vm.uiState.first { it.confirmDelete != null }.confirmDelete?.itemId)
        assertEquals("1", viewModel(repo, handle.restored()).uiState.first { it.confirmDelete != null }.confirmDelete?.itemId)
        vm.dismissDelete()
        assertNull(vm.uiState.first { it.confirmDelete == null }.confirmDelete)
        assertTrue(repo.calls.isEmpty())
        vm.delete(repo.rows.value.first())
        assertEquals(listOf("delete 1"), repo.calls)
        assertEquals(listOf("2"), vm.uiState.first { it.rows?.size == 1 }.rows?.map { it.itemId })
    }

    @Test fun readChaptersAreAskedAboutOnlyWhileTheirSeriesIsOpen() = runTest {
        val repo = FakeDownloads(listOf(chapter("1", 1.0), chapter("2", 2.0)))
        val vm = viewModel(repo)
        vm.select("s/A")
        vm.askRead(repo.rows.value.take(1))
        assertEquals(listOf("1"), vm.uiState.first { it.confirmRead.isNotEmpty() }.confirmRead.map { it.itemId })
        vm.select(null)
        assertTrue(vm.uiState.first { it.selectedKey == null }.confirmRead.isEmpty())
    }

    @Test fun deletingAllAsksFirstAndDismissClosesTheDialog() = runTest {
        val repo = FakeDownloads(listOf(chapter("1", 1.0)))
        val vm = viewModel(repo)
        vm.select("s/A")
        vm.askAll()
        assertTrue(vm.uiState.first { it.confirmAll }.confirmAll)
        vm.dismissAll()
        assertEquals(false, vm.uiState.first { !it.confirmAll }.confirmAll)
        vm.deleteAll(repo.rows.value)
        assertEquals(listOf("deleteAll 1"), repo.calls)
    }

    @Test fun readRowsAreWhatTheRepositoryAnswers() = runTest {
        val repo = FakeDownloads(listOf(chapter("1", 1.0)), read = listOf(chapter("1", 1.0)))
        assertEquals(listOf("1"), viewModel(repo).readRows(repo.rows.value).map { it.itemId })
    }

    @Test fun eachActionReachesTheRepository() = runTest {
        val repo = FakeDownloads(listOf(chapter("1", 1.0, DownloadStatus.RUNNING)))
        val vm = viewModel(repo)
        val row = repo.rows.value.single()
        vm.pause(row)
        vm.resume(row)
        vm.cancel(row)
        vm.pin(row, true)
        vm.pauseAll(listOf(row))
        vm.resumeAll(listOf(row))
        vm.cancelAll(listOf(row))
        assertEquals(listOf("pause 1", "resume 1", "cancel 1", "pin 1 true", "pauseAll 1", "resumeAll 1", "cancelAll 1"), repo.calls)
    }

    @Test fun eachRowCarriesItsItemStateByItsKey() = runTest {
        val state = viewModel(FakeDownloads(listOf(chapter("1", 1.0)))).uiState.first { it.rows != null }
        assertEquals("1", state.items.getValue("s/1").item.itemId)
    }

    @Test fun theViewButtonsPickIsStoredForDownloads() = runTest {
        val vm = viewModel(FakeDownloads(listOf(chapter("1", 1.0))))
        assertTrue(vm.uiState.first { it.rows != null }.density.list)
        vm.setDensity(FeedDensity.AUTO)
        assertFalse(vm.uiState.first { !it.density.list }.density.list)
        assertEquals(FeedDensity.AUTO, graph.prefs.pref(LayoutScreen.DOWNLOADS.pref).first { it?.list == false })
    }

    @Test fun theSubtitlesAskedForAreFetchedAndTheDialogCloses() = runTest {
        val video = chapter("v", 1.0).copy(type = ContentType.VIDEO)
        val french = Subtitle("u", "fr")
        val repo = FakeDownloads(listOf(video))
        repo.offered = DownloadSubtitles(emptyList(), listOf(Subtitle("e", "es"), french))
        val vm = downloadsViewModel(repo)
        vm.askSubtitles(video, blurred = true)
        assertEquals(true, vm.subtitlePick.value?.blurred)
        runCurrent()
        assertEquals(listOf("es", "fr"), vm.subtitlePick.value?.found?.offered?.map { it.language })
        vm.pickSubtitle(1)
        vm.fetchSubtitles()
        runCurrent()
        assertEquals(listOf("addSubtitles v fr"), repo.calls)
        assertNull(vm.subtitlePick.value)
        assertEquals(1, vm.subtitlesSaved.value)
    }

    @Test fun aSourceThatFailsSaysSoInTheDialog() = runTest {
        val video = chapter("v", 1.0).copy(type = ContentType.VIDEO)
        val vm = downloadsViewModel(FakeDownloads(listOf(video)))
        vm.askSubtitles(video)
        runCurrent()
        assertEquals("no subtitles here", vm.subtitlePick.value?.error)
        vm.dismissSubtitles()
        assertNull(vm.subtitlePick.value)
    }
}
