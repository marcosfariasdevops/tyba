package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.requestedExtensionPage
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/library.md: the extension page's "Titles language" row picks one source's language. */
@OptIn(ExperimentalTestApi::class)
class ExtensionTitlesLanguageTest {
    private val manifest = """{"id":"e","name":"Ext","version":"1","minApi":"2.0.0","audience":"general","domains":["a.example"],"capabilities":[],"languages":["ja"]}"""

    private fun page(block: androidx.compose.ui.test.ComposeUiTest.(io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library) -> Unit) = runDesktopComposeUiTest(400, 800) {
        val db = testDatabase()
        val library = testLibrary(db)
        runBlocking {
            db.extensions().insertRepos(listOf(Repo("https://r/index.json", "k")))
            db.extensions().upsertInstalled(InstalledExtension("e", "https://r/index.json", "Ext", "1", manifest, "", "sig", 0))
        }
        requestedExtensionPage.value = null
        setContent { TestHost(library) { SettingsScreen(SettingsSection.INSTALLED, { }, null) } }
        // why: the extensions load on the ViewModel's scope, which runs on the real Main dispatcher and not the test's clock, so wait for the row and the page
        waitUntil { onAllNodesWithText("Ext", substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Ext", substring = true).performClick()
        waitUntil { onAllNodesWithText("Titles language").fetchSemanticsNodes().isNotEmpty() }
        block(library)
    }

    @Test fun pickingOriginalThenTheDefaultSavesAndClearsTheOverride() = page { library ->
        onNodeWithText("Titles language").performClick()
        onNodeWithText("Original").performClick()
        waitForIdle()
        assertEquals(ORIGINAL_TEXT, runBlocking { library.prefs.prefValue(sourceTitlesLanguagePref("e")) })
        onNodeWithText("Titles language").performClick()
        onNodeWithText("Use default", substring = true).performClick()
        waitForIdle()
        assertEquals("", runBlocking { library.prefs.prefValue(sourceTitlesLanguagePref("e")) })
    }

    @Test fun aSourceThatPublishesInJapaneseOffersItRomanized() = page {
        onNodeWithText("Titles language").performClick()
        // why: the dialog's list is lazy, so scroll the option into view first
        onAllNodes(hasScrollAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performScrollToNode(hasText("Japanese (romanized)"))
        onNodeWithText("Japanese (romanized)").assertExists()
    }
}
