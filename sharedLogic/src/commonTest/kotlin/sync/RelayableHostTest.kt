package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RelayableHostTest {
    @Test fun namesAndAddressesOfTheInternetMayBeRelayed() {
        for (host in listOf("example.com", "example.com.", "1.example", "8.8.8.8", "[2606:4700:4700::1111]", "x0.example")) assertTrue(isRelayableHost(host), host)
    }

    @Test fun whatOnlyThisDeviceOrItsNetworkAnswersMayNot() {
        for (host in listOf("localhost", "LOCALHOST.", "a.localhost", "nas", "tv.local", "127.0.0.1", "127.0.0.1.", "192.168.1.5", "169.254.1.1", "[::1]", "[::ffff:127.0.0.1]", "[fe80::1]", "")) {
            assertFalse(isRelayableHost(host), host)
        }
    }

    @Test fun anAddressInAnotherNotationMayNot() {
        // why: the system reads these as 127.0.0.1
        val numbers = listOf("127.1", "2130706433", "0x7f000001", "0x7f.0.0.1", "0177.0.0.1", "127.0.0.0x1", "1.2.3.4.5", "256.1.1.1")
        val odd = listOf("127.0.0.1..", "127.1..", "[127.0.0.1]", "127.0.0.%31", "127.0.0.1%2e", "a..example.com", "１２７.0.0.1", "127。0。0。1", "ｌocalhost")
        for (host in numbers + odd) assertFalse(isRelayableHost(host), host)
    }
}
