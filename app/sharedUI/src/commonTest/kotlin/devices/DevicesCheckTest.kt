package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_discovery_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_discovery_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_listening
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_local_network_refused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_this_device
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_close
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class DevicesCheckTest : UiTest() {
    private fun str(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    @Test
    fun theCheckSitsOnThisDevicesCardOnlyWhileSyncIsOn() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.THIS_DEVICE, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("check-connection").assertDoesNotExist()
        runBlocking { graph.prefs.set(SyncOnPref, true) }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("check-connection").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun pairingShowsAQrCodeAndTheCheckTestsAnAddress() = runComposeUiTest {
        val graph = testGraph()
        try {
            runBlocking { graph.prefs.set(SyncOnPref, true) }
            setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.THIS_DEVICE, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
            onNodeWithTag("pair-device").performClick()
            waitUntil(timeoutMillis = 10_000) { graph.deviceSync.boundPort.value != null }
            val port = graph.deviceSync.boundPort.value!!
            // why: a machine with no network but loopback has no address to put in a QR code
            if (runBlocking { graph.deviceSync.pairLink() } != null) waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("pair-qr").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText(str(Res.string.pair_close)).performClick()
            onNodeWithTag("check-connection").performScrollTo().performClick()
            onNodeWithText(str(Res.string.check_listening, port.toString())).assertExists()
            onNodeWithTag("check-address").performTextInput("127.0.0.1:$port")
            onNodeWithTag("check-test").performClick()
            waitUntil(timeoutMillis = 10_000) { onAllNodesWithText(str(Res.string.check_this_device), substring = true).fetchSemanticsNodes().isNotEmpty() }
        } finally {
            runBlocking { graph.deviceSync.stop() }
        }
    }

    @Test
    fun aRefusedLocalNetworkIsNotTakenForAnEmptyOne() = runComposeUiTest {
        val idle = PairingEvents({}, {}, {}, {}, { _, _ -> }, {}, {}, {}, {}, {})
        setContent { TestHost(testGraph()) { NetworkCheckDialog(NetworkCheckUiState(port = 1, localNetworkRefused = true), idle) {} } }
        onNodeWithText(str(Res.string.check_local_network_refused)).assertExists()
        onNodeWithText(str(Res.string.check_discovery_off)).assertDoesNotExist()
        onNodeWithText(str(Res.string.check_discovery_none)).assertDoesNotExist()
    }
}
