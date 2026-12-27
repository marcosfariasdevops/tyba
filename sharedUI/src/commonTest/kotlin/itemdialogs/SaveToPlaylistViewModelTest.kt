package io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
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

/** SaveToPlaylistViewModel (docs/ui.md): which playlists hold the item, toggling it, and the filter text restored from the SavedStateHandle. */
// why: PlaylistRepository is too large to fake for these cases, so the ViewModel runs over the real in-memory repository of testGraph()
@OptIn(ExperimentalCoroutinesApi::class)
class SaveToPlaylistViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private val item = PlayItem("rss", "v1", ContentType.VIDEO, "A video", "https://x/v1", "c1", "Chan", null)

    private fun TestScope.viewModel(repo: PlaylistRepository, handle: SavedStateHandle = SavedStateHandle()): SaveToPlaylistViewModel = SaveToPlaylistViewModel(repo, handle, item).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun playlistsAreNullUntilTheFirstQueryAnswers() {
        assertNull(SaveToPlaylistViewModel(testGraph().playlistRepository, SavedStateHandle(), item).uiState.value.playlists)
    }

    @Test fun setPutsTheItemInAndTakesItOut() = runTest {
        val repo = testGraph().playlistRepository
        val id = repo.createPlaylist("Mine")
        val vm = viewModel(repo)
        vm.set(id, true)
        assertTrue(id in vm.uiState.first { id in it.containing }.containing)
        vm.set(id, false)
        assertTrue(vm.uiState.first { id !in it.containing && it.playlists != null }.containing.isEmpty())
    }

    @Test fun createSavesTheItemToTheNewPlaylistAndClearsTheFilter() = runTest {
        val repo = testGraph().playlistRepository
        val vm = viewModel(repo)
        vm.filter("Fre")
        vm.create("Fresh")
        val state = vm.uiState.first { it.containing.isNotEmpty() }
        assertEquals("Fresh", state.playlists.orEmpty().first { it.playlist.id in state.containing }.playlist.name)
        assertEquals("", vm.query)
    }

    @Test fun theFilterAndTheNameDialogAreRestoredFromTheSavedState() = runTest {
        val repo = testGraph().playlistRepository
        val handle = SavedStateHandle()
        val vm = viewModel(repo, handle)
        vm.filter("need")
        vm.naming(true)
        val again = viewModel(repo, handle.restored())
        assertEquals("need", again.query)
        assertTrue(again.uiState.first { it.naming }.naming)
    }
}
