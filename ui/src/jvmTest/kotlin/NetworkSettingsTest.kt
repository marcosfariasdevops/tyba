package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.library.prefValue
import io.gitlab.marcosfariasdev.tyba.core.network.DohPref
import io.gitlab.marcosfariasdev.tyba.core.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.core.network.DohUrlPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class NetworkSettingsTest {
    private fun str(r: StringResource) = runBlocking { getString(r) }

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
