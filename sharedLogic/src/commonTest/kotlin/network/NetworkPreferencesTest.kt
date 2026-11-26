package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NetworkPreferencesTest {
    @Test fun `picking a service selects its default variant`() = runTest {
        val lib = testLibrary()
        lib.pickDohService(DohService.QUAD9)
        assertEquals(DohProvider.QUAD9, lib.prefValue(DohPref))
        lib.pickDohVariant(DohProvider.QUAD9_UNFILTERED)
        assertEquals(DohProvider.QUAD9_UNFILTERED, lib.prefValue(DohPref))
        lib.pickDohService(DohService.OFF)
        assertEquals(DohProvider.OFF, lib.prefValue(DohPref))
    }

    @Test fun `every service has variants led by its own`() {
        DohService.entries.forEach { assertEquals(it, it.default.service, it.name) }
        assertEquals(3, DohService.CLOUDFLARE.variants.size)
        assertEquals(1, DohService.GOOGLE.variants.size)
    }

    @Test fun `a custom URL survives switching service`() = runTest {
        val lib = testLibrary()
        assertTrue(lib.setCustomDohUrl(" https://dns.example/dns-query "))
        assertEquals(DohProvider.CUSTOM, lib.prefValue(DohPref))
        lib.pickDohService(DohService.GOOGLE)
        assertEquals("https://dns.example/dns-query", lib.prefValue(DohUrlPref))
        lib.pickDohService(DohService.CUSTOM)
        assertEquals(DohProvider.CUSTOM, lib.prefValue(DohPref))
    }

    @Test fun `an invalid custom URL never leaves a custom choice without a URL`() = runTest {
        val lib = testLibrary()
        listOf("", "  ", "http://dns.example", "dns.example").forEach { assertFalse(lib.setCustomDohUrl(it), it) }
        assertEquals(DohProvider.OFF, lib.prefValue(DohPref))
        lib.pickDohService(DohService.CUSTOM)
        assertEquals(DohProvider.OFF, lib.prefValue(DohPref))
        assertEquals("", lib.prefValue(DohUrlPref))
    }

    @Test fun `a proxy overrides the resolver only while the resolver is on`() = runTest {
        val proxy = ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050)
        assertFalse(NetworkSettings(proxy = proxy).proxyOverridesDoh)
        assertFalse(NetworkSettings(doh = DohProvider.GOOGLE).proxyOverridesDoh)
        assertTrue(NetworkSettings(proxy, DohProvider.GOOGLE).proxyOverridesDoh)
        val lib = testLibrary()
        lib.set(ProxyPref, proxy)
        assertEquals(proxy, lib.prefValue(ProxyPref))
        lib.set(ProxyPref, null)
        assertEquals(null, lib.prefValue(ProxyPref))
    }

    @Test fun `the proxy login is stored with the proxy and dropped with it, and never backed up`() = runTest {
        val lib = testLibrary()
        lib.setProxy(ProxySetting(ProxyType.HTTP, "10.0.0.1", 3128, "ana", "s3cret"))
        assertEquals("ana", lib.storedProxy()?.user)
        assertEquals("s3cret", lib.storedProxy()?.password)
        assertEquals(PrefScope.DEVICE, ProxyUserPref.scope)
        assertEquals(PrefScope.DEVICE, ProxyPasswordPref.scope)
        lib.setProxy(null)
        assertEquals(null, lib.storedProxy())
        assertEquals("", lib.prefValue(ProxyPasswordPref))
    }
}
