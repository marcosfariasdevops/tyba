package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_details
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_empty
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_daily_limit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_entry
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_use
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class TranslationPanelTest : UiTest() {
    @Test fun enableAndInspectHistoryOnCompactScreen() = runComposeUiTest(width = 390, height = 844) {
        val graph = testGraph()
        runBlocking { graph.get<TranslationProviders>().save(ProviderDraft(name = "Home server", baseUrl = "http://127.0.0.1:11434/v1", model = "m1")) }
        val empty = getString(SettingsRes.string.ai_history_empty)
        var section by mutableStateOf(SettingsSection.TITLES)
        setContent {
            TestHost(graph, shell = testShell(expanded = false)) {
                SettingsScreen(section, { section = it ?: SettingsSection.TITLES }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
            }
        }
        onNodeWithText(getString(CoreRes.string.ai_entry)).performScrollTo().performClick()
        onNodeWithText(getString(CoreRes.string.ai_use)).performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(AiEnabledPref) } }
        val history = getString(CoreRes.string.ai_history)
        waitUntil { onAllNodes(hasText(history)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(history).performScrollTo().performClick()
        waitUntil { onAllNodes(hasText(empty)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun anEntryFarDownTheHistoryOpensInViewOnACompactScreen() = opensAFarEntry(width = 390, height = 700, wide = false)

    @Test fun anEntryFarDownTheHistoryOpensInViewBesideTheListOnAWideScreen() = opensAFarEntry(width = 1300, height = 700, wide = true)

    private fun opensAFarEntry(width: Int, height: Int, wide: Boolean) = runComposeUiTest(width = width, height = height) {
        val graph = testGraph()
        runBlocking { repeat(40) { graph.db.translationHistory().insert(entry(it)) } }
        val details = getString(SettingsRes.string.ai_history_details)
        setContent {
            TestHost(graph, shell = testShell(expanded = wide, rail = wide, large = wide)) {
                SettingsScreen(SettingsSection.AI, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
            }
        }
        val history = getString(CoreRes.string.ai_history)
        waitUntil { onAllNodes(hasText(history)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(history).performScrollTo().performClick()
        waitUntil { onAllNodes(hasText("Title 0")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Title 0").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText(details).assertIsDisplayed()
        if (wide) {
            onNode(hasText("Title 0") and isSelected()).assertIsDisplayed()
        } else {
            onNodeWithContentDescription(getString(CoreRes.string.nav_back)).performClick()
            waitForIdle()
            onNodeWithText("Title 0").assertIsDisplayed()
        }
    }

    @Test fun aSearchHitOnALimitOpensThePageThatHoldsIt() = runComposeUiTest(width = 390, height = 844) {
        val graph = testGraph()
        val focus = SettingFocus().apply { seek(Setting.aiDailyLimit) }
        setContent {
            TestHost(graph, shell = testShell(expanded = false)) {
                SettingsScreen(SettingsSection.AI, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}), focus = focus)
            }
        }
        val limit = getString(CoreRes.string.ai_daily_limit)
        waitUntil { onAllNodes(hasText(limit)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun entry(index: Int) = TranslationHistory(
        id = index.toString(), source = "source", workId = "work", workKind = "book", field = "title",
        titleReference = "Original $index", sourceText = "Original $index", sourceLanguage = "fr", targetLanguage = "en",
        createdAtMillis = index.toLong(), provider = "provider", model = "model", credentialAlias = null,
        credentialVersion = null, result = "Title $index", providerId = "p1",
    )
}
