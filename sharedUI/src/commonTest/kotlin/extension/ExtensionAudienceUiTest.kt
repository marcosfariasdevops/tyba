package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_audience_adult
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_audience_mixed
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ExtensionAudienceUiTest : UiTest() {
    @Test fun mixedContentIsLabeledInTheAvailableRow() {
        checkAvailableLabel(Audience.MIXED, Res.string.ext_audience_mixed)
    }

    @Test fun adultContentIsLabeledInTheAvailableRow() {
        checkAvailableLabel(Audience.ADULT, Res.string.ext_audience_adult)
    }

    private fun checkAvailableLabel(audience: Audience, label: StringResource) = runComposeUiTest {
        val entry = IndexEntry("test.ext", "Test extension", "1.0.0", "m.json", "b.js", "sig", audience = audience)
        val offer = Available("https://r.example/index.json", entry)
        val text = runBlocking { getString(label) }
        setContent { TestHost(testGraph()) { AvailableRow(offer, false) { } } }
        onNodeWithText("1.0.0 · r.example · $text").assertIsDisplayed()
    }

    @Test fun mixedContentIsLabeledInTheInstalledRowAndOnThePage() {
        checkLabels(adultAudience = "general")
    }

    @Test fun adultTakesPrecedenceOverMixedContentInBothPlaces() {
        checkLabels(adultAudience = "adult")
    }

    private fun checkLabels(adultAudience: String) = runComposeUiTest(400, 1600) {
        val db = testDatabase()
        val graph = testGraph(db)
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
        setContent { TestHost(graph) { SettingsScreen(SettingsSection.INSTALLED, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        // why: the installed list and the open page come from the database through the screen's ViewModel, which waitForIdle does not wait for
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText(shown, substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(shown, substring = true).assertIsDisplayed()
        onNodeWithText(absent, substring = true).assertDoesNotExist()
        openInstalledExtension("Test extension")
        onNodeWithText(shown, substring = true).assertIsDisplayed()
        onNodeWithText(absent, substring = true).assertDoesNotExist()
    }
}
