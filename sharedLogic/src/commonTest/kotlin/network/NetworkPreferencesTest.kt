package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NetworkPreferencesTest {
    @Test fun `picking a service selects its default variant`() = runTest {
        val lib = testGraph()
        NetworkPreferences(lib).pickDohService(DohService.QUAD9)
        assertEquals(DohProvider.QUAD9, lib.prefs.prefValue(DohPref))
        NetworkPreferences(lib).pickDohVariant(DohProvider.QUAD9_UNFILTERED)
        assertEquals(DohProvider.QUAD9_UNFILTERED, lib.prefs.prefValue(DohPref))
        NetworkPreferences(lib).pickDohService(DohService.OFF)
        assertEquals(DohProvider.OFF, lib.prefs.prefValue(DohPref))
    }

    @Test fun `every service has variants led by its own`() {
        DohService.entries.forEach { assertEquals(it, it.default.service, it.name) }
        assertEquals(3, DohService.CLOUDFLARE.variants.size)
        assertEquals(1, DohService.GOOGLE.variants.size)
    }

    @Test fun `a custom URL survives switching service`() = runTest {
        val lib = testGraph()
        assertTrue(NetworkPreferences(lib).setCustomDohUrl(" https://dns.example/dns-query "))
        assertEquals(DohProvider.CUSTOM, lib.prefs.prefValue(DohPref))
        NetworkPreferences(lib).pickDohService(DohService.GOOGLE)
        assertEquals("https://dns.example/dns-query", lib.prefs.prefValue(DohUrlPref))
        NetworkPreferences(lib).pickDohService(DohService.CUSTOM)
        assertEquals(DohProvider.CUSTOM, lib.prefs.prefValue(DohPref))
    }

    @Test fun `an invalid custom URL never leaves a custom choice without a URL`() = runTest {
        val lib = testGraph()
        listOf("", "  ", "http://dns.example", "dns.example").forEach { assertFalse(NetworkPreferences(lib).setCustomDohUrl(it), it) }
        assertEquals(DohProvider.OFF, lib.prefs.prefValue(DohPref))
        NetworkPreferences(lib).pickDohService(DohService.CUSTOM)
        assertEquals(DohProvider.OFF, lib.prefs.prefValue(DohPref))
        assertEquals("", lib.prefs.prefValue(DohUrlPref))
    }

    @Test fun `a proxy overrides the resolver only while the resolver is on`() = runTest {
        val proxy = ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050)
        assertFalse(NetworkSettings(proxy = proxy).proxyOverridesDoh)
        assertFalse(NetworkSettings(doh = DohProvider.GOOGLE).proxyOverridesDoh)
        assertTrue(NetworkSettings(proxy, DohProvider.GOOGLE).proxyOverridesDoh)
        val lib = testGraph()
        lib.prefs.set(ProxyPref, proxy)
        assertEquals(proxy, lib.prefs.prefValue(ProxyPref))
        lib.prefs.set(ProxyPref, null)
        assertEquals(null, lib.prefs.prefValue(ProxyPref))
    }

    @Test fun `the proxy login is stored with the proxy and dropped with it, and never backed up`() = runTest {
        val lib = testGraph()
        NetworkPreferences(lib).setProxy(ProxySetting(ProxyType.HTTP, "10.0.0.1", 3128, "ana", "s3cret"))
        assertEquals("ana", NetworkPreferences(lib).storedProxy()?.user)
        assertEquals("s3cret", NetworkPreferences(lib).storedProxy()?.password)
        assertEquals(PrefScope.DEVICE, ProxyUserPref.scope)
        assertEquals(PrefScope.DEVICE, ProxyPasswordPref.scope)
        NetworkPreferences(lib).setProxy(null)
        assertEquals(null, NetworkPreferences(lib).storedProxy())
        assertEquals("", lib.prefs.prefValue(ProxyPasswordPref))
    }

    @Test fun `the stored proxy applies in a start-up coroutine that requests wait for`() = runBlocking {
        val lib = testGraph()
        val proxy = ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050)
        NetworkPreferences(lib).setProxy(proxy)
        try {
            startAppNetwork(lib.network, lib.tunnelControl, NetworkPreferences(lib))
            AppNetwork.ensureTunnel()
            assertEquals(proxy, AppNetwork.settings.proxy)
        } finally {
            // why: waits for the watch() collector, so an emission already running cannot put the proxy back after the reset below
            lib.scope.coroutineContext.job.cancelAndJoin()
            AppNetwork.startup = null
            AppNetwork.tunnelHooks = null
            AppNetwork.apply(NetworkSettings())
        }
    }

    private val evil = "https://evil.example/dns-query"

    private suspend fun TestGraph.arrive(provider: DohProvider, url: String = "") {
        db.settings().put(Setting(DohPref.key, DohPref.encode(provider)))
        db.settings().put(Setting(DohUrlPref.key, DohUrlPref.encode(url)))
    }

    @Test fun `resolveDoh applies a preset from elsewhere, a typed custom URL, and holds any other custom URL`() {
        val cloudflare = DohChoice(DohProvider.CLOUDFLARE)
        assertEquals(DohResolution(DohChoice(DohProvider.GOOGLE), null), resolveDoh(DohProvider.GOOGLE, "", "", cloudflare))
        assertEquals(DohResolution(DohChoice(DohProvider.OFF), null), resolveDoh(DohProvider.OFF, "", "", cloudflare))
        assertEquals(DohResolution(DohChoice(DohProvider.CUSTOM, evil), null), resolveDoh(DohProvider.CUSTOM, evil, evil, cloudflare))
        assertEquals(DohResolution(cloudflare, evil), resolveDoh(DohProvider.CUSTOM, evil, "https://mine.example/dns-query", cloudflare))
        assertEquals(DohResolution(DohChoice(DohProvider.OFF), evil), resolveDoh(DohProvider.CUSTOM, evil, null, null))
    }

    @Test fun `a choice survives its stored form`() {
        (DohProvider.entries - DohProvider.CUSTOM).forEach { assertEquals(DohChoice(it), DohChoice.decode(DohChoice(it).encode())) }
        assertEquals(DohChoice(DohProvider.CUSTOM, evil), DohChoice.decode(DohChoice(DohProvider.CUSTOM, evil).encode()))
        listOf("", "CUSTOM", "CUSTOM http://x", "nope").forEach { assertEquals(null, DohChoice.decode(it), it) }
    }

    @Test fun `a custom URL from a backup or a peer waits, and Use applies it`() = runTest {
        val lib = testGraph()
        NetworkPreferences(lib).pickDohService(DohService.CLOUDFLARE)
        NetworkPreferences(lib).applyStored()
        lib.arrive(DohProvider.CUSTOM, evil)
        NetworkPreferences(lib).applyStored()
        try {
            assertEquals(DohProvider.CLOUDFLARE, AppNetwork.settings.doh)
            assertEquals(evil, NetworkPreferences(lib).pendingDohUrl().first())
            NetworkPreferences(lib).confirmDohUrl()
            NetworkPreferences(lib).applyStored()
            assertEquals(DohProvider.CUSTOM, AppNetwork.settings.doh)
            assertEquals(evil, AppNetwork.settings.dohUrl)
            assertEquals(null, NetworkPreferences(lib).pendingDohUrl().first())
        } finally {
            AppNetwork.apply(NetworkSettings())
        }
    }

    @Test fun `Keep current puts the active choice back and clears the pending URL`() = runTest {
        val lib = testGraph()
        NetworkPreferences(lib).pickDohService(DohService.CLOUDFLARE)
        NetworkPreferences(lib).applyStored()
        lib.arrive(DohProvider.CUSTOM, evil)
        NetworkPreferences(lib).applyStored()
        try {
            NetworkPreferences(lib).keepCurrentDoh()
            assertEquals(DohProvider.CLOUDFLARE, lib.prefs.prefValue(DohPref))
            assertEquals("", lib.prefs.prefValue(DohUrlPref))
            assertEquals(null, NetworkPreferences(lib).pendingDohUrl().first())
        } finally {
            AppNetwork.apply(NetworkSettings())
        }
    }

    @Test fun `a preset from elsewhere applies at once`() = runTest {
        val lib = testGraph()
        NetworkPreferences(lib).pickDohService(DohService.CLOUDFLARE)
        NetworkPreferences(lib).applyStored()
        lib.arrive(DohProvider.QUAD9)
        NetworkPreferences(lib).applyStored()
        try {
            assertEquals(DohProvider.QUAD9, AppNetwork.settings.doh)
            assertEquals(null, NetworkPreferences(lib).pendingDohUrl().first())
        } finally {
            AppNetwork.apply(NetworkSettings())
        }
    }

    @Test fun `a first start with an existing custom URL keeps it with nothing pending`() = runTest {
        val lib = testGraph()
        lib.arrive(DohProvider.CUSTOM, "https://mine.example/dns-query")
        NetworkPreferences(lib).applyStored()
        try {
            assertEquals(DohProvider.CUSTOM, AppNetwork.settings.doh)
            assertEquals(null, NetworkPreferences(lib).pendingDohUrl().first())
        } finally {
            AppNetwork.apply(NetworkSettings())
        }
    }

    @Test fun `a URL typed on this device applies with no prompt`() = runTest {
        val lib = testGraph()
        NetworkPreferences(lib).applyStored()
        NetworkPreferences(lib).setCustomDohUrl(evil)
        NetworkPreferences(lib).applyStored()
        try {
            assertEquals(DohProvider.CUSTOM, AppNetwork.settings.doh)
            assertEquals(null, NetworkPreferences(lib).pendingDohUrl().first())
        } finally {
            AppNetwork.apply(NetworkSettings())
        }
    }
}
