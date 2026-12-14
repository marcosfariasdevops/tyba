package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_URL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.requestedExtensionPage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_official_repo_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** ADR 0004: the official repo shows by name, and removing it offers a one-action re-add. */
@OptIn(ExperimentalTestApi::class)
class OfficialRepoSettingsTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test fun theSeededRepoShowsByNameAndTheOfferIsHidden() = runDesktopComposeUiTest(400, 800) {
        val lib = testLibrary()
        runBlocking { lib.extensions.seedOfficialRepo() }
        requestedExtensionPage.value = null
        setContent { TestHost(lib) { SettingsScreen(SettingsSection.REPOS, { }, null, lock = null, onJoinWatch = {}) } }
        waitForIdle()
        onNodeWithText(s(Res.string.ext_official_repo_name)).assertExists()
        onNodeWithTag("official-repo-add").assertDoesNotExist()
    }

    @Test fun removingThenAddingBringsItBack() = runDesktopComposeUiTest(400, 800) {
        val db = testDatabase()
        val lib = testLibrary(db)
        runBlocking { lib.extensions.seedOfficialRepo() }
        requestedExtensionPage.value = null
        setContent { TestHost(lib) { SettingsScreen(SettingsSection.REPOS, { }, null, lock = null, onJoinWatch = {}) } }
        waitForIdle()
        onNodeWithContentDescription(s(Res.string.ext_remove)).performClick()
        onNodeWithText(s(Res.string.ext_remove)).performClick()
        waitForIdle()
        assertNull(runBlocking { db.extensions().repo(OFFICIAL_REPO_URL) })
        onNodeWithTag("official-repo-add").assertExists()
        onNodeWithTag("official-repo-add").performClick()
        waitForIdle()
        assertNotNull(runBlocking { db.extensions().repo(OFFICIAL_REPO_URL) })
        onNodeWithTag("official-repo-add").assertDoesNotExist()
    }
}
