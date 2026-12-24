package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_needs_route
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_needs_wifi
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_off_note
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_ratio_double
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_route_down
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_through_doh
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_through_proxy
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_through_tunnel
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentAccess
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentRatioPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentSpacePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOnPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_ratio
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_space
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_title
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** Downloads & storage › Torrents (ADR 0028). */
@OptIn(ExperimentalTestApi::class)
class TorrentSettingsTest : UiTest() {
    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.show(graph: TestGraph, first: SettingsSection = SettingsSection.TORRENTS) = setContent {
        var section by remember { mutableStateOf<SettingsSection?>(first) }
        TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) }
    }

    private fun ComposeUiTest.pick(title: StringResource, option: String) {
        onNodeWithText(str(title)).performScrollTo().performClick()
        onNodeWithTag("choice-list").performScrollToNode(hasText(option))
        onAllNodesWithText(option).onLast().performClick()
    }

    @Test fun theyAreOffAtFirstAndTheRestWaitsForThem() = runComposeUiTest {
        val graph = testGraph()
        show(graph)
        onNodeWithTag("torrents-note").assertTextEquals(str(SettingsRes.string.torrents_off_note))
        onNodeWithText(str(CoreRes.string.torrents_space)).assertIsNotEnabled()
        onNode(hasAnyAncestor(hasTestTag("torrents-switch")) and isToggleable(), useUnmergedTree = true).performClick()
        waitUntil { runBlocking { graph.prefs.pref(TorrentsOnPref).first() } }
        onNodeWithText(str(CoreRes.string.torrents_space)).assertIsEnabled()
        onNodeWithTag("torrents-note").assertDoesNotExist()
    }

    // why: the rows that turning torrents on enables were drawn without their tile
    @Test fun aRowThatIsTurnedOnKeepsItsTile() = runComposeUiTest {
        val graph = testGraph()
        var enabled by mutableStateOf(false)
        setContent {
            TestHost(graph) {
                Column {
                    if (!enabled) Spacer(Modifier.height(40.dp))
                    SettingsGroup(Modifier.testTag("group")) { SwitchRow(Setting.torrentsWifi, graph.prefs, enabled = enabled) }
                }
            }
        }
        fun tile() = onNodeWithTag("group").captureToImage().toPixelMap().let { it[it.width / 2, it.height / 8] }
        val off = tile()
        enabled = true
        waitForIdle()
        assertEquals(off, tile())
    }

    @Test fun theSpaceAndTheRatioWriteTheirSettings() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(TorrentsOnPref, true) }
        show(graph)
        pick(CoreRes.string.torrents_space, "20 GB")
        waitUntil { runBlocking { graph.prefs.pref(TorrentSpacePref).first() } == 20_000_000_000L }
        pick(CoreRes.string.torrents_ratio, str(SettingsRes.string.torrents_ratio_double))
        waitUntil { runBlocking { graph.prefs.pref(TorrentRatioPref).first() } == 2.0 }
    }

    @Test fun thePageSaysWhatTheNetworkDoesToThem() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(TorrentsOnPref, true) }
        val access = MutableStateFlow(TorrentAccess.NEEDS_WIFI)
        val model = object : SettingsModel by testSettingsModel(graph) {
            override val torrentAccess = access
        }
        setContent { TestHost(graph) { TorrentRows(model) } }
        fun says(r: StringResource) {
            waitForIdle()
            onNodeWithTag("torrents-note").assertTextEquals(str(r))
        }
        says(SettingsRes.string.torrents_needs_wifi)
        access.value = TorrentAccess.NEEDS_ROUTE
        says(SettingsRes.string.torrents_needs_route)
        access.value = TorrentAccess.ROUTE_DOWN
        says(SettingsRes.string.torrents_route_down)
        access.value = TorrentAccess.THROUGH_PROXY
        says(SettingsRes.string.torrents_through_proxy)
        access.value = TorrentAccess.THROUGH_TUNNEL
        says(SettingsRes.string.torrents_through_tunnel)
        // why: the tunnel's switch can be on with no server to use, and the page must not say that the address is hidden then
        runBlocking { graph.prefs.set(TunnelOnPref, true) }
        access.value = TorrentAccess.THROUGH_RESOLVER
        says(SettingsRes.string.torrents_through_doh)
    }

    @Test fun aBuildWithoutAnEngineSaysSo() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(TorrentsOnPref, true) }
        val model = object : SettingsModel by testSettingsModel(graph) {
            override val torrentAccess = null
        }
        setContent { TestHost(graph) { TorrentRows(model) } }
        onNodeWithTag("torrents-note").assertTextEquals(str(SettingsRes.string.torrents_unavailable))
        onNodeWithText(str(CoreRes.string.torrents_ratio)).assertIsNotEnabled()
    }

    @Test fun downloadsAndStorageOpensItFromATile() = runComposeUiTest {
        show(testGraph(), SettingsCategory.DOWNLOADS.sections.first())
        onNodeWithText(str(CoreRes.string.torrents_title)).performScrollTo().assert(hasText(str(SettingsRes.string.net_off))).performClick()
        onNodeWithTag("torrents-switch").assertExists()
    }
}
