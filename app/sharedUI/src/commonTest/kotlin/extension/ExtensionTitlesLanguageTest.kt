package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/library.md: the extension page's "Other languages" row picks one source's language. */
@OptIn(ExperimentalTestApi::class)
class ExtensionTitlesLanguageTest : UiTest() {
    private val manifest = """{"id":"e","name":"Ext","version":"1","minApi":"2.0.0","audience":"general","domains":["a.example"],"capabilities":[],"languages":["ja"]}"""

    private fun page(block: androidx.compose.ui.test.ComposeUiTest.(TestGraph) -> Unit) = runComposeUiTest(400, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        runBlocking {
            db.extensions().insertRepos(listOf(Repo("https://r/index.json", "k")))
            db.extensions().upsertInstalled(InstalledExtension("e", "https://r/index.json", "Ext", "1", manifest, "", "sig", 0))
        }
        requestedExtensionPage.value = null
        setContent { TestHost(graph) { SettingsScreen(SettingsSection.INSTALLED, { }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        // why: the extensions load on the ViewModel's scope, which runs on the real Main dispatcher and not the test's clock, so wait for the row and the page
        waitUntil { onAllNodesWithText("Ext", substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Ext", substring = true).performClick()
        waitUntil { onAllNodesWithText("Other languages").fetchSemanticsNodes().isNotEmpty() }
        block(graph)
    }

    @Test fun pickingOriginalThenTheDefaultSavesAndClearsTheOverride() = page { graph ->
        onNodeWithText("Other languages").performClick()
        onNodeWithText("Keep original").performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(sourceTitlesLanguagePref("e")) } == ORIGINAL_TEXT }
        onNodeWithText("Other languages").performClick()
        onNodeWithText("Use default", substring = true).performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(sourceTitlesLanguagePref("e")) } == "" }
    }

    @Test fun theDefaultLabelFollowsTheLegacySettingUntilTheNewRuleIsSet() = page { graph ->
        runBlocking { graph.prefs.set(TitlesLanguagePref, ORIGINAL_TEXT) }
        onNodeWithText("Other languages").performClick()
        waitUntil { onAllNodesWithText("Use default (Keep original)").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("language-extra-").performClick()
        runBlocking { graph.prefs.set(OtherLanguagesPref, "ja") }
        onNodeWithText("Other languages").performClick()
        waitUntil { onAllNodesWithText("Use default (Japanese", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aSourceThatPublishesInJapaneseOffersItRomanized() = page {
        onNodeWithText("Other languages").performClick()
        // why: the dialog's list is lazy, so scroll the option into view first
        onAllNodes(hasScrollAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performScrollToNode(hasText("Japanese (romanized)"))
        onNodeWithText("Japanese (romanized)").assertExists()
    }
}
