package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncPeer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SYNC_PROTOCOL
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_app
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_last_counts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_relays_yes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_section_backup
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_subscriptions
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class DevicePageTest : UiTest() {
    private fun str(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private val db = testDatabase()

    private fun paired(): TestGraph = testGraph(db).also {
        runBlocking {
            db.sync().putDevice(SyncDevice("p", "Pixel 8", "cert", 1_700_000_000_000))
            db.sync().putPeer(SyncPeer("p", lastAddress = "192.168.1.42:47110"))
            db.settings().put(
                Setting(
                    "device.sync.details",
                    """{"p":{"app":"0.14.2","platform":"Android 16 · Google Pixel 8","protocol":$SYNC_PROTOCOL,"connectedAtMillis":1000,""" +
                        """"sent":14,"received":231,"takes":["SETTINGS","SUBSCRIPTIONS"],"handoff":true,"relays":true}}""",
                ),
            )
        }
    }

    private fun ComposeUiTest.show(graph: TestGraph) = setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.THIS_DEVICE, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }

    @Test fun aDeviceOpensItsPageAndTheTrailLeadsBack() = runComposeUiTest {
        val graph = paired()
        show(graph)
        onNodeWithTag("device-p").performScrollTo().performClick()
        onNodeWithTag("device-page").assertExists()
        // why: the tiles of the category's other pages belong to its own page, not to a device's
        onNodeWithText(str(CoreRes.string.data_section_backup)).assertDoesNotExist()
        onNodeWithText("Android 16 · Google Pixel 8").assertExists()
        onNodeWithText(str(Res.string.devices_app, "0.14.2", SYNC_PROTOCOL.toString())).assertExists()
        onNodeWithText(str(Res.string.devices_last_counts, "14", "231")).assertExists()
        onNodeWithText(str(Res.string.devices_relays_yes)).assertExists()
        onNodeWithText(str(CoreRes.string.sync_type_subscriptions)).assertExists()
        onNodeWithTag("copy-192.168.1.42:47110").assertExists()
        onNodeWithTag("device-trail").performClick()
        onNodeWithTag("device-page").assertDoesNotExist()
        onNodeWithTag("device-p").assertExists()
    }

    @Test fun aRequestFromTheTrayOpensThatDevicesPage() = runComposeUiTest {
        val graph = paired()
        requestedDevicePage.value = "p"
        show(graph)
        assertNull(requestedDevicePage.value)
    }

    @Test fun thePageSavesTheVpnAddressAndRemovesTheDevice() = runComposeUiTest {
        val graph = paired()
        show(graph)
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("device-p").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("device-p").performScrollTo().performClick()
        onNodeWithTag("device-address").performScrollTo().performTextInput("100.64.0.2")
        onNodeWithTag("device-address-save").performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { db.sync().peer("p")?.address } == "100.64.0.2" }
        onNodeWithTag("device-remove").performScrollTo().performClick()
        onNodeWithText(str(Res.string.devices_remove)).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { db.sync().device("p") } == null }
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("device-page").fetchSemanticsNodes().isEmpty() }
        assertEquals(emptyList(), runBlocking { db.sync().devices() })
    }
}
