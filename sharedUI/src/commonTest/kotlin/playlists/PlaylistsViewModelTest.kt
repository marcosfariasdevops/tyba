package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistResume
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionInstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/**
 * PlaylistsViewModel (docs/ui.md): what Library › Playlists shows and the state that survives process death in its SavedStateHandle.
 */
// why: PlaylistRepository is too large to fake for these cases, so the ViewModel runs over the real in-memory repository of testGraph()
@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistsViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val graph = testGraph()

    private fun playlistsViewModel(repo: PlaylistRepository, handle: SavedStateHandle = SavedStateHandle()) = PlaylistsViewModel(
        repo,
        handle,
        graph.prefs,
        sectionItemStatus(graph),
        sectionInstalledSources(graph),
        sectionDensity(graph),
        sectionContentGate(graph),
        sectionItemActions(graph),
        graph.history,
    ).also { made += it }

    private fun TestScope.viewModel(repo: PlaylistRepository, handle: SavedStateHandle = SavedStateHandle()): PlaylistsViewModel = playlistsViewModel(repo, handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun playlistsAreNullUntilTheFirstQueryAnswers() {
        assertNull(playlistsViewModel(graph.playlistRepository).uiState.value.playlists)
    }

    @Test fun createdPlaylistsAreListed() = runTest {
        val repo = graph.playlistRepository
        val vm = viewModel(repo)
        vm.create("Mine")
        assertTrue("Mine" in uiNames(vm))
    }

    private suspend fun uiNames(vm: PlaylistsViewModel) = vm.uiState.first { s -> s.playlists.orEmpty().any { it.playlist.name == "Mine" } }.playlists.orEmpty().map { it.playlist.name }

    @Test fun theOpenPlaylistAndFolderAreRestoredFromTheSavedState() = runTest {
        val repo = graph.playlistRepository
        val id = repo.createPlaylist("Mine")
        val folder = repo.createFolder("Work")
        val handle = SavedStateHandle()
        val vm = viewModel(repo, handle)
        vm.open(id)
        vm.pickFolder(folder)
        assertEquals(id, vm.uiState.first { it.open == id && it.folder == folder }.open)
        val again = viewModel(repo, handle.restored())
        val state = again.uiState.first { it.open == id }
        assertEquals(folder, state.folder)
    }

    @Test fun anOpenPlaylistThatIsGoneFallsBackToTheGrid() = runTest {
        val repo = graph.playlistRepository
        val id = repo.createPlaylist("Mine")
        val vm = viewModel(repo)
        vm.open(id)
        vm.uiState.first { it.open == id }
        repo.deletePlaylist(id)
        assertNull(vm.uiState.first { it.open == null && it.playlists?.none { s -> s.playlist.id == id } == true }.open)
    }

    @Test fun aDialogIsRestoredWithItsPlaylist() = runTest {
        val repo = graph.playlistRepository
        val id = repo.createPlaylist("Mine")
        val handle = SavedStateHandle()
        val vm = viewModel(repo, handle)
        val playlist = vm.uiState.first { s -> s.playlists.orEmpty().any { it.playlist.id == id } }.playlists.orEmpty().first { it.playlist.id == id }.playlist
        vm.showDialog(PlaylistDialog.Rename(playlist))
        val again = viewModel(repo, handle.restored())
        assertEquals(PlaylistDialog.Rename(playlist), again.uiState.first { it.dialog != null }.dialog)
        again.showDialog(null)
        assertNull(again.uiState.first { it.dialog == null }.dialog)
    }

    @Test fun creatingAFolderPicksIt() = runTest {
        val repo = graph.playlistRepository
        val vm = viewModel(repo)
        vm.createFolder("Work")
        val state = vm.uiState.first { it.folder != null }
        assertEquals(listOf("Work"), state.folders.map { it.folder.name })
        assertEquals(state.folders.single().folder.id, state.folder)
    }

    @Test fun theOpenPlaylistKnowsWhereItGoesOn() = runTest {
        val repo = graph.playlistRepository
        val first = PlayItem("rss", "v1", ContentType.VIDEO, "First", "https://h/v1")
        val id = repo.createPlaylist("Mine")
        repo.addToPlaylist(id, first)
        repo.addToPlaylist(id, first.copy(itemId = "v2", title = "Second"))
        graph.history.markWatched(first)
        val vm = viewModel(repo)
        vm.open(id)
        assertEquals(PlaylistResume(1), vm.uiState.first { it.resume != null }.resume)
    }

    @Test fun whatTheUserLikedHasNoPlaceToGoOnFrom() = runTest {
        val repo = graph.playlistRepository
        val liked = PlayItem("rss", "v1", ContentType.VIDEO, "First", "https://h/v1")
        repo.toggleBuiltin(BuiltinPlaylist.LIKED, liked)
        graph.history.recordProgress(liked, 60_000, 600_000, live = false)
        val vm = viewModel(repo)
        val id = vm.uiState.first { s -> s.playlists.orEmpty().any { it.playlist.builtin == BuiltinPlaylist.LIKED } }.playlists.orEmpty().first { it.playlist.builtin == BuiltinPlaylist.LIKED }.playlist.id
        vm.open(id)
        val state = vm.uiState.first { !it.items.isNullOrEmpty() && it.itemUis.values.any { ui -> ui.status.progress != null } }
        assertNull(state.resume)
    }

    @Test fun cloneOpensTheCopy() = runTest {
        val repo = graph.playlistRepository
        val id = repo.createPlaylist("Mine")
        val vm = viewModel(repo)
        val playlist = vm.uiState.first { s -> s.playlists.orEmpty().any { it.playlist.id == id } }.playlists.orEmpty().first { it.playlist.id == id }.playlist
        vm.clone(playlist, "Copy")
        val state = vm.uiState.first { s -> s.open != null && s.open != id }
        assertEquals("Copy", state.playlists.orEmpty().first { it.playlist.id == state.open }.playlist.name)
    }

    @Test fun downloadingAllLeavesAStoppedItemInItsOwnFormat() = runTest {
        val repo = graph.playlistRepository
        val id = repo.createPlaylist("Mine")
        val items = (1..2).map { PlayItem("rss", "v$it", ContentType.VIDEO, "Video $it", "https://h/v$it") }
        items.forEach { repo.addToPlaylist(id, it) }
        graph.db.downloads().upsert(items[0].toDownloadEntry(DownloadKind.MANUAL, audioOnly = true, height = null, nowMillis = 1).copy(status = DownloadStatus.FAILED))
        val vm = viewModel(repo)
        vm.open(id)
        vm.uiState.first { it.itemUis.size == 2 && it.toDownload.size == 2 }
        vm.downloadAll()
        vm.uiState.first { it.itemUis.size == 2 && it.toDownload.isEmpty() }
        assertEquals(mapOf("v1" to true, "v2" to false), graph.db.downloads().list().associate { it.itemId to it.audioOnly })
    }

    @Test fun onlyWhatCanBeDownloadedAndIsNotYetIsLeftToDownload() = runTest {
        val repo = graph.playlistRepository
        val first = PlayItem("rss", "v1", ContentType.VIDEO, "First", "https://h/v1")
        val id = repo.createPlaylist("Mine")
        listOf(first, first.copy(itemId = "v2"), first.copy(itemId = "live", type = ContentType.LIVE)).forEach { repo.addToPlaylist(id, it) }
        val vm = viewModel(repo)
        vm.open(id)
        assertEquals(listOf("v1", "v2"), vm.uiState.first { it.itemUis.size == 3 }.toDownload.map { it.itemId })
        vm.downloadAll()
        assertEquals(emptyList(), vm.uiState.first { it.itemUis.size == 3 && it.toDownload.isEmpty() }.toDownload)
    }
}
