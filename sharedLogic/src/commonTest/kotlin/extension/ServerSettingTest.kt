package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerSettingTest {
    @Test fun normalisesAnAddress() {
        assertEquals("http://nas:8096", normalizeServerUrl("HTTP://NAS:8096/"))
        assertEquals("https://jf.example.com/base", normalizeServerUrl("https://jf.example.com:443/base/?x=1#f"))
        assertEquals("http://192.168.1.10:8096", normalizeServerUrl("http://192.168.1.10:8096"))
        assertEquals("http://[fd00::5]:8096", normalizeServerUrl("http://[FD00::5]:8096/"))
    }

    @Test fun refusesABadAddress() {
        for (bad in listOf("nas:8096", "ftp://nas", "http://u:p@nas", "http://a_b", "http://nas:0", "")) {
            assertFailsWith<ExtensionRejected>(bad) { normalizeServerUrl(bad) }
        }
    }

    @Test fun knowsPrivateNetworkHosts() {
        for (h in listOf("10.1.2.3", "172.16.0.1", "192.168.1.10", "169.254.1.1", "fd00::1", "fe80::1", "127.0.0.1", "nas", "tv.local")) assertTrue(isPrivateNetworkHost(h), h)
        for (h in listOf("8.8.8.8", "2001:db8::1", "media.example.com")) assertFalse(isPrivateNetworkHost(h), h)
    }

    @Test fun warnsOnlyForCleartextToAPublicHost() {
        assertTrue(sendsSecretInClear("http://media.example.com"))
        assertFalse(sendsSecretInClear("https://media.example.com"))
        assertFalse(sendsSecretInClear("http://192.168.1.10:8096"))
    }

    @Test fun exactHostsAreMatchedExactly() = runTest {
        val http = AllowlistedHttp(emptyList(), listOf("nas", "fd00::5")) { HttpResponse(it.url, 200, emptyMap(), "") }
        assertEquals(200, http.fetch(HttpRequest("http://nas:8096/x")).status)
        assertEquals(200, http.fetch(HttpRequest("http://[fd00::5]:8096/x")).status)
        assertFailsWith<ExtensionRejected> { http.fetch(HttpRequest("http://x.nas/")) }
        assertFailsWith<ExtensionRejected> { http.fetch(HttpRequest("http://nas.evil.com/")) }
    }
}
