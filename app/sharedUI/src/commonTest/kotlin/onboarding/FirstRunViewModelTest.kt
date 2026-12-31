package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRunPref
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Destination
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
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
import kotlin.test.assertFalse

/** When the introduction shows and where leaving it goes (docs/ui.md). */
@OptIn(ExperimentalCoroutinesApi::class)
class FirstRunViewModelTest : UiTest() {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private fun viewModel(lib: TestGraph, handle: SavedStateHandle = SavedStateHandle()) = FirstRunViewModel(handle, lib.prefs, lib.extensions).also { made += it }

    private suspend fun install(lib: TestGraph) {
        lib.db.extensions().insertRepos(listOf(Repo("https://repo.example.org", "key")))
        lib.db.extensions().upsertInstalled(InstalledExtension("t.ext", "https://repo.example.org", "Test", "1", "{}", "", ""))
    }

    /** Leaves the introduction of [lib] after [before], and returns where it went. */
    private suspend fun left(lib: TestGraph, before: (FirstRunViewModel) -> Unit = {}): Destination {
        lib.prefs.set(FirstRunPref, FirstRun.DUE)
        val vm = viewModel(lib)
        vm.open.first { it }
        before(vm)
        var landed: Destination? = null
        vm.leave { landed = it }
        vm.open.first { !it }
        assertEquals(FirstRun.SEEN, lib.prefs.prefValue(FirstRunPref))
        return checkNotNull(landed)
    }

    @Test fun itShowsOnlyWhileItIsDue() = runTest {
        val lib = testGraph()
        val vm = viewModel(lib)
        assertFalse(vm.open.first())
        lib.prefs.set(FirstRunPref, FirstRun.DUE)
        vm.open.first { it }
        lib.prefs.set(FirstRunPref, FirstRun.SEEN)
        vm.open.first { !it }
    }

    @Test fun withNothingSetUpItLandsOnTheFeed() = runTest { assertEquals(Destination.Feed, left(testGraph())) }

    @Test fun withSourcesInstalledItLandsOnBrowse() = runTest {
        val lib = testGraph()
        install(lib)
        assertEquals(Destination.Browse, left(lib))
    }

    @Test fun afterAnImportItLandsOnTheFeedAlsoWithSources() = runTest {
        val lib = testGraph()
        install(lib)
        assertEquals(Destination.Feed, left(lib) { it.imported() })
    }

    @Test fun settingsOpensItAgainAndItSurvivesTheProcess() = runTest {
        val lib = testGraph()
        lib.prefs.set(FirstRunPref, FirstRun.SEEN)
        val handle = SavedStateHandle()
        val vm = viewModel(lib, handle)
        vm.reopen()
        vm.open.first { it }
        viewModel(lib, handle).open.first { it }
        vm.close()
        vm.open.first { !it }
        assertEquals(FirstRun.SEEN, lib.prefs.prefValue(FirstRunPref))
    }

    @Test fun theStepSurvivesTheProcessAndStartsOverTheNextTime() = runTest {
        val lib = testGraph()
        lib.prefs.set(FirstRunPref, FirstRun.SEEN)
        val handle = SavedStateHandle()
        val vm = viewModel(lib, handle)
        vm.reopen()
        vm.turned(2)
        assertEquals(2, viewModel(lib, handle).step.value)
        vm.close()
        vm.reopen()
        assertEquals(0, vm.step.value)
    }

    @Test fun puttingItAwayMarksItSeen() = runTest {
        val lib = testGraph()
        lib.prefs.set(FirstRunPref, FirstRun.DUE)
        val vm = viewModel(lib)
        vm.open.first { it }
        vm.putAway()
        vm.open.first { !it }
        assertEquals(FirstRun.SEEN, lib.prefs.prefValue(FirstRunPref))
    }

    @Test fun whatWasBroughtIsShownUntilItCloses() = runTest {
        val lib = testGraph()
        lib.prefs.set(FirstRunPref, FirstRun.DUE)
        val vm = viewModel(lib)
        vm.open.first { it }
        var imported = 0
        vm.told(Shortcut.PODCASTS, "Added 2") { imported++ }
        vm.told(null, "Unknown file") { imported++ }
        assertEquals(mapOf(Shortcut.PODCASTS to "Added 2"), vm.brought.value.done)
        assertEquals("Unknown file", vm.brought.value.message)
        assertEquals(1, imported)
        vm.close()
        assertEquals(Brought(), vm.brought.value)
    }
}
