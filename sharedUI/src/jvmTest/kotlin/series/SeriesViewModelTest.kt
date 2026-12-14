package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedui.seriesHandleOf
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedui.testSeriesViewModel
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SeriesViewModel over the test library's repositories (docs/ui.md): what the page shows, the open dialogs that survive process death in its SavedStateHandle, and the settings and items it reads. */
@OptIn(ExperimentalCoroutinesApi::class)
class SeriesViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        made.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private val route = SeriesRoute("s.ext", "m", "Title")

    private fun TestScope.viewModel(
        handle: SavedStateHandle = seriesHandleOf(route),
        library: Library = testLibrary(),
        series: SeriesRepository = library.seriesRepository,
    ): SeriesViewModel = testSeriesViewModel(library, route, handle, series).also { vm ->
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
    }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun startsWithNothingLoadedAndNoDialog() {
        val state = testSeriesViewModel(testLibrary(), route).also { made += it }.uiState.value
        assertNull(state.info)
        assertTrue(state.dialogs.isEmpty())
        assertTrue(state.hasCopy)
    }

    @Test fun loadsTheSeriesAsNeitherFollowedNorTracked() = runTest {
        val state = viewModel().uiState.first { it.info != null }
        assertFalse(state.followed)
        assertNull(state.tracked)
    }

    @Test fun showsAndHidesADialog() = runTest {
        val vm = viewModel()
        vm.show(SeriesDialog.EDIT)
        assertTrue(vm.uiState.first { it.shows(SeriesDialog.EDIT) }.shows(SeriesDialog.EDIT))
        vm.hide(SeriesDialog.EDIT)
        assertFalse(vm.uiState.first { !it.shows(SeriesDialog.EDIT) }.shows(SeriesDialog.EDIT))
    }

    @Test fun theOpenDialogsAreRestoredFromTheSavedState() = runTest {
        val handle = seriesHandleOf(route)
        viewModel(handle).show(SeriesDialog.LINK)
        val vm = viewModel(handle.restored())
        assertEquals(setOf(SeriesDialog.LINK), vm.uiState.first { it.dialogs.isNotEmpty() }.dialogs)
    }

    @Test fun theFollowDialogsGroupsLoadOnlyWhileItIsOpen() = runTest {
        val vm = viewModel()
        assertNull(vm.uiState.first { it.info != null }.items.grouped)
        vm.show(SeriesDialog.FOLLOW)
        assertNotNull(vm.uiState.first { it.items.grouped != null }.items.grouped)
        vm.hide(SeriesDialog.FOLLOW)
        assertNull(vm.uiState.first { it.items.grouped == null }.items.grouped)
    }

    @Test fun onlyTheTrackersSignedInToAreOffered() = runTest {
        val library = testLibrary()
        val vm = viewModel(library = library)
        assertEquals(emptyList(), vm.uiState.first { it.info != null }.items.trackers)
        library.prefs.set(trackerAccountPref(TrackerService.ANILIST), TrackerAccount("tok", null, Long.MAX_VALUE, "me", "cid"))
        assertEquals(listOf(TrackerService.ANILIST), vm.uiState.first { it.items.trackers.isNotEmpty() }.items.trackers)
    }

    @Test fun theViewButtonsPickIsStoredForSeriesPages() = runTest {
        val library = testLibrary()
        val vm = viewModel(library = library)
        vm.setDensity(FeedDensity(list = true))
        assertTrue(vm.uiState.first { it.settings.density.list }.settings.density.list)
        assertEquals(FeedDensity(list = true), library.prefs.pref(LayoutScreen.SERIES.pref).first { it != null })
    }

    @Test fun turningSfwModeOffStoresIt() = runTest {
        val library = testLibrary()
        library.prefs.set(SfwModePref, true)
        viewModel(library = library).sfwOff()
        assertFalse(library.prefs.pref(SfwModePref).first { !it })
    }

    @Test fun aLoadAsksTheSourceOnceAndARefreshOnceMore() = runTest {
        val library = testLibrary()
        var calls = 0
        val counted = object : SeriesRepository by library.seriesRepository {
            override suspend fun info(source: String, seriesId: String): SeriesInfo = library.seriesRepository.info(source, seriesId).also { calls++ }
        }
        val vm = viewModel(library = library, series = counted)
        vm.uiState.first { it.info != null }
        assertEquals(1, calls)
        vm.refresh()
        vm.uiState.first { it.reload == 1 && calls == 2 }
        assertEquals(2, calls)
    }

    @Test fun theBellSetsHowTheFollowedSeriesNotifies() = runTest {
        val db = testDatabase()
        db.subscriptions().insertIgnore(listOf(Subscription(route.source, route.seriesId, "Title", kind = SubscriptionKind.SERIES)))
        val vm = viewModel(library = testLibrary(db))
        vm.uiState.first { it.subscription != null }
        vm.setNotify(NotifyMode.ALWAYS)
        assertEquals(NotifyMode.ALWAYS, vm.uiState.first { it.subscription?.notify == NotifyMode.ALWAYS }.subscription?.notify)
    }
}
