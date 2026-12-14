package io.gitlab.marcosfariasdev.tyba.sharedui.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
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
import kotlin.test.assertNull

/** UpdatesViewModel over the repositories of an in-memory library (docs/ui.md): the rounds, their read state and the refresh round. */
@OptIn(ExperimentalCoroutinesApi::class)
class UpdatesViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        made.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private val library: Library = testLibrary(testDatabase())

    private fun item(id: String) = FeedItem("rss", id, "c1", "Alpha", ContentType.VIDEO, "Title $id", "u$id", publishedAtMillis = 1, fetchedAtMillis = 1)

    private fun updatesViewModel() = UpdatesViewModel(library.updates, library.feed, library.prefs, sectionItemStatus(library), sectionDensity(library), sectionContentGate(library), sectionItemActions(library)).also { made += it }

    private fun TestScope.viewModel(): UpdatesViewModel = updatesViewModel().also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun roundsAreNullUntilTheFirstQueryAnswers() {
        assertNull(updatesViewModel().uiState.value.rounds)
    }

    @Test fun roundsListWhatARoundFoundAndMarkReadClearsTheirBadge() = runTest {
        library.updates.record(listOf(item("a"), item("b")), 10)
        val vm = viewModel()
        assertEquals(2, vm.uiState.first { it.rounds?.isNotEmpty() == true }.unread)
        vm.markRead("rss", "a")
        assertEquals(1, vm.uiState.first { it.unread == 1 }.unread)
        vm.markAllRead()
        assertEquals(0, vm.uiState.first { it.unread == 0 }.unread)
    }

    @Test fun eachUploadCarriesItsItemAndTheLayoutIsHistorys() = runTest {
        library.updates.record(listOf(item("a")), 10)
        val state = viewModel().uiState.first { it.rounds?.isNotEmpty() == true }
        assertEquals("a", state.rounds.orEmpty().single().rows.single().ui.item.itemId)
        assertEquals(LayoutScreen.HISTORY.default, state.density)
    }
}
