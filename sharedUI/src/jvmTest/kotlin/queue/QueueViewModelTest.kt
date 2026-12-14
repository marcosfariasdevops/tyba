package io.gitlab.marcosfariasdev.tyba.sharedui.queue

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.fixtureOf
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemActions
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** QueueViewModel (docs/ui.md) over the in-memory queue repository of testLibrary(): QueueRepository is too large to fake without restating it. */
@OptIn(ExperimentalCoroutinesApi::class)
class QueueViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        made.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private fun item(id: String) = PlayItem("s", id, ContentType.VIDEO, id, "u")

    private fun queueViewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()) = QueueViewModel(library.queueRepository, handle, sectionItemActions(library), sectionContentGate(library), library.prefs, fixtureOf(library).controller).also { made += it }

    private fun TestScope.viewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()) = queueViewModel(library, handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun entriesAreNullUntilTheFirstQueryAnswers() {
        assertNull(queueViewModel(testLibrary()).uiState.value.entries)
    }

    @Test fun listsTheQueueAndClearsIt() = runTest {
        val library = testLibrary()
        library.queueRepository.enqueue(item("a"))
        library.queueRepository.enqueue(item("b"))
        val vm = viewModel(library)
        assertEquals(2, vm.uiState.first { it.entries != null }.entries.orEmpty().size)
        vm.clear()
        assertTrue(vm.uiState.first { it.entries?.isEmpty() == true }.entries.orEmpty().isEmpty())
    }

    @Test fun theClearDialogIsRestoredFromTheSavedState() = runTest {
        val handle = SavedStateHandle()
        viewModel(testLibrary(), handle).askClear(true)
        val restored = SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null)
        assertTrue(viewModel(testLibrary(), restored).uiState.first { it.entries != null }.confirmClear)
    }

    @Test fun eachRowCarriesItsEntryAndItsItem() = runTest {
        val library = testLibrary()
        library.queueRepository.enqueue(item("a"))
        val row = viewModel(library).uiState.first { it.rows != null }.rows.orEmpty().single()
        assertEquals("a", row.ui.item.itemId)
        assertEquals(row.entry.itemId, row.ui.item.itemId)
    }

    @Test fun anEntryRemovedByASwipeComesBackWhereItWas() = runTest {
        val library = testLibrary()
        library.queueRepository.enqueue(item("a"))
        library.queueRepository.enqueue(item("b"))
        val vm = viewModel(library)
        val first = vm.uiState.first { it.entries?.size == 2 }.entries.orEmpty().first()
        vm.removeEntry(first.id)
        assertEquals(listOf("b"), vm.uiState.first { it.entries?.size == 1 }.entries.orEmpty().map { it.itemId })
        vm.restore(first, 0)
        assertEquals(listOf("a", "b"), vm.uiState.first { it.entries?.size == 2 }.entries.orEmpty().map { it.itemId })
    }

    @Test fun turningSfwModeOffStoresIt() = runTest {
        val library = testLibrary()
        library.prefs.set(SfwModePref, true)
        viewModel(library).turnSfwOff()
        assertFalse(library.prefs.pref(SfwModePref).first())
    }
}
