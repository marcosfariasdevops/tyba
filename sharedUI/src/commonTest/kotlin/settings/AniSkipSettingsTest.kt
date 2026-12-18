package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.integrations_bad_url
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.integrations_save
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.segment_recap
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AniSkipSettingsTest : UiTest() {
    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.show(graph: TestGraph) = setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.ANISKIP, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }

    @Test fun theSwitchWritesTheSetting() = runComposeUiTest {
        val graph = testGraph()
        show(graph)
        onNode(isToggleable(), useUnmergedTree = true).performClick()
        waitUntil { runBlocking { graph.prefs.pref(IntegrationSwitch.ANISKIP.pref).first() } }
    }

    @Test fun theServerFieldRejectsANonUrl() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(IntegrationSwitch.ANISKIP.pref, true) }
        show(graph)
        onNode(hasSetTextAction() and hasText(IntegrationServer.ANISKIP.default)).performTextReplacement("not a url")
        onNodeWithText(str(SettingsRes.string.integrations_save)).performClick()
        waitUntil { onAllNodes(hasText(str(SettingsRes.string.integrations_bad_url))).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(IntegrationServer.ANISKIP.default, runBlocking { graph.streams.integrationServer(IntegrationServer.ANISKIP).first() })
    }

    @Test fun theRecapRowIsThere() = runComposeUiTest {
        show(testGraph())
        onNodeWithText(str(CoreRes.string.segment_recap)).assertExists()
    }
}
