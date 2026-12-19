package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_URL
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_official_repo_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** ADR 0004: the official repo shows by name, and removing it offers a one-action re-add. */
@OptIn(ExperimentalTestApi::class)
class OfficialRepoSettingsTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    // why: the repos come from the database through ExtensionsViewModel, whose scope runs on the real Main dispatcher and not the test's clock
    private fun ComposeUiTest.waitForRepoRow() = waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithContentDescription(s(Res.string.ext_remove)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun theSeededRepoShowsByNameAndTheOfferIsHidden() = runComposeUiTest(400, 800) {
        val lib = testGraph()
        runBlocking { lib.extensions.seedOfficialRepo() }
        requestedExtensionPage.value = null
        setContent { TestHost(lib) { SettingsScreen(SettingsSection.REPOS, { }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitForRepoRow()
        onNodeWithText(s(Res.string.ext_official_repo_name)).assertExists()
        onNodeWithTag("official-repo-add").assertDoesNotExist()
    }

    @Test fun removingThenAddingBringsItBack() = runComposeUiTest(400, 800) {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking { lib.extensions.seedOfficialRepo() }
        requestedExtensionPage.value = null
        setContent { TestHost(lib) { SettingsScreen(SettingsSection.REPOS, { }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitForRepoRow()
        onNodeWithContentDescription(s(Res.string.ext_remove)).performClick()
        onNodeWithText(s(Res.string.ext_remove)).performClick()
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { runBlocking { db.extensions().repo(OFFICIAL_REPO_URL) } == null }
        assertNull(runBlocking { db.extensions().repo(OFFICIAL_REPO_URL) })
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithTag("official-repo-add").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("official-repo-add").performClick()
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { runBlocking { db.extensions().repo(OFFICIAL_REPO_URL) } != null }
        assertNotNull(runBlocking { db.extensions().repo(OFFICIAL_REPO_URL) })
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithTag("official-repo-add").fetchSemanticsNodes().isEmpty() }
    }
}
