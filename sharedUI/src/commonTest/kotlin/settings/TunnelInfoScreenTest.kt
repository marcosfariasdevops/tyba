package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_blocked_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_down_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_outside_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_privacy_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_providers_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_rotation_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_through_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_title
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TunnelInfoScreenTest : UiTest() {
    private val titles = listOf(
        SettingsRes.string.tunnel_info_title,
        SettingsRes.string.tunnel_info_through_title,
        SettingsRes.string.tunnel_info_outside_title,
        SettingsRes.string.tunnel_info_down_title,
        SettingsRes.string.tunnel_info_blocked_title,
        SettingsRes.string.tunnel_info_providers_title,
        SettingsRes.string.tunnel_info_rotation_title,
        SettingsRes.string.tunnel_info_privacy_title,
    )

    @Test
    fun showsTitleSectionsAndDiagram() = runComposeUiTest {
        setContent { TestHost(testGraph(), shell = testShell()) { TunnelInfoScreen {} } }
        for (t in titles) onAllNodesWithText(runBlocking { getString(t) }).onFirst().assertExists()
        onNodeWithTag("tunnel-diagram").assertExists()
    }

    @Test
    fun expandedWindowPutsTheDiagramBeside() = runComposeUiTest {
        setContent { TestHost(testGraph(), shell = testShell(expanded = true)) { TunnelInfoScreen {} } }
        onNodeWithTag("tunnel-info-diagram-pane").assertExists()
        onNodeWithTag("tunnel-diagram").assertExists()
    }

    @Test
    fun compactWindowStacksTheDiagram() = runComposeUiTest {
        // why: the pane reads the width it is given, and the test window is wider than compact
        setContent { TestHost(testGraph(), shell = testShell()) { Box(Modifier.width(400.dp)) { TunnelInfoScreen {} } } }
        onNodeWithTag("tunnel-info-diagram-pane").assertDoesNotExist()
        onNodeWithTag("tunnel-diagram").assertExists()
    }

    @Test
    fun backArrowCallsOnBack() = runComposeUiTest {
        var back = 0
        setContent { TestHost(testGraph(), shell = testShell()) { TunnelInfoScreen { back++ } } }
        onNodeWithContentDescription(runBlocking { getString(CoreRes.string.nav_back) }).performClick()
        assertTrue(back == 1)
    }
}
