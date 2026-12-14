package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.mediaLinkHandle
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedui.testMediaLinkViewModel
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
import kotlin.test.assertTrue

/** MediaLinkViewModel over a test library (docs/ui.md): the page of the route's link, its actions, and the state that survives process death in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaLinkViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")
    private val clips = Subscription("other", "clips", "Alpha clips")
    private val db = testDatabase()
    private val library = testLibrary(db)

    private suspend fun link(): Long {
        db.subscriptions().insertIgnore(listOf(alpha, clips))
        return library.mediaLinkRepository.newMediaLink(alpha.asMember(), clips.asMember())
    }

    private fun TestScope.viewModel(id: Long, handle: SavedStateHandle = mediaLinkHandle(MediaLinkRoute(id))): MediaLinkViewModel = testMediaLinkViewModel(library, MediaLinkRoute(id), handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun startsLoadingOnTheRecentTab() = runTest {
        val vm = testMediaLinkViewModel(library, MediaLinkRoute(link()))
        assertTrue(vm.uiState.value.loading)
        assertEquals(RECENT_TAB, vm.uiState.value.tabKey)
    }

    @Test fun loadsTheRoutesLinkWithItsMembers() = runTest {
        val vm = viewModel(link())
        val loaded = vm.uiState.first { !it.loading }
        assertEquals("Alpha", loaded.page?.link?.name)
        assertEquals(2, loaded.page?.members?.size)
    }

    @Test fun aLinkThatIsGoneIsReported() = runTest {
        val vm = viewModel(999)
        assertTrue(vm.uiState.first { it.gone }.gone)
    }

    @Test fun renameChangesTheLinkName() = runTest {
        val vm = viewModel(link())
        vm.rename("Both")
        assertEquals("Both", vm.uiState.first { it.page?.link?.name == "Both" }.page?.link?.name)
    }

    @Test fun theTabAndTheOpenDialogAreRestoredFromTheSavedState() = runTest {
        val id = link()
        val handle = mediaLinkHandle(MediaLinkRoute(id))
        val vm = viewModel(id, handle)
        vm.selectTab("rss/CHANNEL/https://h/alpha")
        vm.showEditMembers(true)
        val restored = viewModel(id, handle.restored()).uiState.first { it.editing }
        assertEquals("rss/CHANNEL/https://h/alpha", restored.tabKey)
        assertTrue(restored.editing)
    }

    @Test fun unlinkingTheLastButOneMemberRemovesTheLink() = runTest {
        val id = link()
        val vm = viewModel(id)
        val key = vm.uiState.first { !it.loading }.page!!.link.members.first().key
        vm.unlink(key)
        assertTrue(vm.uiState.first { it.gone }.gone)
    }
}
