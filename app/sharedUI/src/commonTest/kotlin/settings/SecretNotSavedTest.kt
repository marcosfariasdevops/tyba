package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_add
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_not_saved
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_not_saved
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_keychain
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_locked
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalQrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.QrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What Settings › Network says when the secret store refuses what the user entered (ADR 0023): that it was not saved, and why. */
@OptIn(ExperimentalTestApi::class)
class SecretNotSavedTest : UiTest() {
    private fun str(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private val why get() = str(SettingsRes.string.secrets_store_locked, str(SettingsRes.string.secrets_store_keychain))

    private val vault = FakeSecretVault(SecretBackend.KEYCHAIN).apply {
        available = false
        failure = SecretFailure.LOCKED
    }

    private fun graph(): TestGraph = testFixture(newGraph = { d, c -> TestGraph(d, scope = CoroutineScope(UnconfinedTestDispatcher()), clock = c, tunnel = FakeTunnel(), secretVault = vault) }).graph

    private fun ComposeUiTest.open(graph: TestGraph, section: SettingsSection, scanner: QrScanner? = null) = setContent {
        TestHost(graph, shell = testShell(expanded = true)) {
            CompositionLocalProvider(LocalQrScanner provides scanner) { SettingsScreen(section, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) }
        }
    }

    private fun ComposeUiTest.waitFor(text: String) {
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(text).performScrollTo().assertExists()
    }

    @Test
    fun aProxyWhoseLoginCannotBeStoredIsNotSaved() = runComposeUiTest {
        val graph = graph()
        open(graph, SettingsSection.NETWORK)
        onNodeWithTag("proxy-row").performClick()
        onNodeWithText("HTTP").performClick()
        onNodeWithTag("proxy-host").performTextInput("10.0.0.1")
        onNodeWithTag("proxy-port").performTextInput("3128")
        onNodeWithTag("proxy-user").performTextInput("ana")
        onNodeWithTag("proxy-password").performTextInput("s3cret")
        onNodeWithText(str(CoreRes.string.common_save)).performClick()
        waitFor(str(SettingsRes.string.secrets_not_saved, why))
        assertNull(runBlocking { graph.prefs.prefValue(ProxyPref) })
    }

    @Test
    fun aServerThatCannotBeStoredIsNamedWithTheReason() = runComposeUiTest {
        val graph = graph()
        val key = Base64.encode(ByteArray(32) { it.toByte() })
        val scanner = object : QrScanner {
            override fun scan() = Unit

            override fun scanWireGuard(onText: (String) -> Unit) = onText("[Interface]\nPrivateKey = $key\nAddress = 10.0.0.2/32\n[Peer]\nPublicKey = $key\nEndpoint = qr.example:51820\n")
        }
        open(graph, SettingsSection.WIREGUARD, scanner)
        onNodeWithTag("tunnel-scan-qr").performScrollTo().performClick()
        waitFor(str(SettingsRes.string.net_tunnel_not_saved, "qr.example.conf", why))
        assertEquals(emptyList(), runBlocking { graph.prefs.prefValue(TunnelServersPref) })
    }

    @Test
    fun aProviderAccountThatCannotBeStoredIsNotAdded() = runComposeUiTest {
        val graph = graph()
        open(graph, SettingsSection.WIREGUARD)
        val inRow = hasAnyAncestor(hasTestTag("tunnel-add-mullvad"))
        onNode(hasText(str(SettingsRes.string.net_tunnel_add)) and inRow).performScrollTo().performClick()
        onNodeWithTag("mullvad-number").performTextInput("1234567890123456")
        onNode(hasText(str(SettingsRes.string.net_tunnel_add)) and !inRow and hasClickAction()).performClick()
        waitFor(str(SettingsRes.string.secrets_not_saved, why))
        assertNull(runBlocking { graph.prefs.prefValue(TunnelProviderPref) })
    }
}
