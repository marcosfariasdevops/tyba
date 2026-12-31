package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.TitleOp
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** SmartPlaylistEditorViewModel (docs/ui.md): the draft, when it counts as changed, and its restore from the SavedStateHandle. */
// why: the repositories are too large to fake for these cases, so the ViewModel runs over the real in-memory ones of testGraph()
@OptIn(ExperimentalCoroutinesApi::class)
class SmartPlaylistEditorViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private fun TestScope.viewModel(playlist: Playlist? = null, handle: SavedStateHandle = SavedStateHandle()): SmartPlaylistEditorViewModel {
        val lib = testGraph()
        return SmartPlaylistEditorViewModel(lib.playlistRepository, lib.groups, handle, SmartEditorStart(playlist)).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }
    }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun aFreshDraftIsNotChangedUntilEdited() = runTest {
        val vm = viewModel()
        assertFalse(vm.dirty)
        vm.rename("Mine")
        assertTrue(vm.dirty)
    }

    @Test fun addingATitleConditionChangesTheDraft() = runTest {
        val vm = viewModel()
        vm.addTitle()
        vm.editTitle(0) { it.copy(text = "news") }
        assertTrue(vm.dirty)
        assertEquals(listOf(TitleDraft(TitleOp.CONTAINS, "news", false)), vm.title.toList())
    }

    @Test fun minutesKeepOnlyDigits() = runTest {
        val vm = viewModel()
        vm.setMin("1a2")
        assertEquals("12", vm.minMinutes)
    }

    @Test fun theDraftIsRestoredFromTheSavedState() = runTest {
        val handle = SavedStateHandle()
        val vm = viewModel(handle = handle)
        vm.rename("Mine")
        vm.addTitle()
        vm.editTitle(0) { it.copy(op = TitleOp.REGEX, text = "a|b", negate = true) }
        vm.setMax("30")
        vm.setAllChannels(false)
        vm.confirmDiscard(true)
        val again = viewModel(handle = handle.restored())
        assertEquals("Mine", again.name)
        assertEquals(listOf(TitleDraft(TitleOp.REGEX, "a|b", true)), again.title.toList())
        assertEquals("30", again.maxMinutes)
        val state = again.uiState.value
        assertFalse(state.allChannels)
        assertTrue(state.confirmDiscard)
    }

    @Test fun saveCreatesTheSmartPlaylist() = runTest {
        val lib = testGraph()
        val vm = SmartPlaylistEditorViewModel(lib.playlistRepository, lib.groups, SavedStateHandle(), SmartEditorStart(null))
        vm.rename("Mine")
        val done = CompletableDeferred<Long>()
        vm.save { done.complete(it) }
        val id = done.await()
        assertTrue(lib.playlistRepository.playlists().first().any { it.playlist.id == id && it.playlist.smart })
    }

    @Test fun aRefusedDraftShowsItsError() = runTest {
        val vm = viewModel()
        vm.rename("Mine")
        vm.addTitle()
        var done: Long? = null
        vm.save { done = it }
        assertNotNull(vm.uiState.first { it.error != null }.error)
        assertEquals(null, done)
    }
}
