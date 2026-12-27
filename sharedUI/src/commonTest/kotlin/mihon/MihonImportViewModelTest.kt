package io.gitlab.marcosfariasdev.tyba.sharedui.mihon

import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.sampleMihonBackup
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_repo_not_tyba
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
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

    private fun TestScope.viewModel(graph: TestGraph): MihonImportViewModel = MihonImportViewModel(graph.backup, graph.extensions, graph.tracking).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    // why: the repository check runs off the test scheduler, so the test waits in real time for what it leaves
    private suspend fun eventually(dispatcher: CoroutineDispatcher = Dispatchers.Default, check: suspend () -> Boolean) = withContext(dispatcher) {
        withTimeout(5_000) { while (!check()) delay(10) }
    }

    @Test fun hasNoDraftUntilStarted() = runTest {
        assertNull(viewModel(testGraph()).uiState.value.draft)
    }

    @Test fun startLoadsADraftOfTheBackupsSources() = runTest {
        val graph = testGraph()
        val preview = graph.backup.previewMihon(sampleMihonBackup())
        val vm = viewModel(graph)
        vm.start(preview)
        val draft = assertNotNull(vm.uiState.first { it.draft != null }.draft)
        assertSame(preview, draft.preview)
        assertEquals(0, draft.importable)
        assertTrue(draft.notImported.isNotEmpty())
    }

    @Test fun theDraftOffersAListWithNoWorkInIt() = runTest {
        val graph = testGraph()
        graph.tracking.createList("Cozy")
        val vm = viewModel(graph)
        vm.start(graph.backup.previewMihon(sampleMihonBackup()))
        assertEquals(listOf("Cozy"), assertNotNull(vm.uiState.first { it.draft != null }.draft).tags)
    }

    @Test fun startingTheSamePreviewAgainKeepsTheDraft() = runTest {
        val graph = testGraph()
        val preview = graph.backup.previewMihon(sampleMihonBackup())
        val vm = viewModel(graph)
        vm.start(preview)
        val first = vm.uiState.value.draft
        vm.start(preview)
        assertSame(first, vm.uiState.value.draft)
    }

    @Test fun importReportsTheResultAndEndsIdle() = runTest {
        val graph = testGraph()
        val vm = viewModel(graph)
        vm.start(graph.backup.previewMihon(sampleMihonBackup()))
        var done: Pair<MihonImportResult, Int>? = null
        vm.import { r, n -> done = r to n }
        assertEquals(0, done?.first?.added)
        assertEquals(0, done?.second)
        assertEquals(false, vm.uiState.value.importing)
        assertNull(vm.uiState.value.error)
    }

    @Test fun aRepoThatCannotBePreviewedIsRefusedWithItsStringResource() = runTest {
        val graph = testGraph()
        val preview = graph.backup.previewMihon(sampleMihonBackup())
        val vm = viewModel(graph)
        vm.start(preview)
        val draft = assertNotNull(vm.uiState.first { it.draft != null }.draft)
        val repo = preview.repos.first()
        vm.toggleRepo(repo, true)
        eventually { draft.repos[repo.url] is RepoCheck.Refused }
        val refused = assertIs<RepoCheck.Refused>(draft.repos[repo.url])
        assertEquals(Res.string.mihon_repo_not_tyba, refused.reason)
    }
}
