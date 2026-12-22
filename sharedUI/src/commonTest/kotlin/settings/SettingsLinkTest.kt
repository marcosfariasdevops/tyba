package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_empty
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncPeer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DevicesRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PairRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.requestedDevicePage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_no_subs
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_settings
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_subscriptions
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertNull

/** Links into Settings from the rest of the app (docs/ui.md): each shows the place it names, whatever page was open there. */
@OptIn(ExperimentalTestApi::class)
class SettingsLinkTest : UiTest() {
    private fun s(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.shown(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.awaitText(text: String) = waitUntil(timeoutMillis = 15_000) { shown(text) }

    private fun ComposeUiTest.openBackup() {
        val hint = s(checkNotNull(SettingsSection.BACKUP.page?.hint))
        awaitText(hint)
        onNodeWithText(hint).performScrollTo().performClick()
        awaitText(s(Setting.dataRestore.title))
    }

    /** Presses Settings on the empty Subscriptions page, which already shows, and expects the page that imports. */
    private fun ComposeUiTest.importFromSubscriptions() {
        val empty = s(SubscriptionsRes.string.subs_empty)
        awaitText(empty)
        // why: the rail's own Settings entry has the same label
        onNode(hasText(s(CoreRes.string.nav_settings)) and hasClickAction() and hasAnySibling(hasText(empty))).performScrollTo().performClick()
        awaitText(s(Setting.dataImport.title))
        // why: the page left behind stays composed until its exit ends, with a back arrow of its own
        waitForIdle()
        onNodeWithText(s(Setting.dataRestore.title)).assertDoesNotExist()
    }

    private fun ComposeUiTest.toFeed() = onAllNodes(hasText(s(CoreRes.string.nav_feed)) and hasClickAction()).onFirst().performClick()

    @Test fun theEmptySubscriptionsPageOpensTheImportOverThePageLeftOpenAndAgainAfterBack() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestApp(graph, testPlayerUi(graph)) }
        awaitText(s(Res.string.feed_empty_no_subs))
        onAllNodes(hasContentDescription(s(CoreRes.string.nav_subscriptions)) and hasClickAction()).onFirst().performClick()
        importFromSubscriptions()
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).performClick()
        waitForIdle()
        onNodeWithText(s(Setting.dataImport.title)).assertDoesNotExist()
        toFeed()
        importFromSubscriptions()
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).performClick()
        openBackup()
        toFeed()
        importFromSubscriptions()
    }

    @Test fun aDeviceFromTheTrayOpensItsPageOverTheBackupPage() = runComposeUiTest {
        val db = testDatabase()
        runBlocking {
            db.sync().putDevice(SyncDevice("p", "Pixel 8", "cert", 1_700_000_000_000))
            db.sync().putPeer(SyncPeer("p", lastAddress = "192.168.1.42:47110"))
        }
        val graph = testGraph(db)
        val requests = MutableSharedFlow<DevicesRequest>(extraBufferCapacity = 1)
        setContent { TestApp(graph, testPlayerUi(graph), desktop = DesktopUi(openDevices = requests)) }
        waitForIdle()
        requests.tryEmit(DevicesRequest())
        openBackup()
        requests.tryEmit(DevicesRequest(deviceId = "p"))
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("device-page").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("device-page").assertExists()
        assertNull(requestedDevicePage.value)
    }

    @Test fun aPairingLinkOpensThePairedDevicesOverTheBackupPage() = runComposeUiTest {
        val graph = testGraph()
        val requests = MutableSharedFlow<DevicesRequest>(extraBufferCapacity = 1)
        val pairLink = MutableStateFlow<PairRequest?>(null)
        setContent { TestApp(graph, testPlayerUi(graph), desktop = DesktopUi(openDevices = requests), pairLink = pairLink) }
        waitForIdle()
        requests.tryEmit(DevicesRequest())
        openBackup()
        pairLink.value = PairRequest("tyba://pair?junk", scanned = false)
        awaitText(s(Res.string.devices_none))
        onNodeWithText(s(Setting.dataRestore.title)).assertDoesNotExist()
    }
}
