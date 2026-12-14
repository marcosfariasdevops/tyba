package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownloadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md: the Settings pages reach the data layer only through [SettingsModel]; work that must outlive the page runs on the background scope. */
class SettingsViewModelTest {
    @Test
    fun restoringARemovedDownloadDropsOnlyThatOne() = runBlocking {
        val library = testLibrary(testDatabase())
        val kept = RemovedDownload("s", "i1", "Video 1", "Chan", 1)
        val restored = RemovedDownload("s", "i2", "Video 2", "Chan", 2)
        library.prefs.set(RemovedDownloadsPref, listOf(kept, restored))
        val model = testSettingsViewModel(library).model

        model.restoreRemovedDownload(restored.key)

        val left = withTimeout(TIMEOUT_MS) { library.prefs.pref(RemovedDownloadsPref).first { it.size == 1 } }
        assertEquals(listOf(kept.key), left.map { it.key })
    }

    @Test
    fun backgroundWorkRunsWithoutThePage() = runBlocking {
        val model = testSettingsViewModel(testLibrary(testDatabase())).model
        val ran = CompletableDeferred<Unit>()

        model.launchInBackground { ran.complete(Unit) }

        withTimeout(TIMEOUT_MS) { ran.await() }
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
