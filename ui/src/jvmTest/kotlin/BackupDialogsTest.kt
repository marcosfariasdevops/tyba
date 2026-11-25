package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.core.library.BackupSection
import io.gitlab.marcosfariasdev.tyba.core.library.RestoreMode
import io.gitlab.marcosfariasdev.tyba.core.library.exportBackup
import io.gitlab.marcosfariasdev.tyba.core.library.previewRestore
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class BackupDialogsTest {
    @Test fun theBackupDialogStartsWithEverySectionAndBacksUpTheTickedOnes() = runDesktopComposeUiTest(900, 1200) {
        var picked: Set<BackupSection>? = null
        setContent { TestHost(testLibrary()) { BackupSectionsDialog({}) { picked = it } } }
        waitForIdle()
        onNodeWithTag("section-NETWORK").performClick()
        onNodeWithTag("section-PERSONALIZATION").performClick()
        onNode(hasText("Back up")).performClick()
        waitForIdle()
        assertEquals(BackupSection.entries.toSet() - BackupSection.NETWORK - BackupSection.PERSONALIZATION, picked)
    }

    @Test fun theRestoreDialogOffersTheFilesSectionsAndMergesUnlessReplaceIsPicked() = runDesktopComposeUiTest(900, 1200) {
        val library = testLibrary()
        val preview = runBlocking { library.previewRestore(library.exportBackup(setOf(BackupSection.TITLES, BackupSection.HISTORY))) }
        var got: Pair<Set<BackupSection>, RestoreMode>? = null
        setContent { TestHost(library) { RestoreDialog(preview, {}) { _, sections, mode -> got = sections to mode } } }
        waitForIdle()
        onNodeWithTag("section-PLAYLISTS").assertDoesNotExist()
        onNodeWithTag("section-HISTORY").performClick()
        onNode(hasText("Restore")).performClick()
        waitForIdle()
        assertEquals(setOf(BackupSection.TITLES) to RestoreMode.MERGE, got)
    }

    @Test fun replaceIsPassedOn() = runDesktopComposeUiTest(900, 1200) {
        val library = testLibrary()
        val preview = runBlocking { library.previewRestore(library.exportBackup(setOf(BackupSection.SETTINGS))) }
        var mode: RestoreMode? = null
        setContent { TestHost(library) { RestoreDialog(preview, {}) { _, _, m -> mode = m } } }
        waitForIdle()
        onNodeWithTag("mode-REPLACE").performClick()
        onNode(hasText("Restore")).performClick()
        waitForIdle()
        assertEquals(RestoreMode.REPLACE, mode)
    }
}
