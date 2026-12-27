package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_empty
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_entry
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_use
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class TranslationPanelTest : UiTest() {
    @Test fun enableAndInspectHistoryOnCompactScreen() = runComposeUiTest(width = 390, height = 844) {
        val graph = testGraph()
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
        onNodeWithText(getString(CoreRes.string.ai_history)).performScrollTo().performClick()
        waitUntil { onAllNodes(hasText(empty)).fetchSemanticsNodes().isNotEmpty() }
    }
}
