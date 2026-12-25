package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownloadsPref
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** docs/ui.md: the Settings pages reach the data layer only through [SettingsModel]; work that must outlive the page runs on the background scope. */
class SettingsViewModelTest {
    @Test
    fun restoringARemovedDownloadDropsOnlyThatOne() = runBlocking {
        val graph = testGraph(testDatabase())
        val kept = RemovedDownload("s", "i1", "Video 1", "Chan", 1)
        val restored = RemovedDownload("s", "i2", "Video 2", "Chan", 2)
        graph.prefs.set(RemovedDownloadsPref, listOf(kept, restored))
        val model = testSettingsViewModel(graph).model

        model.restoreRemovedDownload(restored.key)

        val left = withTimeout(TIMEOUT_MS) { graph.prefs.pref(RemovedDownloadsPref).first { it.size == 1 } }
        assertEquals(listOf(kept.key), left.map { it.key })
    }

    @Test
    fun backgroundWorkRunsWithoutThePage() = runBlocking {
        val model = testSettingsViewModel(testGraph(testDatabase())).model
        val ran = CompletableDeferred<Unit>()

        model.launchInBackground { ran.complete(Unit) }

        withTimeout(TIMEOUT_MS) { ran.await() }
    }

    @Test
    fun workThatOutlivesThePageGoesOnWhenItsCallerIsCancelled() = runBlocking {
        val model = testSettingsViewModel(testGraph(testDatabase())).model
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        val page = launch {
            model.outliving {
                started.complete(Unit)
                gate.await()
                finished.complete(Unit)
            }
        }
        withTimeout(TIMEOUT_MS) { started.await() }

        page.cancelAndJoin()
        gate.complete(Unit)

        withTimeout(TIMEOUT_MS) { finished.await() }
    }

    @Test
    fun aFailureOfWorkThatOutlivesThePageReachesItsCallerAndLeavesTheScopeRunning() = runBlocking {
        val graph = testGraph(testDatabase())
        // why: the app's background scope is supervised (CoreModule); the test graph's is a plain Job, which one failure would cancel
        graph.koin.loadModules(listOf(module { single<CoroutineScope>(BackgroundScope) { CoroutineScope(SupervisorJob() + Dispatchers.Unconfined) } }))
        val model = testSettingsViewModel(graph).model

        val failure = assertFailsWith<IllegalStateException> { model.outliving<Unit> { error("disk full") } }

        assertEquals("disk full", failure.message)
        assertEquals("next", model.outliving { "next" })
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
