package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.Available
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.AvailableRow
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.requestedExtensionPage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_audience_adult
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_audience_mixed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_uninstall
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ExtensionAudienceUiTest {
    @Test fun mixedContentIsLabeledInTheAvailableRow() {
        checkAvailableLabel(Audience.MIXED, Res.string.ext_audience_mixed)
    }

    @Test fun adultContentIsLabeledInTheAvailableRow() {
        checkAvailableLabel(Audience.ADULT, Res.string.ext_audience_adult)
    }

    private fun checkAvailableLabel(audience: Audience, label: StringResource) = runDesktopComposeUiTest {
        val entry = IndexEntry("test.ext", "Test extension", "1.0.0", "m.json", "b.js", "sig", audience = audience)
        val offer = Available("https://r.example/index.json", entry)
        val text = runBlocking { getString(label) }
        setContent { TestHost(testLibrary()) { AvailableRow(offer, false) { } } }
        onNodeWithText("1.0.0 · r.example · $text").assertIsDisplayed()
    }

    @Test fun mixedContentIsLabeledInTheInstalledRowAndOnThePage() {
        checkLabels(adultAudience = "general")
    }

    @Test fun adultTakesPrecedenceOverMixedContentInBothPlaces() {
        checkLabels(adultAudience = "adult")
    }

    private fun checkLabels(adultAudience: String) = runDesktopComposeUiTest(400, 1600) {
        val db = testDatabase()
        val library = testLibrary(db)
        val manifest = """
            {
              "id": "test.ext", "name": "Test extension", "version": "1.0.0", "minApi": "2.0.0", "audience": "general", "domains": ["example.org"], "capabilities": [],
              "sources": [{"id": "a", "name": "Source A", "audience": "mixed"}, {"id": "b", "name": "Source B", "audience": "$adultAudience"}]
            }
        """
        val mixed = runBlocking { getString(Res.string.ext_audience_mixed) }
        val adult = runBlocking { getString(Res.string.ext_audience_adult) }
        val (shown, absent) = if (adultAudience == "adult") adult to mixed else mixed to adult
        runBlocking {
            db.extensions().insertRepos(listOf(Repo(LOCAL_REPO, "")))
            db.extensions().upsertInstalled(InstalledExtension("test.ext", LOCAL_REPO, "Test extension", "1.0.0", manifest, "", "", 0))
        }
        requestedExtensionPage.value = null
        val uninstall = runBlocking { getString(Res.string.ext_uninstall) }
        setContent { TestHost(library) { SettingsScreen(SettingsSection.INSTALLED, {}, null) } }
        // why: the installed list and the open page come from the database through the screen's ViewModel, which waitForIdle does not wait for
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(shown, substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(shown, substring = true).assertIsDisplayed()
        onNodeWithText(absent, substring = true).assertDoesNotExist()
        onNodeWithText("Test extension").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(uninstall).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(shown, substring = true).assertIsDisplayed()
        onNodeWithText(absent, substring = true).assertDoesNotExist()
    }
}
