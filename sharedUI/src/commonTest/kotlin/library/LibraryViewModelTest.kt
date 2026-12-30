package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.torrentLink
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StartSectionPref
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** LibraryViewModel (docs/ui.md): the section, pane and tracking list Library keeps, and what its SavedStateHandle restores. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val graph = testGraph()

    private fun libraryViewModel(handle: SavedStateHandle = SavedStateHandle()) = LibraryViewModel(handle, graph.prefs, sectionContentGate(graph), graph.localBooks, sectionKeptMedia(graph), graph.get(), graph.get(), graph.get(), graph.history).also { made += it }

    @Test fun startsOnTheTilesOfTheListWithEveryWorkPicked() {
        val s = libraryViewModel().uiState.value
        assertNull(s.picked)
        assertEquals(LibrarySection.WORKS, s.start)
        assertFalse(s.onSection)
        assertNull(s.tag)
    }

    @Test fun torrentsThatTheLimitHidesAreNotCounted() = runTest {
        graph.get<AddedTorrents>().add(assertNotNull(torrentLink("magnet:?xt=urn:btih:${"a".repeat(40)}")))
        val counts = libraryViewModel().counts
        assertEquals(1, counts.first { it.torrents != 0 }.torrents)
        graph.prefs.set(MaxContentRatingPref, ContentRating.SAFE)
        assertEquals(0, counts.first { it.torrents != 1 }.torrents)
    }

    @Test fun aStartSectionOfTheUsersOwnOpensInPlaceOfTheTiles() = runTest {
        graph.prefs.set(StartSectionPref, LibrarySection.MUSIC)
        graph.prefs.prefState(StartSectionPref).first { it == LibrarySection.MUSIC }
        assertTrue(libraryViewModel().uiState.value.onSection)
    }

    // why: Updates left the Library, and a start choice or a saved state that names it still has to open
    @Test fun aStartChoiceThatNamedUpdatesOpensAllWorks() = runTest {
        graph.db.settings().put(Setting(StartSectionPref.key, "UPDATES"))
        assertEquals(LibrarySection.WORKS, graph.prefs.pref(StartSectionPref).first())
    }

    @Test fun aSavedStateThatNamedUpdatesFallsBackToTheStartSection() = runTest {
        val s = libraryViewModel(SavedStateHandle(mapOf("picked" to "UPDATES"))).uiState.value
        assertNull(s.picked)
        assertFalse(s.onSection)
    }

    @Test fun theInProgressStartChoiceKeepsItsStoredName() = runTest {
        graph.db.settings().put(Setting(StartSectionPref.key, "TRACKING"))
        assertEquals(LibrarySection.TRACKING, graph.prefs.pref(StartSectionPref).first())
    }

    @Test fun aListOpensInMyListsWhichHasThemAllOnceItIsClosed() = runTest {
        val vm = libraryViewModel()
        vm.pickTag("fav")
        // why: the state is only live while something collects it, as the screen does
        val open = vm.uiState.first { it.picked != null }
        assertEquals(LibrarySection.LISTS, open.picked)
        assertEquals("fav", open.tag)
        assertTrue(open.onSection)
        vm.setTag("calm")
        assertEquals(LibrarySection.LISTS, vm.uiState.first { it.tag == "calm" }.picked)
        vm.setTag(null)
        assertEquals(LibrarySection.LISTS, vm.uiState.first { it.tag == null }.picked)
    }

    @Test fun aListByRulesOpensInMyListsInPlaceOfTheOneMadeByHand() = runTest {
        val handle = SavedStateHandle()
        val vm = libraryViewModel(handle)
        vm.pickTag("fav")
        vm.pickRules("RULES:1")
        val open = vm.uiState.first { it.rules != null }
        assertEquals(LibraryUiState(LibrarySection.LISTS, onSection = true, rules = "RULES:1"), open)
        assertEquals("RULES:1", libraryViewModel(SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null)).uiState.value.rules)
        vm.pickTag("fav")
        assertNull(vm.uiState.first { it.tag == "fav" }.rules)
        vm.pickRules("RULES:1")
        vm.setTag(null)
        assertNull(vm.uiState.first { it.rules == null }.tag)
    }

    @Test fun myListsOpensOnAllOfThemAndAnotherSectionLeavesTheOpenOne() = runTest {
        val vm = libraryViewModel()
        vm.pickTag("fav")
        vm.select(LibrarySection.QUEUE)
        assertEquals("fav", vm.uiState.first { it.picked == LibrarySection.QUEUE }.tag)
        vm.select(LibrarySection.LISTS)
        assertNull(vm.uiState.first { it.picked == LibrarySection.LISTS }.tag)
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
        graph.prefs.set(StartSectionPref, LibrarySection.DOWNLOADS)
        // why: the settings load in the background, so the stored value is awaited before the ViewModel reads it as its first frame
        graph.prefs.prefState(StartSectionPref).first { it == LibrarySection.DOWNLOADS }
        assertEquals(LibrarySection.DOWNLOADS, libraryViewModel().uiState.value.start)
    }
}
