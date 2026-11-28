package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class DevicesCheckTest {
    private fun str(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    @Test
    fun theCheckSitsOnThisDevicesCardOnlyWhileSyncIsOn() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.THIS_DEVICE, {}, null) } }
        onNodeWithTag("check-connection").assertDoesNotExist()
        runBlocking { library.set(SyncOnPref, true) }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("check-connection").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun pairingShowsAQrCodeAndTheCheckTestsAnAddress() = runComposeUiTest {
        val library = testLibrary()
        try {
            runBlocking { library.set(SyncOnPref, true) }
            setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.THIS_DEVICE, {}, null) } }
            onNodeWithTag("pair-device").performClick()
            waitUntil(timeoutMillis = 10_000) { library.deviceSync.boundPort.value != null }
            val port = library.deviceSync.boundPort.value!!
            // why: a machine with no network but loopback has no address to put in a QR code
            if (runBlocking { library.deviceSync.pairLink() } != null) waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("pair-qr").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText(str(Res.string.pair_close)).performClick()
            onNodeWithTag("check-connection").performScrollTo().performClick()
            onNodeWithText(str(Res.string.check_listening, port.toString())).assertExists()
            onNodeWithTag("check-address").performTextInput("127.0.0.1:$port")
            onNodeWithTag("check-test").performClick()
            waitUntil(timeoutMillis = 10_000) { onAllNodesWithText(str(Res.string.check_this_device), substring = true).fetchSemanticsNodes().isNotEmpty() }
        } finally {
            runBlocking { library.deviceSync.stop() }
        }
    }
}
