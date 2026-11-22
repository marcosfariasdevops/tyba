package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.sync.RelayOnPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncPausedPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.core.sync.onPref
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class DevicesSettingsTest {
    @Test
    fun categoryHoldsTheSyncSections() = assertEquals(
        listOf(SettingsSection.THIS_DEVICE, SettingsSection.PAIRED_DEVICES, SettingsSection.SYNC_DATA, SettingsSection.CONNECTION),
        SettingsCategory.DEVICES.sections,
    )

    private fun ComposeUiTest.show(library: Library) =
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.THIS_DEVICE, {}, null) } }

    @Test
    fun aTypeChipTurnsThatTypeOffOnThisDevice() = runComposeUiTest {
        val library = testLibrary()
        show(library)
        SyncType.entries.forEach { onNodeWithTag("sync-type-${it.name.lowercase()}").assertExists() }
        onNodeWithTag("sync-type-history").performScrollTo().performClick()
        waitUntil { !runBlocking { library.pref(SyncType.HISTORY.onPref).first() } }
    }

    @Test
    fun theCardOffersPairSyncAndPauseOnlyWhileSyncIsOn() = runComposeUiTest {
        val library = testLibrary()
        show(library)
        onNodeWithTag("sync-on").assertIsOff()
        onNodeWithTag("pair-device").assertDoesNotExist()
        onNodeWithTag("sync-on").performClick()
        waitUntil { runBlocking { library.pref(SyncOnPref).first() } }
        onNodeWithTag("pair-device").assertExists()
        onNodeWithTag("sync-now").assertIsEnabled()
        onNodeWithTag("sync-pause").performClick()
        waitUntil { runBlocking { library.pref(SyncPausedPref).first() } }
        onNodeWithTag("sync-now").assertIsNotEnabled()
        runBlocking { library.set(SyncOnPref, false) }
    }

    @Test
    fun theRelaySwitchWaitsForSyncThenTurnsTheRelayOn() = runComposeUiTest {
        val library = testLibrary()
        show(library)
        val relay = onNodeWithText("Let my devices stream through this one")
        relay.performScrollTo().assertIsNotEnabled()
        runBlocking { library.set(SyncOnPref, true) }
        waitUntil { runCatching { relay.assertIsEnabled() }.isSuccess }
        relay.performClick()
        waitUntil { runBlocking { library.pref(RelayOnPref).first() } }
        runBlocking { library.set(SyncOnPref, false) }
    }

    @Test
    fun theFirewallRowFoldsOutTheGuide() = runComposeUiTest {
        val library = testLibrary()
        show(library)
        onNodeWithTag("firewall-guide").assertDoesNotExist()
        onNodeWithTag("firewall").performScrollTo().performClick()
        onNodeWithTag("firewall-guide").assertExists()
        onNodeWithTag("firewall-ufw").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        onNodeWithTag("firewall-commands").assertTextContains("sudo ufw allow tyba", substring = true)
    }

    @Test
    fun theScanButtonAppearsOnlyWithAScannerAndOpensIt() = runComposeUiTest {
        val library = testLibrary()
        var scans = 0
        var scanner: QrScanner? = null
        setContent { TestHost(library, shell = testShell(expanded = true)) { CompositionLocalProvider(LocalQrScanner provides scanner) { PairDialog(library) {} } } }
        onNodeWithTag("pair-dialog").assertExists()
        onNodeWithTag("pair-scan").assertDoesNotExist()
        scanner = object : QrScanner { override fun scan() { scans++ } }
        setContent { TestHost(library, shell = testShell(expanded = true)) { CompositionLocalProvider(LocalQrScanner provides scanner) { PairDialog(library) {} } } }
        onNodeWithTag("pair-scan").performClick()
        assertEquals(1, scans)
    }

    private class FakeReach(exempt: Boolean) : BackgroundReach {
        override val batteryExempt = kotlinx.coroutines.flow.MutableStateFlow(exempt)
        var asked = 0
        override fun requestBatteryExemption() { asked++ }
    }

    private fun ComposeUiTest.showWith(library: Library, reach: BackgroundReach?) =
        setContent { TestHost(library, shell = testShell(expanded = true)) { CompositionLocalProvider(LocalBackgroundReach provides reach) { SettingsScreen(library, SettingsSection.THIS_DEVICE, {}, null) } } }

    @Test
    fun theReachableSwitchIsHiddenWithoutPlatformSupport() = runComposeUiTest {
        showWith(testLibrary(), null)
        onNodeWithTag("reachable").assertDoesNotExist()
    }

    @Test
    fun turningReachableOnSetsItAndAsksForTheBatteryExemption() = runComposeUiTest {
        val library = testLibrary()
        val reach = FakeReach(exempt = false)
        showWith(library, reach)
        onNodeWithTag("battery").assertDoesNotExist()
        onNodeWithTag("reachable").performScrollTo().performClick()
        waitUntil { runBlocking { library.pref(SyncReachablePref).first() } }
        assertEquals(1, reach.asked)
        onNodeWithTag("battery-ask").performScrollTo().performClick()
        assertEquals(2, reach.asked)
        onNodeWithTag("battery-help").assertExists()
    }

    @Test
    fun anExemptDeviceIsNotAskedAgain() = runComposeUiTest {
        val library = testLibrary()
        val reach = FakeReach(exempt = true)
        showWith(library, reach)
        onNodeWithTag("reachable").performScrollTo().performClick()
        waitUntil { runBlocking { library.pref(SyncReachablePref).first() } }
        assertEquals(0, reach.asked)
        onNodeWithTag("battery-ask").assertDoesNotExist()
    }
}
