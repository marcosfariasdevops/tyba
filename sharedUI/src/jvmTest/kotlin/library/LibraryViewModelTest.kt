package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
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

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        made.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private val library = testLibrary()

    private fun libraryViewModel(handle: SavedStateHandle = SavedStateHandle()) = LibraryViewModel(handle, library.prefs, sectionContentGate(library), library.localBooks).also { made += it }

    @Test fun startsOnTheStartSectionWithTheDetailShown() {
        val s = libraryViewModel().uiState.value
        assertNull(s.picked)
        assertTrue(s.onSection)
        assertEquals(TrackStatus.CURRENT, s.trackStatus)
    }

    @Test fun pickingAStatusOpensTrackingAndClearsTheTag() = runTest {
        val vm = libraryViewModel()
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
        val vm = libraryViewModel(handle)
        vm.select(LibrarySection.QUEUE)
        vm.showList()
        val restored = SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null)
        val s = libraryViewModel(restored).uiState.value
        assertEquals(LibrarySection.QUEUE, s.picked)
        assertEquals(false, s.onSection)
    }

    @Test fun theStoredStartSectionIsOnTheFirstFrame() = runTest {
        library.prefs.set(StartSectionPref, LibrarySection.DOWNLOADS)
        // why: the settings load in the background, so the stored value is awaited before the ViewModel reads it as its first frame
        library.prefs.prefState(StartSectionPref).first { it == LibrarySection.DOWNLOADS }
        assertEquals(LibrarySection.DOWNLOADS, libraryViewModel().uiState.value.start)
    }

    @Test fun theSfwSwitchIsStoredAndFollowsTheAgeLimit() = runTest {
        library.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
        val vm = libraryViewModel()
        vm.setSfw(true)
        assertEquals(SfwToggle(offered = true, on = true), vm.uiState.first { it.sfw.on }.sfw)
        assertTrue(library.prefs.pref(SfwModePref).first { it })
    }
}
