package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseTypePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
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

/** MediaPageViewModel (docs/ui.md): the part, the search and the order of a type of media's page, and what its SavedStateHandle restores. */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaPageViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val graph = testGraph()

    private fun page(handle: SavedStateHandle = SavedStateHandle()) = MediaPageViewModel(
        FeedKind.MUSIC,
        handle,
        sectionKeptMedia(graph),
        graph.prefs,
        sectionItemStatus(graph),
        sectionDensity(graph),
        sectionItemActions(graph),
        UnconfinedTestDispatcher(),
    ).also { made += it }

    private suspend fun like(vararg titles: String) = titles.forEach { graph.playlistRepository.toggleBuiltin(BuiltinPlaylist.LIKED, PlayItem("x", it, ContentType.MUSIC, it, "https://x.test/$it")) }

    private suspend fun MediaPageViewModel.titles(until: (MediaPageUiState) -> Boolean) = uiState.first { it.kept != null && until(it) }.shown.all.map { it.title }

    @Test fun theSearchAndTheOrderChangeWhatIsShownAndNotWhatIsKept() = runTest {
        like("Beta", "alpha", "Gamma")
        val vm = page()
        vm.sortBy(MediaSort.TITLE)
        assertEquals(listOf("alpha", "Beta", "Gamma"), vm.titles { it.sort == MediaSort.TITLE })
        vm.search("gam")
        assertEquals(listOf("Gamma"), vm.titles { it.query == "gam" })
        assertEquals(3, vm.uiState.first { it.query == "gam" }.kept?.all?.size)
    }

    @Test fun thePartTheSearchAndTheOrderSurviveProcessDeath() = runTest {
        val handle = SavedStateHandle()
        page(handle).run {
            pick(MediaPart.LIKED)
            search("beta")
            sortBy(MediaSort.CREATOR)
        }
        val restored = page(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))
        assertEquals("beta", restored.query)
        val state = restored.uiState.value
        assertEquals(Triple(MediaPart.LIKED, "beta", MediaSort.CREATOR), Triple(state.part, state.query, state.sort))
    }

    @Test fun aSavedNameThatNoLongerExistsFallsBackToTheFirstPage() {
        val state = page(SavedStateHandle(mapOf("part" to "GONE", "sort" to "GONE"))).uiState.value
        assertEquals(MediaPart.ALL to MediaSort.RECENT, state.part to state.sort)
    }

    @Test fun lookingForSomeOpensBrowseOnTheType() = runTest {
        page().browse(ContentType.MUSIC)
        assertEquals(ContentType.MUSIC, graph.prefs.pref(BrowseTypePref).first())
    }
}
