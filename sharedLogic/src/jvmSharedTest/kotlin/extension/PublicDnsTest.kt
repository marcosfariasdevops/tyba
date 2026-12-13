package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import okhttp3.Dns
import java.net.InetAddress
import java.net.UnknownHostException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PublicDnsTest {
    private fun dns(vararg answers: String) = PublicOnlyDns(Dns { listOf(*answers).map(InetAddress::getByName) })

    @Test fun aPublicNameThatResolvesOnlyLocallyIsRefused() {
        assertFailsWith<UnknownHostException> { dns("192.168.1.1").lookup("cdn.example.com") }
    }

    @Test fun aPublicNameKeepsOnlyItsPublicAddresses() {
        assertEquals(listOf(InetAddress.getByName("93.184.215.14")), dns("127.0.0.1", "93.184.215.14").lookup("cdn.example.com"))
    }

    @Test fun aLocalHostPassesThrough() {
        assertEquals(listOf(InetAddress.getByName("192.168.1.5")), dns("192.168.1.5").lookup("192.168.1.5"))
        assertEquals(listOf(InetAddress.getByName("192.168.1.5")), dns("192.168.1.5").lookup("nas.local"))
    }

    @Test fun localIpv6AddressesAreDropped() {
        assertEquals(listOf(InetAddress.getByName("93.184.215.14")), dns("::1", "fd00::1", "93.184.215.14").lookup("cdn.example.com"))
        assertFailsWith<UnknownHostException> { dns("::1", "fd00::1").lookup("cdn.example.com") }
    }
}
