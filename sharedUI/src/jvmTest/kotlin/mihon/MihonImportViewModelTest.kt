package io.gitlab.marcosfariasdev.tyba.sharedui.mihon

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MihonImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sampleMihonBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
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
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** MihonImportViewModel over a test library's repositories (docs/backup.md): the draft it loads and the import it runs. */
@OptIn(ExperimentalCoroutinesApi::class)
class MihonImportViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private fun TestScope.viewModel(library: Library): MihonImportViewModel = MihonImportViewModel(library.backup, library.extensions, library.tracking).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun hasNoDraftUntilStarted() = runTest {
        assertNull(viewModel(testLibrary()).uiState.value.draft)
    }

    @Test fun startLoadsADraftOfTheBackupsSources() = runTest {
        val library = testLibrary()
        val preview = library.backup.previewMihon(sampleMihonBackup())
        val vm = viewModel(library)
        vm.start(preview)
        val draft = assertNotNull(vm.uiState.first { it.draft != null }.draft)
        assertSame(preview, draft.preview)
        assertEquals(0, draft.importable)
        assertTrue(draft.notImported.isNotEmpty())
    }

    @Test fun startingTheSamePreviewAgainKeepsTheDraft() = runTest {
        val library = testLibrary()
        val preview = library.backup.previewMihon(sampleMihonBackup())
        val vm = viewModel(library)
        vm.start(preview)
        val first = vm.uiState.value.draft
        vm.start(preview)
        assertSame(first, vm.uiState.value.draft)
    }

    @Test fun importReportsTheResultAndEndsIdle() = runTest {
        val library = testLibrary()
        val vm = viewModel(library)
        vm.start(library.backup.previewMihon(sampleMihonBackup()))
        var done: Pair<MihonImportResult, Int>? = null
        vm.import { r, n -> done = r to n }
        assertEquals(0, done?.first?.added)
        assertEquals(0, done?.second)
        assertEquals(false, vm.uiState.value.importing)
        assertNull(vm.uiState.value.error)
    }
}
