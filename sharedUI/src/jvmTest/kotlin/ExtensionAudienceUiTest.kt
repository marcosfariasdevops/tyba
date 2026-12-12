package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_audience_adult
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_audience_mixed
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ExtensionAudienceUiTest {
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
              "id": "test.ext", "name": "Test extension", "version": "1.0.0", "minApi": "1.40.0", "domains": ["example.org"], "capabilities": [],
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
        setContent { TestHost(library) { SettingsScreen(library, SettingsSection.INSTALLED, {}, null) } }
        onNodeWithText(shown, substring = true).assertIsDisplayed()
        onNodeWithText(absent, substring = true).assertDoesNotExist()
        onNodeWithText("Test extension").performClick()
        onNodeWithText(shown, substring = true).assertIsDisplayed()
        onNodeWithText(absent, substring = true).assertDoesNotExist()
    }
}
