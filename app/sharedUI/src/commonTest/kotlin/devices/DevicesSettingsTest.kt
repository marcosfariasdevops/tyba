package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilExactlyOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.FakeSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.NetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PairLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PairingState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncWifiNetworksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.onPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalQrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PairRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.QrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class DevicesSettingsTest : UiTest() {
    @Test
    fun categoryHoldsTheSyncSectionsThenBackupAndImport() = assertEquals(
        listOf(SettingsSection.THIS_DEVICE, SettingsSection.PAIRED_DEVICES, SettingsSection.SYNC_DATA, SettingsSection.CONNECTION, SettingsSection.BACKUP, SettingsSection.TRANSFER),
        SettingsCategory.DEVICES.sections,
    )

    private fun ComposeUiTest.show(graph: TestGraph) = setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.THIS_DEVICE, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }

    @Test
    fun aTypeChipTurnsThatTypeOffOnThisDevice() = runComposeUiTest {
        val graph = testGraph()
        show(graph)
        SyncType.entries.forEach { onNodeWithTag("sync-type-${it.name.lowercase()}").assertExists() }
        onNodeWithTag("sync-type-history").performScrollTo().performClick()
        waitUntil { !runBlocking { graph.prefs.pref(SyncType.HISTORY.onPref).first() } }
    }

    @Test
    fun theCardOffersPairSyncAndPauseOnlyWhileSyncIsOn() = runComposeUiTest {
        val graph = testGraph()
        show(graph)
        onNodeWithTag("sync-on").assertIsOff()
        onNodeWithTag("pair-device").assertDoesNotExist()
        onNodeWithTag("sync-on").performClick()
        waitUntil { runBlocking { graph.prefs.pref(SyncOnPref).first() } }
        onNodeWithTag("sync-pause").performClick()
        waitUntil { runBlocking { graph.prefs.pref(SyncPausedPref).first() } }
        runBlocking { graph.prefs.set(SyncOnPref, false) }
    }

    @Test
    fun theRelaySwitchWaitsForSyncThenTurnsTheRelayOn() = runComposeUiTest {
        val graph = testGraph()
        show(graph)
        val relay = onNodeWithText("Let my devices stream through this one")
        relay.performScrollTo().assertIsNotEnabled()
        runBlocking { graph.prefs.set(SyncOnPref, true) }
        waitUntil { runCatching { relay.assertIsEnabled() }.isSuccess }
        relay.performClick()
        waitUntil { runBlocking { graph.prefs.pref(RelayOnPref).first() } }
        runBlocking { graph.prefs.set(SyncOnPref, false) }
    }

    @Test
    fun withoutSocketsTheCardTheRelayAndTheJoinRowSayTheyAreUnavailable() = runComposeUiTest {
        val graph = testGraph(syncSockets = FakeSyncSockets(available = false))
        // why: a stored switch, from a build that had the sockets, must not read as on
        runBlocking { graph.prefs.set(SyncOnPref, true) }
        show(graph)
        onNodeWithTag("sync-on").assertIsOff().assertIsNotEnabled()
        onNodeWithTag("pair-device").assertDoesNotExist()
        onNodeWithText("Let my devices stream through this one").performScrollTo().assertIsNotEnabled()
        onNodeWithText("Join a watch session").performScrollTo().assertIsNotEnabled()
        onNodeWithText("Watch together is not available on this device yet").assertExists()
        onAllNodesWithText("Device sync and pairing are not available on this device yet").assertCountEquals(2)
    }

    @Test
    fun anOpenedLinkWithoutSocketsSaysPairingIsUnavailable() = runComposeUiTest {
        val graph = testGraph(syncSockets = FakeSyncSockets(available = false))
        showPair(graph, PairRequest(phoneLink, scanned = true))
        waitUntilExactlyOneExists(hasText("Device sync and pairing are not available on this device yet"), 5_000)
        onNodeWithTag("pair-check").assertDoesNotExist()
        onNodeWithText("Try again").assertDoesNotExist()
    }

    @Test
    fun withoutTheSecretStoreTheCardAndPairingSayWhy() = runComposeUiTest {
        val graph = testGraph(secretVault = FakeSecretVault().apply { available = false }, syncSockets = FakeSyncSockets())
        runBlocking { graph.prefs.set(SyncOnPref, true) }
        val message = "This device's secure store is not available, so it can't sync or pair. See Settings › Privacy & security › App lock."
        show(graph)
        waitUntilExactlyOneExists(hasText(message), 5_000)
        onNodeWithTag("pair-device").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(message).fetchSemanticsNodes().size == 2 }
    }

    @Test
    fun theFirewallRowFoldsOutTheGuide() = runComposeUiTest {
        val graph = testGraph()
        show(graph)
        onNodeWithTag("firewall-guide").assertDoesNotExist()
        onNodeWithTag("firewall").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitUntilAtLeastOneExists(hasTestTag("firewall-guide"), 5_000)
        onNodeWithTag("firewall-ufw").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        onNodeWithTag("firewall-commands").assertTextContains("sudo ufw allow tyba", substring = true)
    }

    @Test
    fun theScanButtonAppearsOnlyWithAScannerAndOpensIt() = runComposeUiTest {
        val graph = testGraph()
        val order = mutableListOf<String>()
        var scanner by mutableStateOf<QrScanner?>(null)
        setContent { TestHost(graph, shell = testShell(expanded = true)) { CompositionLocalProvider(LocalQrScanner provides scanner) { PairDialogOf(graph) { order += "dismiss" } } } }
        onNodeWithTag("pair-dialog").assertExists()
        onNodeWithTag("pair-scan").assertDoesNotExist()
        scanner = object : QrScanner {
            override fun scan() {
                order += "scan"
            }

            override fun scanWireGuard(onText: (String) -> Unit) = Unit
        }
        waitForIdle()
        onNodeWithTag("pair-scan").performClick()
        // why: the scanner opens over the screen, not over a dialog that is about to go
        assertEquals(listOf("dismiss", "scan"), order)
    }

    // why: the pairing dialog over its own ViewModel, as App and Settings hand it one
    @Composable
    private fun PairDialogOf(graph: TestGraph, request: PairRequest? = null, onDismiss: () -> Unit) {
        val vm = remember(graph) { PairingViewModel(graph.deviceSync) }
        val state by vm.uiState.collectAsState()
        PairDialog(state, vm.events, request, onDismiss)
    }

    private val phoneLink = PairLink("id1", "Phone", listOf("10.0.0.5:47110")).encode()

    private fun ComposeUiTest.showPair(graph: TestGraph, request: PairRequest, onDismiss: () -> Unit = {}) = setContent { TestHost(graph, shell = testShell(expanded = true)) { PairDialogOf(graph, request, onDismiss) } }

    @Test
    fun anOpenedLinkAsksBeforePairing() = runComposeUiTest {
        val graph = testGraph()
        try {
            showPair(graph, PairRequest(phoneLink, scanned = false))
            waitForIdle()
            onNodeWithText("Pair with Phone at 10.0.0.5:47110?").assertExists()
            onNodeWithTag("pair-dialog").assertDoesNotExist()
            assertFalse(graph.deviceSync.isRunning)
            assertNull(graph.deviceSync.pairing.value)
            onNodeWithTag("pair-confirm").performClick()
            // why: pairing opens in the ViewModel's scope, on the main thread rather than the composition's test clock
            waitUntil(timeoutMillis = 5_000) { graph.deviceSync.isRunning && graph.deviceSync.pairing.value != null }
            onNodeWithTag("pair-confirm").assertDoesNotExist()
        } finally {
            // why: the sync service outlives the test otherwise, and its dial loop then fails a later test that has reset the Main dispatcher
            runBlocking { graph.deviceSync.stop() }
        }
    }

    @Test
    fun cancellingTheConfirmationDismissesWithoutPairing() = runComposeUiTest {
        val graph = testGraph()
        var dismissed = 0
        showPair(graph, PairRequest(phoneLink, scanned = false)) { dismissed++ }
        waitForIdle()
        onNodeWithTag("pair-cancel").performClick()
        waitForIdle()
        assertEquals(1, dismissed)
        assertFalse(graph.deviceSync.isRunning)
        assertNull(graph.deviceSync.pairing.value)
    }

    @Test
    fun aScannedLinkPairsAtOnce() = runComposeUiTest {
        val graph = testGraph()
        try {
            showPair(graph, PairRequest(phoneLink, scanned = true))
            waitForIdle()
            onNodeWithTag("pair-confirm").assertDoesNotExist()
            onNodeWithTag("pair-dialog").assertExists()
            waitUntil(timeoutMillis = 5_000) { graph.deviceSync.isRunning && graph.deviceSync.pairing.value != null }
        } finally {
            // why: as in anOpenedLinkAsksBeforePairing, the started sync service must not outlive the test
            runBlocking { graph.deviceSync.stop() }
        }
    }

    private fun ComposeUiTest.assertInvalidLink(graph: TestGraph) {
        waitForIdle()
        onNodeWithText("This pairing link is not valid").assertExists()
        onNodeWithTag("pair-invalid").assertExists()
        onNodeWithTag("pair-dialog").assertDoesNotExist()
        onNodeWithTag("pair-confirm").assertDoesNotExist()
        assertFalse(graph.deviceSync.isRunning)
        assertNull(graph.deviceSync.pairing.value)
    }

    @Test
    fun aMalformedOpenedLinkShowsAnErrorAndStartsNothing() = runComposeUiTest {
        val graph = testGraph()
        showPair(graph, PairRequest("tyba://pair?junk", scanned = false))
        assertInvalidLink(graph)
    }

    @Test
    fun aMalformedScannedLinkShowsTheSameError() = runComposeUiTest {
        val graph = testGraph()
        showPair(graph, PairRequest("tyba://pair?junk", scanned = true))
        assertInvalidLink(graph)
    }

    @Test
    fun aLinkWithoutAnAddressIsNotValid() = runComposeUiTest {
        val graph = testGraph()
        showPair(graph, PairRequest("tyba://pair?id=x&n=Phone", scanned = false))
        assertInvalidLink(graph)
    }

    @Test
    fun closingTheInvalidLinkMessageDismisses() = runComposeUiTest {
        val graph = testGraph()
        var dismissed = 0
        showPair(graph, PairRequest("tyba://pair?junk", scanned = false)) { dismissed++ }
        waitForIdle()
        onNodeWithTag("pair-invalid-close").performClick()
        waitForIdle()
        assertEquals(1, dismissed)
        assertFalse(graph.deviceSync.isRunning)
    }

    private class TestReach(exempt: Boolean) : BackgroundReach {
        override val batteryExempt = kotlinx.coroutines.flow.MutableStateFlow(exempt)
        var asked = 0
        override fun requestBatteryExemption() {
            asked++
        }
        override val wifiNameAllowed = kotlinx.coroutines.flow.MutableStateFlow(true)
        var wifiAsked = 0
        override fun requestWifiName() {
            wifiAsked++
        }
    }

    private fun ComposeUiTest.showWith(graph: TestGraph, reach: BackgroundReach?) = setContent { TestHost(graph, shell = testShell(expanded = true)) { CompositionLocalProvider(LocalBackgroundReach provides reach) { SettingsScreen(SettingsSection.THIS_DEVICE, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } } }

    @Test
    fun theReachableSwitchIsHiddenWithoutPlatformSupport() = runComposeUiTest {
        showWith(testGraph(), null)
        onNodeWithTag("reachable").assertDoesNotExist()
    }

    @Test
    fun turningReachableOnSetsItAndAsksForTheBatteryExemption() = runComposeUiTest {
        val graph = testGraph()
        val reach = TestReach(exempt = false)
        showWith(graph, reach)
        onNodeWithTag("battery").assertDoesNotExist()
        onNodeWithTag("reachable").performScrollTo().performClick()
        waitUntil { runBlocking { graph.prefs.pref(SyncReachablePref).first() } }
        assertEquals(1, reach.asked)
        onNodeWithTag("battery-ask").performScrollTo().performClick()
        assertEquals(2, reach.asked)
        onNodeWithTag("battery-help").assertExists()
    }

    @Test
    fun anExemptDeviceIsNotAskedAgain() = runComposeUiTest {
        val graph = testGraph()
        val reach = TestReach(exempt = true)
        showWith(graph, reach)
        onNodeWithTag("reachable").performScrollTo().performClick()
        waitUntil { runBlocking { graph.prefs.pref(SyncReachablePref).first() } }
        assertEquals(0, reach.asked)
        onNodeWithTag("battery-ask").assertDoesNotExist()
    }

    @Test
    fun theNetworkChoiceIsHiddenWithoutPlatformSupport() = runComposeUiTest {
        showWith(testGraph(), null)
        onNodeWithTag("sync-network").assertDoesNotExist()
    }

    @Test
    fun pickingWifiListShowsTheListAndAddsTheCurrentNetwork() = runComposeUiTest {
        val graph = testGraph()
        graph.syncHost.network.value = SyncNetwork(wifi = "Home")
        showWith(graph, TestReach(exempt = true))
        onNodeWithTag("wifi-add").assertDoesNotExist()
        onNodeWithTag("sync-network").performScrollTo().performClick()
        onNodeWithText("Only these Wi-Fi networks").performClick()
        onNodeWithTag("wifi-add").performScrollTo().performClick()
        waitUntil { runBlocking { graph.prefs.pref(SyncWifiNetworksPref).first() } == listOf("Home") }
        onNodeWithTag("wifi-remove-Home").performScrollTo().performClick()
        waitUntil { runBlocking { graph.prefs.pref(SyncWifiNetworksPref).first() }.isEmpty() }
    }

    @Test
    fun pickingWifiListAsksForTheWifiNamePermission() = runComposeUiTest {
        val reach = TestReach(exempt = true).also { it.wifiNameAllowed.value = false }
        showWith(testGraph(), reach)
        onNodeWithTag("sync-network").performScrollTo().performClick()
        onNodeWithText("Only these Wi-Fi networks").performClick()
        waitUntil { reach.wifiAsked == 1 }
    }

    @Test
    fun aMeteredNetworkShowsPaused() = runComposeUiTest {
        val graph = testGraph()
        graph.syncHost.network.value = SyncNetwork(unmetered = false)
        showWith(graph, TestReach(exempt = true))
        onNodeWithTag("sync-network-state").performScrollTo().assertExists()
    }

    // why: iOS has no choice of networks, but a pause must still say why
    @Test
    fun aMeteredNetworkShowsPausedWhereThePolicyIsNotOffered() = runComposeUiTest {
        val graph = testGraph()
        graph.syncHost.network.value = SyncNetwork(unmetered = false)
        showWith(graph, null)
        onNodeWithTag("sync-network-state").performScrollTo().assertExists()
        onNodeWithTag("sync-network").assertDoesNotExist()
    }
}
