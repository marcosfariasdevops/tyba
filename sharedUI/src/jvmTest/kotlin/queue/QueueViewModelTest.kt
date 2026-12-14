package io.gitlab.marcosfariasdev.tyba.sharedui.queue

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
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
import kotlin.test.assertTrue

/** QueueViewModel (docs/ui.md) over the in-memory queue repository of testLibrary(): QueueRepository is too large to fake without restating it. */
@OptIn(ExperimentalCoroutinesApi::class)
class QueueViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private fun item(id: String) = PlayItem("s", id, ContentType.VIDEO, id, "u")

    private fun TestScope.viewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()) = QueueViewModel(library.queueRepository, handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun entriesAreNullUntilTheFirstQueryAnswers() {
        assertNull(QueueViewModel(testLibrary().queueRepository, SavedStateHandle()).uiState.value.entries)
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
}
