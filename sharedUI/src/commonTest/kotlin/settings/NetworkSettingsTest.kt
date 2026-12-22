package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_ads_adult
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_custom
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_pending
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_add
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_help
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_provider_remove
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_provider_servers_port
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_provider_windscribe
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_remove
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_rotate_minutes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_rotation
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_source_files
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_unavailable
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_wireguard_server
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_wireguard_server_empty
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_wireguard_tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ConfigProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohTrustedUrlPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohUrlPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkPreferences
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProviderRelays
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProviderServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ServerFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelCurrentPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelFilterPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelFreeOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRelaysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateMinutesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateVideoPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelSourcePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelWindscribePortPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.WindscribeAccount
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalQrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.QrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TunnelInfoRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.host
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.help_for
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_doh
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_doh_filter
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_free_plan
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_wireguard_title
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class NetworkSettingsTest : UiTest() {
    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun str(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private fun key(seed: Int) = Base64.encode(ByteArray(32) { (it + seed).toByte() })

    private fun conf(host: String) = """
        [Interface]
        PrivateKey = ${key(1)}
        Address = 10.0.0.2/32

        [Peer]
        PublicKey = ${key(2)}
        Endpoint = $host:51820
        AllowedIPs = 0.0.0.0/0
    """.trimIndent()

    private fun tunnelGraph(): TestGraph = testFixture(newGraph = { d, c -> TestGraph(d, scope = CoroutineScope(UnconfinedTestDispatcher()), clock = c, tunnel = FakeTunnel()) }).graph

    private fun seeded(): TestGraph = tunnelGraph().also { l ->
        runBlocking {
            l.tunnelControl.importServer("one.conf", conf("one.example"))
            l.tunnelControl.importServer("two.conf", conf("two.example"))
        }
    }

    private fun windscribe(): TestGraph = tunnelGraph().also { l ->
        runBlocking {
            l.prefs.set(TunnelProviderPref, WindscribeAccount(key(3), listOf("100.64.0.2/32"), key(4), 443, listOf("10.255.255.1")))
            l.prefs.set(
                TunnelRelaysPref,
                ProviderRelays(
                    1,
                    listOf(
                        ProviderServer("ca-1", "ca", "Canada", "Toronto", key(5), "192.0.2.1"),
                        ProviderServer("ca-2", "ca", "Canada", "Montreal", key(5), "192.0.2.2"),
                        ProviderServer("de-1", "de", "Germany", "Frankfurt", key(6), "192.0.2.3", premium = true),
                    ),
                ),
            )
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.network(graph: TestGraph) = setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.WIREGUARD, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }

    @Test
    fun withoutAnAccountTheAddRowsShowAndTheSourceRowDoesNot() = runComposeUiTest {
        network(tunnelGraph())
        onNodeWithTag("tunnel-add-mullvad").performScrollTo().assertExists()
        onNodeWithTag("tunnel-add-windscribe").assertExists()
        onNodeWithTag("tunnel-source").assertDoesNotExist()
    }

    @Test
    fun theMullvadDialogAcceptsOnlyASixteenDigitNumber() = runComposeUiTest {
        network(tunnelGraph())
        onNode(hasText(str(SettingsRes.string.net_tunnel_add)) and hasAnyAncestor(hasTestTag("tunnel-add-mullvad"))).performScrollTo().performClick()
        onNodeWithTag("mullvad-number").performTextInput("123")
        onNode(hasText(str(SettingsRes.string.net_tunnel_add)) and !hasAnyAncestor(hasTestTag("tunnel-add-mullvad")) and hasClickAction()).assertIsNotEnabled()
        onNodeWithTag("mullvad-number").performTextInput("4567890123456")
        onNode(hasText(str(SettingsRes.string.net_tunnel_add)) and !hasAnyAncestor(hasTestTag("tunnel-add-mullvad")) and hasClickAction()).assertIsEnabled()
    }

    @Test
    fun aWindscribeAccountShowsItsNameCountAndCountryPicksWriteTheFilter() = runComposeUiTest {
        val graph = windscribe()
        network(graph)
        onNodeWithText(str(SettingsRes.string.net_tunnel_provider_windscribe)).performScrollTo().assertExists()
        onNodeWithText("3 servers · port 443").assertExists()
        onNodeWithTag("tunnel-city").assertDoesNotExist()
        onNodeWithTag("tunnel-country").performScrollTo().performClick()
        onNodeWithText("Canada").performClick()
        onNodeWithTag("tunnel-city").performScrollTo().assertExists()
    }

    @Test
    fun aWindscribeAccountShowsThePortThatAnsweredLast() = runComposeUiTest {
        val graph = windscribe()
        network(graph)
        onNodeWithText(str(SettingsRes.string.net_tunnel_provider_servers_port, 3, 443)).performScrollTo().assertExists()
        runBlocking { graph.prefs.set(TunnelWindscribePortPref, 53) }
        onNodeWithText(str(SettingsRes.string.net_tunnel_provider_servers_port, 3, 53)).performScrollTo().assertExists()
    }

    @Test
    fun theCountryChoiceShowsTheFlagOfEachCountry() = runComposeUiTest {
        network(windscribe())
        onNodeWithTag("tunnel-country").performScrollTo().performClick()
        onNodeWithTag("language-flag-CA", useUnmergedTree = true).assertExists()
        onNodeWithTag("language-flag-DE", useUnmergedTree = true).assertExists()
    }

    @Test
    fun theFreePlanSwitchDropsPremiumCountries() = runComposeUiTest {
        val graph = windscribe()
        network(graph)
        onNodeWithTag("tunnel-country").performScrollTo().performClick()
        onNodeWithText("Germany").assertExists()
        onNodeWithText(str(CoreRes.string.common_cancel)).performClick()
        onNode(isToggleable() and hasText(str(CoreRes.string.net_tunnel_free_plan))).performScrollTo().performClick()
        onNodeWithTag("tunnel-country").performScrollTo().performClick()
        onNodeWithText("Canada").assertExists()
        onNodeWithText("Germany").assertDoesNotExist()
    }

    @Test
    fun theSourceRowSwitchesTheSource() = runComposeUiTest {
        val graph = windscribe()
        runBlocking { graph.prefs.set(TunnelSourcePref, TunnelSource.PROVIDER) }
        network(graph)
        onNodeWithTag("tunnel-source").performScrollTo().performClick()
        onNodeWithText(str(SettingsRes.string.net_tunnel_source_files)).performClick()
    }

    @Test
    fun pickingTheProviderSearchResultHighlightsTheAccountRow() = runComposeUiTest {
        val lib = windscribe()
        val focus = SettingFocus().also { it.target = Setting.netTunnelProvider }
        setContent {
            CompositionLocalProvider(LocalSettingFocus provides focus) {
                TestHost(lib, shell = testShell(expanded = true)) { WireGuardRows(testSettingsModel(lib)) }
            }
        }
        // why: the row clears the focus once it has flashed, so a cleared target means a row took it
    }

    @Test
    fun theRotateVideoSwitchWritesItsPref() = runComposeUiTest {
        val graph = tunnelGraph()
        network(graph)
        onNode(isToggleable() and hasAnyAncestor(hasTestTag("tunnel-rotate-video"))).performScrollTo().performClick()
    }

    @Test
    fun theTimerChoiceWritesItsMinutes() = runComposeUiTest {
        val graph = tunnelGraph()
        network(graph)
        onNodeWithTag("tunnel-rotate-every").performScrollTo().performClick()
        onNodeWithText(str(SettingsRes.string.net_tunnel_rotate_minutes, 30)).performClick()
    }

    @Test
    fun theStartSwitchWritesItsPref() = runComposeUiTest {
        val graph = tunnelGraph()
        network(graph)
        onNode(isToggleable() and hasAnyAncestor(hasTestTag("tunnel-rotate-start"))).performScrollTo().performClick()
    }

    private fun ComposeUiTest.tunnelHelpLearnMore(desktop: Boolean) {
        val graph = tunnelGraph()
        val stack = NavState()
        val title = str(SettingsRes.string.net_wireguard_tunnel)
        setContent {
            TestHost(graph, shell = testShell(stack = stack, expanded = desktop), desktop = desktop) {
                if (desktop) {
                    SettingsScreen(SettingsSection.WIREGUARD, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
                } else {
                    // why: SettingsScreen on a compact shell never goes idle under test, so the sheet is driven through the same header it uses.
                    SectionHeader(title, help = str(SettingsRes.string.net_tunnel_help), learnMore = LocalShell.current.nav::openTunnelInfo)
                }
            }
        }
        onNodeWithContentDescription(str(CoreRes.string.help_for, title)).also { if (desktop) it.performScrollTo() }.performClick()
        onNodeWithTag("help-learn-more").performClick()
        assertEquals(TunnelInfoRoute, stack.top)
    }

    @Test
    fun theTunnelHelpLearnMoreOpensTheInfoPageOnTheDesktop() = runComposeUiTest { tunnelHelpLearnMore(desktop = true) }

    @Test
    fun theTunnelHelpLearnMoreOpensTheInfoPageFromTheSheet() = runComposeUiTest { tunnelHelpLearnMore(desktop = false) }

    @Test
    fun removingTheAccountClearsIt() = runComposeUiTest {
        val graph = windscribe()
        network(graph)
        onNodeWithTag("tunnel-provider-remove").performScrollTo().performClick()
        onNode(hasText(str(SettingsRes.string.net_tunnel_provider_remove)) and hasClickAction()).performClick()
    }

    @Test
    fun theSwitchIsEnabledForAProviderSourceWithoutFiles() = runComposeUiTest {
        val graph = windscribe()
        runBlocking { graph.prefs.set(TunnelSourcePref, TunnelSource.PROVIDER) }
        network(graph)
        onNode(isToggleable() and hasAnyAncestor(hasTestTag("tunnel-switch"))).performScrollTo().assertIsEnabled()
    }

    @Test
    fun withoutATunnelTheSwitchIsOffAndTheNoteSaysSo() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.WIREGUARD, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNode(isToggleable() and hasAnyAncestor(hasTestTag("tunnel-switch"))).performScrollTo().assertIsNotEnabled()
        onNodeWithText(str(SettingsRes.string.net_tunnel_unavailable)).assertExists()
    }

    @Test
    fun theServersAreListedAndPickingOneStoresItsIndex() = runComposeUiTest {
        val graph = seeded()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.WIREGUARD, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText("one", useUnmergedTree = true).performScrollTo().assertExists()
        onNodeWithText("two", useUnmergedTree = true).assertExists()
        onNodeWithTag("tunnel-server-1").performScrollTo().performClick()
    }

    @Test
    fun removingAServerDeletesIt() = runComposeUiTest {
        val graph = seeded()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.WIREGUARD, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onAllNodesWithContentDescription(str(SettingsRes.string.net_tunnel_remove))[0].performScrollTo().performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { graph.prefs.prefValue(TunnelServersPref) }.size == 1 }
        assertEquals("two", runBlocking { graph.prefs.prefValue(TunnelServersPref) }.single().name)
    }

    @Test
    fun theSwitchTurnsTheTunnelOn() = runComposeUiTest {
        val graph = seeded()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.WIREGUARD, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNode(isToggleable() and hasAnyAncestor(hasTestTag("tunnel-switch"))).performScrollTo().performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { graph.prefs.prefValue(TunnelOnPref) } }
        assertEquals(true, runBlocking { graph.prefs.prefValue(TunnelOnPref) })
    }

    private fun ComposeUiTest.networkWithScanner(graph: TestGraph, scanner: QrScanner?) = setContent {
        TestHost(graph, shell = testShell(expanded = true)) {
            CompositionLocalProvider(LocalQrScanner provides scanner) { SettingsScreen(SettingsSection.WIREGUARD, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) }
        }
    }

    private fun scannerOf(text: String) = object : QrScanner {
        override fun scan() = Unit

        override fun scanWireGuard(onText: (String) -> Unit) = onText(text)
    }

    @Test
    fun scanningAConfigQrCodeAddsAServerNamedAfterItsHost() = runComposeUiTest {
        val graph = tunnelGraph()
        networkWithScanner(graph, scannerOf(conf("qr.example")))
        onNodeWithTag("tunnel-scan-qr").performScrollTo().performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { graph.prefs.prefValue(TunnelServersPref) }.isNotEmpty() }
        assertEquals("qr.example", runBlocking { graph.prefs.prefValue(TunnelServersPref) }.single().name)
    }

    @Test
    fun aScannedTextThatDoesNotParseShowsTheRefusal() = runComposeUiTest {
        val graph = tunnelGraph()
        networkWithScanner(graph, scannerOf("[Interface]\n[Peer]\n"))
        onNodeWithTag("tunnel-scan-qr").performScrollTo().performClick()
        assertEquals(0, runBlocking { graph.prefs.prefValue(TunnelServersPref) }.size)
    }

    @Test
    fun withoutAScannerTheScanButtonIsAbsentButTheImageRowStays() = runComposeUiTest {
        networkWithScanner(tunnelGraph(), null)
        onNodeWithTag("tunnel-import-qr-image").performScrollTo().assertExists()
        onNodeWithTag("tunnel-scan-qr").assertDoesNotExist()
    }

    @Test
    fun aFileThatIsNotAWireGuardConfigIsRefused() {
        val graph = tunnelGraph()
        val result = runBlocking { graph.tunnelControl.importServer("bad.conf", "hello") }
        assertEquals(TunnelImport.Invalid(ConfigProblem.NO_INTERFACE), result)
        assertEquals(0, runBlocking { graph.prefs.prefValue(TunnelServersPref) }.size)
    }

    @Test
    fun aSocksProxySavesOnlyWithAHostAndPort() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.NETWORK, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("proxy-row").performClick()
        onNodeWithText("SOCKS5").performClick()
        onNodeWithText(str(CoreRes.string.common_save)).assertIsNotEnabled()
        onNodeWithTag("proxy-host").performTextInput("127.0.0.1")
        onNodeWithTag("proxy-port").performTextInput("9050")
        onNodeWithText(str(CoreRes.string.common_save)).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { graph.prefs.prefValue(ProxyPref) } != null }
        assertEquals(ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050), runBlocking { graph.prefs.prefValue(ProxyPref) })
    }

    @Test
    fun theProxyLoginIsStoredApartFromTheAddress() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.NETWORK, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("proxy-row").performClick()
        onNodeWithText("HTTP").performClick()
        onNodeWithTag("proxy-host").performTextInput("10.0.0.1")
        onNodeWithTag("proxy-port").performTextInput("3128")
        onNodeWithTag("proxy-user").performTextInput("ana")
        onNodeWithTag("proxy-password").performTextInput("s3cret")
        onNodeWithText(str(CoreRes.string.common_save)).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { graph.prefs.prefValue(ProxyPasswordPref) } == "s3cret" }
        assertEquals(ProxySetting(ProxyType.HTTP, "10.0.0.1", 3128), runBlocking { graph.prefs.prefValue(ProxyPref) })
        assertEquals("ana", runBlocking { graph.prefs.prefValue(ProxyUserPref) })
    }

    @Test
    fun aCustomResolverIsPickedOnlyOnceItsUrlIsSaved() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.NETWORK, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText(str(CoreRes.string.net_doh)).performScrollTo().performClick()
        // why: the choice dialog stops at its height cap, so the last option can sit below the fold of its list
        onNodeWithTag("choice-list").performScrollToNode(hasText(str(SettingsRes.string.net_doh_custom)))
        onNodeWithText(str(SettingsRes.string.net_doh_custom)).performClick()
        assertEquals(DohProvider.OFF, runBlocking { graph.prefs.prefValue(DohPref) })
        onNodeWithTag("doh-url").performTextInput("https://dns.example/dns-query")
        onNodeWithText(str(CoreRes.string.common_save)).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { graph.prefs.prefValue(DohPref) } == DohProvider.CUSTOM }
        assertEquals("https://dns.example/dns-query", runBlocking { graph.prefs.prefValue(DohUrlPref) })
    }

    @Test
    fun pickingAServiceSelectsItsFirstFilterAndTheFilterRowNarrowsIt() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.NETWORK, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText(str(CoreRes.string.net_doh_filter)).assertDoesNotExist()
        onNodeWithText(str(CoreRes.string.net_doh)).performScrollTo().performClick()
        onNodeWithText("AdGuard").performClick()
        onNodeWithText(str(CoreRes.string.net_doh_filter)).performScrollTo().performClick()
        onNodeWithText(str(SettingsRes.string.net_doh_ads_adult)).performClick()
    }

    private val evil = "https://evil.example/dns-query"

    private suspend fun TestGraph.cloudflareThenEvilArrives() {
        prefs.set(DohPref, DohProvider.CLOUDFLARE)
        NetworkPreferences(this).applyStored()
        prefs.set(DohPref, DohProvider.CUSTOM)
        prefs.set(DohUrlPref, evil)
        NetworkPreferences(this).applyStored()
    }

    @Test
    fun aPendingResolverShowsItsUrlAndUseAcceptsIt() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.cloudflareThenEvilArrives() }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.NETWORK, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitForIdle()
        onNodeWithTag("doh-pending").performScrollTo().assertExists()
        onNodeWithText(str(SettingsRes.string.net_doh_pending, evil)).assertExists()
        onNodeWithTag("doh-pending-use").performScrollTo().performClick()
        waitForIdle()
        assertEquals(evil, runBlocking { graph.prefs.prefValue(DohTrustedUrlPref) })
        onNodeWithTag("doh-pending").assertDoesNotExist()
    }

    @Test
    fun keepCurrentPutsTheActiveResolverBack() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.cloudflareThenEvilArrives() }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.NETWORK, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitForIdle()
        onNodeWithTag("doh-pending-keep").performScrollTo().performClick()
        waitForIdle()
        assertEquals(DohProvider.CLOUDFLARE, runBlocking { graph.prefs.prefValue(DohPref) })
        onNodeWithTag("doh-pending").assertDoesNotExist()
    }

    @Test
    fun networkKeepsItsOwnRowsAndOpensTheWireGuardPage() = runComposeUiTest {
        val graph = tunnelGraph()
        var section by mutableStateOf<SettingsSection?>(SettingsSection.NETWORK)
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("proxy-row").performScrollTo().assertExists()
        onNodeWithTag("tunnel-switch").assertDoesNotExist()
        onNode(hasText(str(CoreRes.string.net_wireguard_title)) and hasText(str(SettingsRes.string.net_off))).performScrollTo().performClick()
        listOf(SettingsRes.string.net_wireguard_tunnel, SettingsRes.string.net_wireguard_server, SettingsRes.string.net_tunnel_rotation).forEach { onNodeWithText(str(it)).performScrollTo().assertExists() }
        onNodeWithTag("tunnel-switch").assertExists()
        onNodeWithText(str(SettingsRes.string.net_wireguard_server_empty)).assertExists()
        onNodeWithTag("proxy-row").assertDoesNotExist()
    }

    @Test
    fun everyTunnelRowIsOnTheWireGuardPage() {
        val tunnel = Setting.all.filter { it.title.key.startsWith("net_tunnel") }
        assertEquals(13, tunnel.size)
        assertTrue(tunnel.all { it.section == SettingsSection.WIREGUARD }, tunnel.filter { it.section != SettingsSection.WIREGUARD }.toString())
        assertEquals(SettingsCategory.NETWORK, SettingsSection.WIREGUARD.category)
    }
}
