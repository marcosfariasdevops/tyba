package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A [DownloadsRepository] over a list in memory that records what the ViewModel asks of it. */
// why: the interface is small and lives in the UI module, so its fake sits with the test that uses it
private class FakeDownloads(rows: List<DownloadEntry> = emptyList(), var read: List<DownloadEntry> = emptyList()) : DownloadsRepository {
    val rows = MutableStateFlow(rows)
    val calls = mutableListOf<String>()

    override fun downloads(): Flow<List<DownloadEntry>> = rows

    override suspend fun pause(source: String, itemId: String) {
        calls += "pause $itemId"
    }

    override suspend fun resume(source: String, itemId: String) {
        calls += "resume $itemId"
    }

    override suspend fun cancel(source: String, itemId: String) {
        calls += "cancel $itemId"
    }

    override suspend fun delete(source: String, itemId: String) {
        calls += "delete $itemId"
        rows.value = rows.value.filterNot { it.source == source && it.itemId == itemId }
    }

    override suspend fun setPinned(source: String, itemId: String, pinned: Boolean) {
        calls += "pin $itemId $pinned"
    }

    override suspend fun pauseAll(rows: List<DownloadEntry>) {
        calls += "pauseAll " + rows.joinToString { it.itemId }
    }

    override suspend fun resumeAll(rows: List<DownloadEntry>) {
        calls += "resumeAll " + rows.joinToString { it.itemId }
    }

    override suspend fun cancelAll(rows: List<DownloadEntry>) {
        calls += "cancelAll " + rows.joinToString { it.itemId }
    }

    override suspend fun deleteAll(rows: List<DownloadEntry>) {
        calls += "deleteAll " + rows.joinToString { it.itemId }
        val gone = rows.map { it.itemId }.toSet()
        this.rows.value = this.rows.value.filterNot { it.itemId in gone }
    }

    override suspend fun readRows(rows: List<DownloadEntry>): List<DownloadEntry> = read
}

/** DownloadsViewModel over a fake repository (docs/ui.md): what Downloads shows, and the state that survives process death in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloadsViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private fun chapter(id: String, number: Double, status: DownloadStatus = DownloadStatus.DONE) = DownloadEntry(
        "s", id, ContentType.COMIC, "Chapter $id", "u", kind = DownloadKind.MANUAL, status = status, createdAtMillis = 1, entry = EntryRef("A", "Series A", "v1", 1, number),
    )

    private val cap = MutableStateFlow(5L)

    private fun TestScope.viewModel(repo: FakeDownloads, handle: SavedStateHandle = SavedStateHandle()): DownloadsViewModel = DownloadsViewModel(repo, { cap }, handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun rowsAreNullUntilTheFirstQueryAnswers() {
        assertNull(DownloadsViewModel(FakeDownloads(listOf(chapter("1", 1.0))), { cap }, SavedStateHandle()).uiState.value.rows)
    }

    @Test fun rowsComeWithTheirSeriesAndTheCap() = runTest {
        val vm = viewModel(FakeDownloads(listOf(chapter("1", 1.0), chapter("2", 2.0))))
        val state = vm.uiState.first { it.rows != null }
        assertEquals(2, state.rows?.size)
        assertEquals(listOf("s/A"), state.series.map { it.key })
        assertEquals(5L, state.cap)
    }

    @Test fun theFilterIsKeptInTheSavedState() = runTest {
        val repo = FakeDownloads(listOf(chapter("1", 1.0)))
        val handle = SavedStateHandle()
        viewModel(repo, handle).setFilter(DownloadFilter.IN_PROGRESS)
        assertEquals(DownloadFilter.IN_PROGRESS, viewModel(repo, handle.restored()).uiState.first { it.rows != null }.filter)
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
}
