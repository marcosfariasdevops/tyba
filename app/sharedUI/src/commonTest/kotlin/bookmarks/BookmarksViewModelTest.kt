package io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionDensity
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// why: BookmarkRepository has a dozen methods (highlights, toggles) the section never calls, so a fake would restate the Room one; the in-memory Room repository is the real behaviour
/** BookmarksViewModel over the in-memory repository of testGraph() (docs/ui.md): what Bookmarks shows, and the state that survives process death in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val graph = testGraph()
    private val repo: BookmarkRepository = graph.bookmarkRepository

    private fun item(id: String, channel: String = "c1") = PlayItem("test", id, ContentType.VIDEO, "Title $id", "https://x/$id", creatorId = channel, creatorName = "Chan $channel", durationSeconds = 600)

    private fun bookmarksViewModel(handle: SavedStateHandle = SavedStateHandle()) = BookmarksViewModel(
        repo,
        handle,
        graph.prefs,
        sectionItemStatus(graph),
        sectionDensity(graph),
        sectionContentGate(graph),
        sectionItemActions(graph),
    ).also { made += it }

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle()): BookmarksViewModel = bookmarksViewModel(handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private suspend fun BookmarksViewModel.loaded() = uiState.first { it.groups != null }

    @Test fun groupsAreNullUntilTheFirstQueryAnswers() {
        assertNull(bookmarksViewModel().uiState.value.groups)
    }

    @Test fun groupsBookmarksByItemAndByChannel() = runTest {
        repo.add(item("a"), 1_000L)
        repo.add(item("a"), 2_000L)
        repo.add(item("b", "c2"), 3_000L)
        val state = viewModel().uiState.first { it.channels?.size == 2 }
        assertEquals(2, state.groups?.size)
        assertEquals(listOf(2, 1), state.groups?.map { it.bookmarks.size }?.sortedDescending())
        assertTrue(state.byChannel)
        assertNull(state.channel)
    }

    @Test fun anEmptyLibraryAnswersWithEmptyLists() = runTest {
        assertEquals(emptyList(), viewModel().loaded().groups)
    }

    @Test fun theOpenChannelAndItemAreRestoredFromTheSavedState() = runTest {
        repo.add(item("a"), 1_000L)
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        val channel = checkNotNull(vm.loaded().channels).single()
        vm.byChannel(false)
        vm.openChannel(channel.key)
        vm.openItem(channel.items.single().key)
        val restored = viewModel(handle.restored()).uiState.first { it.channel != null }
        assertEquals(channel.key, restored.channelKey)
        assertEquals(channel.items.single().key, restored.itemKey)
        assertEquals(false, restored.byChannel)
    }

    @Test fun openingAnotherChannelClosesTheOpenItem() = runTest {
        repo.add(item("a"), 1_000L)
        val vm = viewModel()
        val channel = checkNotNull(vm.loaded().channels).single()
        vm.openChannel(channel.key)
        vm.openItem(channel.items.single().key)
        vm.openChannel(null)
        assertNull(vm.uiState.value.itemKey)
        assertNull(vm.uiState.value.channelKey)
    }

    @Test fun deletingTheLastBookmarkOfTheOpenChannelClosesIt() = runTest {
        val id = repo.add(item("a"), 1_000L)
        val vm = viewModel()
        val channel = checkNotNull(vm.loaded().channels).single()
        vm.openChannel(channel.key)
        vm.openItem(channel.items.single().key)
        vm.delete(checkNotNull(vm.uiState.first { it.channel != null }.groups).single().bookmarks.single().also { assertEquals(id, it.id) })
        val state = vm.uiState.first { it.groups?.isEmpty() == true }
        assertNull(state.channelKey)
        assertNull(state.itemKey)
    }

    @Test fun savingANoteReachesTheRepositoryAndClosesTheDialog() = runTest {
        repo.add(item("a"), 1_000L)
        val vm = viewModel()
        val bookmark = checkNotNull(vm.loaded().groups).single().bookmarks.single()
        vm.edit(bookmark)
        assertEquals(bookmark.id, vm.uiState.first { it.editing != null }.editing?.id)
        vm.saveNote(bookmark, "remember")
        vm.edit(null)
        val state = vm.uiState.first { s -> s.groups?.firstOrNull()?.bookmarks?.firstOrNull()?.note == "remember" }
        assertNull(state.editing)
        assertNotNull(state.groups)
    }

    @Test fun eachGroupsItemCarriesItsStateByItsKey() = runTest {
        repo.add(item("a"), 1_000L)
        val state = viewModel().uiState.first { it.groups?.isNotEmpty() == true }
        val group = state.groups.orEmpty().single()
        assertEquals("a", state.items.getValue(group.key).item.itemId)
    }
}
