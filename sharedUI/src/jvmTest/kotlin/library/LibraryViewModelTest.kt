package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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

/** LibraryViewModel (docs/ui.md): the section, pane and tracking list Library keeps, and what its SavedStateHandle restores. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    @Test fun startsOnTheStartSectionWithTheDetailShown() {
        val s = LibraryViewModel(SavedStateHandle()).uiState.value
        assertNull(s.picked)
        assertTrue(s.onSection)
        assertEquals(TrackStatus.CURRENT, s.trackStatus)
    }

    @Test fun pickingAStatusOpensTrackingAndClearsTheTag() = runTest {
        val vm = LibraryViewModel(SavedStateHandle())
        vm.pickTag("fav")
        vm.showList()
        vm.pickStatus(TrackStatus.COMPLETED)
        // why: the state is only live while something collects it, as the screen does
        val s = vm.uiState.first { it.picked != null }
        assertEquals(LibrarySection.TRACKING, s.picked)
        assertEquals(TrackStatus.COMPLETED, s.trackStatus)
        assertNull(s.trackTag)
        assertTrue(s.onSection)
    }

    @Test fun theStateIsRestoredFromTheSavedState() {
        val handle = SavedStateHandle()
        val vm = LibraryViewModel(handle)
        vm.select(LibrarySection.QUEUE)
        vm.showList()
        val restored = SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null)
        val s = LibraryViewModel(restored).uiState.value
        assertEquals(LibrarySection.QUEUE, s.picked)
        assertEquals(false, s.onSection)
    }
}
