package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignApp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignImports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.KindCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NeededSource
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** ForeignImportViewModel (docs/backup.md): the picks, the import and what still waits after it. */
@OptIn(ExperimentalCoroutinesApi::class)
class ForeignImportViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private val subscriptions = setOf(ForeignKind.SUBSCRIPTIONS)

    private fun TestGraph.scripted(answer: suspend (Int) -> ForeignReport) = ScriptedImports(get<ForeignImports>(), answer)

    @Test fun nothingShowsUntilAFileIsOpened() = runTest {
        assertEquals(ForeignImportUiState(), ForeignImportViewModel(testGraph().get<ForeignImports>()).uiState.value)
    }

    @Test fun anOpenedFileHasEveryKindTicked() = runTest {
        val graph = testGraph()
        val vm = ForeignImportViewModel(graph.get<ForeignImports>())
        val preview = graph.newPipePreview()
        vm.start(preview)
        val state = vm.uiState.value
        assertSame(preview, state.preview)
        assertTrue(state.open)
        assertEquals(subscriptions, state.picked)
        assertEquals(emptyList(), state.needs, "the channel needs no extension")
    }

    @Test fun anUntickedKindIsNotImported() = runTest {
        val graph = testGraph()
        val imports = graph.scripted { WholeReport }
        val vm = ForeignImportViewModel(imports)
        vm.start(graph.newPipePreview())
        vm.toggle(ForeignKind.SUBSCRIPTIONS, false)
        assertEquals(emptySet(), vm.uiState.value.picked)
        vm.import { _, _ -> }
        assertEquals(emptyList(), imports.asked, "nothing is ticked")
        vm.toggle(ForeignKind.SUBSCRIPTIONS, true)
        vm.import { _, _ -> }
        assertEquals(listOf(subscriptions), imports.asked)
    }

    @Test fun anImportEndsWithItsReport() = runTest {
        val graph = testGraph()
        val vm = ForeignImportViewModel(graph.get<ForeignImports>())
        var ended: Pair<ForeignApp, ForeignReport>? = null
        vm.start(graph.newPipePreview())
        vm.import { app, report -> ended = app to report }
        val state = vm.uiState.first { it.report != null }
        assertEquals(mapOf(ForeignKind.SUBSCRIPTIONS to KindCount(imported = 1)), state.report?.counts)
        assertFalse(state.importing)
        assertFalse(state.canRetry)
        assertEquals(ForeignApp.NEWPIPE, ended?.first)
        assertSame(state.report, ended?.second)
    }

    @Test fun whatWaitsForASourceIsKeptAfterTheReportIsClosed() = runTest {
        val graph = testGraph()
        val vm = ForeignImportViewModel(graph.scripted { WaitingReport })
        vm.start(graph.newPipePreview())
        vm.import { _, _ -> }
        assertEquals(1, vm.uiState.value.waiting)
        assertEquals(listOf(NeededSource("media.test", 1)), vm.uiState.value.needs)
        vm.close()
        assertFalse(vm.uiState.value.open)
        assertTrue(vm.uiState.value.canRetry)
        vm.show()
        assertTrue(vm.uiState.value.open)
        vm.forget()
        assertEquals(ForeignImportUiState(), vm.uiState.value)
    }

    @Test fun aReportWithNothingLeftIsGoneOnceClosed() = runTest {
        val graph = testGraph()
        val vm = ForeignImportViewModel(graph.scripted { WholeReport })
        vm.start(graph.newPipePreview())
        vm.import { _, _ -> }
        assertFalse(vm.uiState.value.canRetry)
        vm.close()
        assertEquals(ForeignImportUiState(), vm.uiState.value)
    }

    @Test fun aPreviewClosedWithoutImportingIsGone() = runTest {
        val graph = testGraph()
        val vm = ForeignImportViewModel(graph.scripted { WholeReport })
        vm.start(graph.newPipePreview())
        vm.close()
        assertEquals(ForeignImportUiState(), vm.uiState.value)
    }

    @Test fun tryingAgainImportsTheSamePicksAndReplacesTheReport() = runTest {
        val graph = testGraph()
        val imports = graph.scripted { n -> if (n == 1) WaitingReport else WholeReport }
        val vm = ForeignImportViewModel(imports)
        vm.start(graph.newPipePreview())
        vm.import { _, _ -> }
        vm.import { _, _ -> }
        assertEquals(listOf(subscriptions, subscriptions), imports.asked)
        assertEquals(WholeReport, vm.uiState.value.report)
        assertFalse(vm.uiState.value.canRetry)
    }

    @Test fun aFailedImportSaysWhyAndCanBeTriedAgain() = runTest {
        val graph = testGraph()
        val vm = ForeignImportViewModel(graph.scripted { n -> if (n == 1) error("disk full") else WholeReport })
        var ended = 0
        vm.start(graph.newPipePreview())
        vm.import { _, _ -> ended++ }
        assertEquals("disk full", vm.uiState.value.error)
        assertFalse(vm.uiState.value.importing)
        assertNull(vm.uiState.value.report)
        assertEquals(0, ended)
        vm.import { _, _ -> ended++ }
        assertNull(vm.uiState.value.error)
        assertEquals(1, ended)
    }

    @Test fun aCancelledImportGoesBackToThePicks() = runTest {
        val graph = testGraph()
        val vm = ForeignImportViewModel(graph.scripted { CompletableDeferred<ForeignReport>().await() })
        vm.start(graph.newPipePreview())
        vm.import { _, _ -> error("a cancelled import does not end") }
        assertTrue(vm.uiState.value.importing)
        vm.cancel()
        val state = vm.uiState.value
        assertFalse(state.importing)
        assertTrue(state.open)
        assertNull(state.report)
        assertNull(state.error)
        assertEquals(subscriptions, state.picked)
    }

    @Test fun anImportClosedHalfWayGoesOnAndOpensItsReport() = runTest {
        val graph = testGraph()
        val work = CompletableDeferred<ForeignReport>()
        val vm = ForeignImportViewModel(graph.scripted { work.await() })
        vm.start(graph.newPipePreview())
        vm.import { _, _ -> }
        vm.close()
        assertFalse(vm.uiState.value.open)
        assertTrue(vm.uiState.value.importing)
        work.complete(WholeReport)
        val state = vm.uiState.first { it.report != null }
        assertTrue(state.open)
        assertFalse(state.importing)
    }
}
