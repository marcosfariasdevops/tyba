package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.IpAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.resolveLiteral
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RelayTargetTest {
    private fun lookup(vararg ips: String): (String) -> List<IpAddress> = { ips.map(::resolveLiteral) }

    @Test fun onlyPublicAddressesOn80And443AreRelayed() {
        assertEquals("93.184.215.14", relayTarget("example.com", 443, lookup("93.184.215.14"), local = emptyList()).hostAddress)
        assertEquals("2606:2800:21f:cb07:6820:80da:af6b:8b2c", relayTarget("example.com", 80, lookup("2606:2800:21f:cb07:6820:80da:af6b:8b2c"), local = emptyList()).hostAddress)
        listOf(
            "127.0.0.1", "0.0.0.0", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.1.1", "100.64.0.1", "100.127.255.254", "224.0.0.251", "255.255.255.255",
            "::1", "::", "fe80::1", "fd7a:115c:a1e0::1", "fc00::1", "ff02::fb", "::ffff:192.168.1.1",
        )
            .forEach { ip -> assertEquals(BYE_REFUSED, assertFailsWith<TunnelException>(ip) { relayTarget("x.example", 443, lookup(ip), local = emptyList()) }.reason) }
        assertEquals(BYE_REFUSED, assertFailsWith<TunnelException> { relayTarget("x.example", 443, lookup("93.184.215.14", "10.0.0.1"), local = emptyList()) }.reason)
        assertEquals(BYE_REFUSED, assertFailsWith<TunnelException> { relayTarget("example.com", 22, lookup("93.184.215.14"), local = emptyList()) }.reason)
        assertTrue(isPublicAddress(resolveLiteral("100.128.0.1")))
        assertFalse(isPublicAddress(resolveLiteral("100.100.100.100")))
        listOf("64:ff9b::a00:1", "2002:a00:1::1", "198.18.0.1", "198.19.255.1", "192.0.0.8").forEach { assertFalse(isPublicAddress(resolveLiteral(it)), it) }
        assertTrue(isPublicAddress(resolveLiteral("64:ff9b::5db8:d70e")))
        listOf("::a00:1", "::808:808", "64:ff9b:1::1", "2001:0:4136:e378::1").forEach { assertFalse(isPublicAddress(resolveLiteral(it)), it) }
    }

    @Test fun aTargetInsideOneOfThisDevicesOwnNetworksIsRefused() {
        val v6 = listOf(LocalNet(resolveLiteral("2a01:db8:1:2::5"), 64, vpn = false))
        val v4 = listOf(LocalNet(resolveLiteral("93.184.215.5"), 24, vpn = false))
        assertEquals(BYE_REFUSED, assertFailsWith<TunnelException> { relayTarget("nas.example", 443, lookup("2a01:db8:1:2::10"), local = v6) }.reason)
        assertEquals(BYE_REFUSED, assertFailsWith<TunnelException> { relayTarget("nas.example", 443, lookup("93.184.215.14"), local = v4) }.reason)
        assertEquals(resolveLiteral("2a01:db8:1:3::10"), relayTarget("nas.example", 443, lookup("2a01:db8:1:3::10"), local = v6))
        assertEquals("93.184.216.14", relayTarget("nas.example", 443, lookup("93.184.216.14"), local = v4).hostAddress)
    }

    @Test fun aNameThatDoesNotResolveIsUnreachable() {
        assertEquals(BYE_UNREACHABLE, assertFailsWith<TunnelException> { relayTarget("x.example", 443, { error("no") }, local = emptyList()) }.reason)
        assertEquals(BYE_UNREACHABLE, assertFailsWith<TunnelException> { relayTarget("x.example", 443, { emptyList() }, local = emptyList()) }.reason)
    }
}
