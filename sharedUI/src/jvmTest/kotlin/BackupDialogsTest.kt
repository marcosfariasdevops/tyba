package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DEFAULT_BACKUP_SECTIONS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.AutoBackupSectionsDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.BackupPasswordDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.BackupSectionsDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.RestoreDialog
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class BackupDialogsTest {
    @Test fun theBackupDialogStartsWithEverySectionAndBacksUpTheTickedOnes() = runDesktopComposeUiTest(900, 1200) {
        var picked: Pair<Set<BackupSection>, String?>? = null
        setContent { TestHost(testGraph()) { BackupSectionsDialog({}) { s, p -> picked = s to p } } }
        waitForIdle()
        onNodeWithTag("section-SECRETS").assertIsNotEnabled()
        onNodeWithTag("section-NETWORK").performClick()
        onNodeWithTag("section-PERSONALIZATION").performClick()
        onNode(hasText("Back up")).performClick()
        waitForIdle()
        assertEquals(DEFAULT_BACKUP_SECTIONS - BackupSection.NETWORK - BackupSection.PERSONALIZATION to null, picked)
    }

    @Test fun autoBackupSectionsCanBePickedBeforeAFolderIsChosen() = runDesktopComposeUiTest(900, 1200) {
        val graph = testGraph()
        setContent { TestHost(graph) { BackupSection(testSettingsModel(graph), null) } }
        onNodeWithTag("autobackup-sections").assertExists()
    }

    @Test fun theAutoBackupDialogNeverOffersSecrets() = runDesktopComposeUiTest(900, 1200) {
        var picked: Set<BackupSection>? = null
        setContent { TestHost(testGraph()) { AutoBackupSectionsDialog(DEFAULT_BACKUP_SECTIONS, {}) { picked = it } } }
        waitForIdle()
        onNodeWithTag("section-SECRETS").assertDoesNotExist()
        onNodeWithTag("section-TITLES").performClick()
        onNode(hasText("Save")).performClick()
        waitForIdle()
        assertEquals(DEFAULT_BACKUP_SECTIONS - BackupSection.TITLES, picked)
    }

    @Test fun theAutoBackupDialogCannotSaveWithNothingTicked() = runDesktopComposeUiTest(900, 1200) {
        setContent { TestHost(testGraph()) { AutoBackupSectionsDialog(setOf(BackupSection.TITLES), {}) {} } }
        waitForIdle()
        onNodeWithTag("section-TITLES").performClick()
        onNode(hasText("Save")).assertIsNotEnabled()
    }

    @Test fun secretsCanBeTickedOnlyOnceAPasswordIsTypedTwice() = runDesktopComposeUiTest(900, 1200) {
        var picked: Pair<Set<BackupSection>, String?>? = null
        setContent { TestHost(testGraph()) { BackupSectionsDialog({}) { s, p -> picked = s to p } } }
        waitForIdle()
        onNodeWithTag("backup-password").performTextInput("long enough")
        onNode(hasText("Back up")).assertIsNotEnabled()
        onNodeWithTag("backup-password-repeat").performTextInput("long enougX")
        onNodeWithTag("section-SECRETS").assertIsNotEnabled()
        onNodeWithTag("backup-password-repeat").performTextClearance()
        onNodeWithTag("backup-password-repeat").performTextInput("long enough")
        onNodeWithTag("section-SECRETS").assertIsEnabled().performClick()
        onNode(hasText("Back up")).performClick()
        waitForIdle()
        assertEquals(BackupSection.entries.toSet() to "long enough", picked)
    }

    @Test fun aWrongPasswordKeepsThePasswordDialogOpenWithTheError() = runDesktopComposeUiTest(900, 1200) {
        var opened: String? = null
        setContent {
            TestHost(testGraph()) {
                BackupPasswordDialog({}) { p ->
                    if (p == "right one") {
                        opened = p
                        null
                    } else {
                        "Wrong password, or the file is damaged"
                    }
                }
            }
        }
        waitForIdle()
        onNodeWithTag("restore-password").performTextInput("nope")
        onNode(hasText("Open")).performClick()
        waitForIdle()
        onNode(hasText("Wrong password, or the file is damaged")).assertExists()
        onNodeWithTag("restore-password").performTextClearance()
        onNodeWithTag("restore-password").performTextInput("right one")
        onNode(hasText("Open")).performClick()
        waitForIdle()
        assertEquals("right one", opened)
    }

    @Test fun theRestoreDialogOffersTheFilesSectionsAndMergesUnlessReplaceIsPicked() = runDesktopComposeUiTest(900, 1200) {
        val graph = testGraph()
        val preview = runBlocking { graph.backup.previewRestore(graph.backup.export(setOf(BackupSection.TITLES, BackupSection.HISTORY))) }
        var got: Pair<Set<BackupSection>, RestoreMode>? = null
        setContent { TestHost(graph) { RestoreDialog(preview, {}) { _, sections, mode -> got = sections to mode } } }
        waitForIdle()
        onNodeWithTag("section-PLAYLISTS").assertDoesNotExist()
        onNodeWithTag("section-HISTORY").performClick()
        onNode(hasText("Restore")).performClick()
        waitForIdle()
        assertEquals(setOf(BackupSection.TITLES) to RestoreMode.MERGE, got)
    }

    @Test fun replaceIsPassedOn() = runDesktopComposeUiTest(900, 1200) {
        val graph = testGraph()
        val preview = runBlocking { graph.backup.previewRestore(graph.backup.export(setOf(BackupSection.SETTINGS))) }
        var mode: RestoreMode? = null
        setContent { TestHost(graph) { RestoreDialog(preview, {}) { _, _, m -> mode = m } } }
        waitForIdle()
        onNodeWithTag("mode-REPLACE").performClick()
        onNode(hasText("Restore")).performClick()
        waitForIdle()
        assertEquals(RestoreMode.REPLACE, mode)
    }
}
