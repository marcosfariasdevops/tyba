package io.gitlab.marcosfariasdev.tyba.sharedui.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerPanelWidthPref
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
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

/** PlayerViewModel (docs/ui.md) over the in-memory repositories of testLibrary(): the reads follow the item the screen shows, the writes reach the stores. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private fun item(id: String) = PlayItem("s", id, ContentType.VIDEO, id, "u")

    private fun TestScope.viewModel(library: Library) = PlayerViewModel(
        library.queueRepository,
        library.bookmarkRepository,
        library.streams,
        library.extensions,
        library.subscriptions,
        library.groups,
        library.seriesRepository,
        library.history,
        library.watchTogether,
        library.prefs,
    ).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun theQueueIsListedAndCleared() = runTest {
        val library = testLibrary()
        library.queueRepository.enqueue(item("a"))
        library.queueRepository.enqueue(item("b"))
        val vm = viewModel(library)
        assertEquals(listOf("a", "b"), vm.uiState.first { it.queue.size == 2 }.queue.map { it.itemId })
        vm.clearQueue()
        vm.uiState.first { it.queue.isEmpty() }
    }

    @Test fun bookmarksFollowTheItemShownAndTakeEdits() = runTest {
        val library = testLibrary()
        library.bookmarkRepository.add(item("a"), 1_000L, "intro")
        val vm = viewModel(library)
        vm.show(NowPlaying(item("a"), loading = false))
        val mark = vm.uiState.first { it.bookmarks.isNotEmpty() }.bookmarks.single()
        vm.setBookmarkNote(mark.id, "opening")
        assertEquals("opening", vm.uiState.first { it.bookmarks.singleOrNull()?.note == "opening" }.bookmarks.single().note)
        vm.show(NowPlaying(item("b"), loading = false))
        vm.uiState.first { it.bookmarks.isEmpty() }
        vm.addBookmark(item("b"), 2_000L, "")
        assertEquals(2_000L, vm.uiState.first { it.bookmarks.isNotEmpty() }.bookmarks.single().positionMillis)
        vm.deleteBookmark(vm.uiState.value.bookmarks.single().id)
        vm.uiState.first { it.bookmarks.isEmpty() }
    }

    @Test fun aNewItemClosesTheSubscribeDialog() = runTest {
        val vm = viewModel(testLibrary())
        val target = ChannelTarget("s", CreatorRef("UC1", "Alice"))
        vm.show(NowPlaying(item("a"), loading = false))
        vm.showSubscribe(target)
        assertEquals(target, vm.uiState.first { it.subscribing != null }.subscribing)
        vm.show(NowPlaying(item("a"), loading = true))
        assertEquals(target, vm.uiState.value.subscribing, "the same item, loaded further, keeps the dialog")
        vm.show(NowPlaying(item("b"), loading = false))
        assertNull(vm.uiState.first { it.subscribing == null }.subscribing)
    }

    @Test fun settingsReadTheStoreAndWriteToIt() = runTest {
        val library = testLibrary()
        library.prefs.set(PlayerPanelWidthPref, 2)
        val vm = viewModel(library)
        vm.uiState.first { it.settings.panelWidth == 2 }
        vm.setPanelWidth(1)
        vm.setCommentsMode(CommentsMode.OVERLAY)
        library.prefs.pref(PlayerPanelWidthPref).first { it == 1 }
        library.prefs.pref(CommentsModePref).first { it == CommentsMode.OVERLAY }
        assertEquals(CommentsMode.OVERLAY, vm.uiState.first { it.settings.commentsMode == CommentsMode.OVERLAY }.settings.commentsMode)
    }
}
