package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ConfigProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohUrlPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelCurrentPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.importTunnelServer
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class NetworkSettingsTest {
    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun key(seed: Int) = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { (it + seed).toByte() })

    private fun conf(host: String) = """
        [Interface]
        PrivateKey = ${key(1)}
        Address = 10.0.0.2/32

        [Peer]
        PublicKey = ${key(2)}
        Endpoint = $host:51820
        AllowedIPs = 0.0.0.0/0
    """.trimIndent()

    private fun tunnelLibrary(): Library = testFixture(newLibrary = { d, c -> Library(d, scope = CoroutineScope(Dispatchers.Unconfined), clock = c, tunnel = FakeTunnel()) }).library

    private fun seeded(): Library = tunnelLibrary().also { l ->
        runBlocking {
            l.importTunnelServer("one.conf", conf("one.example"))
            l.importTunnelServer("two.conf", conf("two.example"))
        }
    }

    @Test
    fun withoutATunnelTheSwitchIsOffAndTheNoteSaysSo() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.NETWORK, {}, null) } }
        onNode(isToggleable() and hasAnyAncestor(hasTestTag("tunnel-switch"))).performScrollTo().assertIsNotEnabled()
        onNodeWithText(str(Res.string.net_tunnel_unavailable)).assertExists()
    }

    @Test
    fun theServersAreListedAndPickingOneStoresItsIndex() = runComposeUiTest {
        val library = seeded()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.NETWORK, {}, null) } }
        onNodeWithText("one", useUnmergedTree = true).performScrollTo().assertExists()
        onNodeWithText("two", useUnmergedTree = true).assertExists()
        onNodeWithTag("tunnel-server-1").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { library.prefValue(TunnelCurrentPref) } == 1 }
    }

    @Test
    fun removingAServerDeletesIt() = runComposeUiTest {
        val library = seeded()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.NETWORK, {}, null) } }
        onAllNodesWithContentDescription(str(Res.string.net_tunnel_remove))[0].performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { library.prefValue(TunnelServersPref) }.size == 1 }
        assertEquals("two", runBlocking { library.prefValue(TunnelServersPref) }.single().name)
    }

    @Test
    fun theSwitchTurnsTheTunnelOn() = runComposeUiTest {
        val library = seeded()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.NETWORK, {}, null) } }
        onNode(isToggleable() and hasAnyAncestor(hasTestTag("tunnel-switch"))).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { library.prefValue(TunnelOnPref) } }
        assertEquals(true, runBlocking { library.prefValue(TunnelOnPref) })
    }

    @Test
    fun aFileThatIsNotAWireGuardConfigIsRefused() {
        val library = tunnelLibrary()
        val result = runBlocking { library.importTunnelServer("bad.conf", "hello") }
        assertEquals(TunnelImport.Invalid(ConfigProblem.NO_INTERFACE), result)
        assertEquals(0, runBlocking { library.prefValue(TunnelServersPref) }.size)
    }

    @Test
    fun aSocksProxySavesOnlyWithAHostAndPort() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.NETWORK, {}, null) } }
        onNodeWithTag("proxy-row").performClick()
        onNodeWithText("SOCKS5").performClick()
        onNodeWithText(str(Res.string.common_save)).assertIsNotEnabled()
        onNodeWithTag("proxy-host").performTextInput("127.0.0.1")
        onNodeWithTag("proxy-port").performTextInput("9050")
        onNodeWithText(str(Res.string.common_save)).performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { library.prefValue(ProxyPref) } != null }
        assertEquals(ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050), runBlocking { library.prefValue(ProxyPref) })
    }

    @Test
    fun theProxyLoginIsStoredApartFromTheAddress() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.NETWORK, {}, null) } }
        onNodeWithTag("proxy-row").performClick()
        onNodeWithText("HTTP").performClick()
        onNodeWithTag("proxy-host").performTextInput("10.0.0.1")
        onNodeWithTag("proxy-port").performTextInput("3128")
        onNodeWithTag("proxy-user").performTextInput("ana")
        onNodeWithTag("proxy-password").performTextInput("s3cret")
        onNodeWithText(str(Res.string.common_save)).performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { library.prefValue(ProxyPasswordPref) } == "s3cret" }
        assertEquals(ProxySetting(ProxyType.HTTP, "10.0.0.1", 3128), runBlocking { library.prefValue(ProxyPref) })
        assertEquals("ana", runBlocking { library.prefValue(ProxyUserPref) })
    }

    @Test
    fun aCustomResolverIsPickedOnlyOnceItsUrlIsSaved() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.NETWORK, {}, null) } }
        onNodeWithText(str(Res.string.net_doh)).performScrollTo().performClick()
        onNodeWithText(str(Res.string.net_doh_custom)).performClick()
        assertEquals(DohProvider.OFF, runBlocking { library.prefValue(DohPref) })
        onNodeWithTag("doh-url").performTextInput("https://dns.example/dns-query")
        onNodeWithText(str(Res.string.common_save)).performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { library.prefValue(DohPref) } == DohProvider.CUSTOM }
        assertEquals("https://dns.example/dns-query", runBlocking { library.prefValue(DohUrlPref) })
    }

    @Test
    fun pickingAServiceSelectsItsFirstFilterAndTheFilterRowNarrowsIt() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.NETWORK, {}, null) } }
        onNodeWithText(str(Res.string.net_doh_filter)).assertDoesNotExist()
        onNodeWithText(str(Res.string.net_doh)).performScrollTo().performClick()
        onNodeWithText("AdGuard").performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { library.prefValue(DohPref) } == DohProvider.ADGUARD }
        onNodeWithText(str(Res.string.net_doh_filter)).performScrollTo().performClick()
        onNodeWithText(str(Res.string.net_doh_ads_adult)).performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { library.prefValue(DohPref) } == DohProvider.ADGUARD_FAMILY }
    }
}
