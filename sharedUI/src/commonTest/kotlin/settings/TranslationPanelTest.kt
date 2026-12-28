package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslationHistoryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_daily_limit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_entry
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_use
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class TranslationPanelTest : UiTest() {
    @Test fun enableAndOpenTheHistoryOnCompactScreen() = runComposeUiTest(width = 390, height = 844) {
        val graph = testGraph()
        runBlocking { graph.get<TranslationProviders>().save(ProviderDraft(name = "Home server", baseUrl = "http://127.0.0.1:11434/v1", model = "m1")) }
        val stack = NavState()
        var section by mutableStateOf(SettingsSection.TITLES)
        setContent {
            TestHost(graph, shell = testShell(expanded = false, stack = stack)) {
                SettingsScreen(section, { section = it ?: SettingsSection.TITLES }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
            }
        }
        onNodeWithText(getString(CoreRes.string.ai_entry)).performScrollTo().performClick()
        onNodeWithText(getString(CoreRes.string.ai_use)).performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(AiEnabledPref) } }
        val history = getString(CoreRes.string.ai_history)
        waitUntil { onAllNodes(hasText(history)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(history).performScrollTo().performClick()
        waitUntil { stack.top == TranslationHistoryRoute() }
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
}
