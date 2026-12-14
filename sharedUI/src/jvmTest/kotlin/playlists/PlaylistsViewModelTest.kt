package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionInstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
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
// why: PlaylistRepository is too large to fake for these cases, so the ViewModel runs over the real in-memory repository of testLibrary()
@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistsViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        made.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private val library = testLibrary()

    private fun playlistsViewModel(repo: PlaylistRepository, handle: SavedStateHandle = SavedStateHandle()) = PlaylistsViewModel(
        repo,
        handle,
        library.prefs,
        sectionItemStatus(library),
        sectionInstalledSources(library),
        sectionDensity(library),
        sectionContentGate(library),
        sectionItemActions(library),
    ).also { made += it }

    private fun TestScope.viewModel(repo: PlaylistRepository, handle: SavedStateHandle = SavedStateHandle()): PlaylistsViewModel = playlistsViewModel(repo, handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun playlistsAreNullUntilTheFirstQueryAnswers() {
        assertNull(playlistsViewModel(library.playlistRepository).uiState.value.playlists)
    }

    @Test fun createdPlaylistsAreListed() = runTest {
        val repo = library.playlistRepository
        val vm = viewModel(repo)
        vm.create("Mine")
        assertTrue("Mine" in uiNames(vm))
    }

    private suspend fun uiNames(vm: PlaylistsViewModel) = vm.uiState.first { s -> s.playlists.orEmpty().any { it.playlist.name == "Mine" } }.playlists.orEmpty().map { it.playlist.name }

    @Test fun theOpenPlaylistAndFolderAreRestoredFromTheSavedState() = runTest {
        val repo = library.playlistRepository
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
        val repo = library.playlistRepository
        val id = repo.createPlaylist("Mine")
        val vm = viewModel(repo)
        vm.open(id)
        vm.uiState.first { it.open == id }
        repo.deletePlaylist(id)
        assertNull(vm.uiState.first { it.open == null && it.playlists?.none { s -> s.playlist.id == id } == true }.open)
    }

    @Test fun aDialogIsRestoredWithItsPlaylist() = runTest {
        val repo = library.playlistRepository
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
        val repo = library.playlistRepository
        val vm = viewModel(repo)
        vm.createFolder("Work")
        val state = vm.uiState.first { it.folder != null }
        assertEquals(listOf("Work"), state.folders.map { it.folder.name })
        assertEquals(state.folders.single().folder.id, state.folder)
    }

    @Test fun cloneOpensTheCopy() = runTest {
        val repo = library.playlistRepository
        val id = repo.createPlaylist("Mine")
        val vm = viewModel(repo)
        val playlist = vm.uiState.first { s -> s.playlists.orEmpty().any { it.playlist.id == id } }.playlists.orEmpty().first { it.playlist.id == id }.playlist
        vm.clone(playlist, "Copy")
        val state = vm.uiState.first { s -> s.open != null && s.open != id }
        assertEquals("Copy", state.playlists.orEmpty().first { it.playlist.id == state.open }.playlist.name)
    }
}
