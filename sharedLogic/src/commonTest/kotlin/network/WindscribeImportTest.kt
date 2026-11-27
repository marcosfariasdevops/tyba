package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class WindscribeImportTest {
    private fun key(b: Int) = Base64.getEncoder().encodeToString(ByteArray(32) { b.toByte() })

    private fun config(preshared: Boolean = true, dns: Boolean = true) = buildString {
        appendLine("[Interface]")
        appendLine("PrivateKey = ${key(1)}")
        appendLine("Address = 100.64.1.2/32")
        if (dns) appendLine("DNS = 10.255.255.1")
        appendLine()
        appendLine("[Peer]")
        appendLine("PublicKey = ${key(2)}")
        if (preshared) appendLine("PresharedKey = ${key(3)}")
        appendLine("Endpoint = yyz-10-wg.example:443")
        appendLine("AllowedIPs = 0.0.0.0/0")
    }

    @Test fun valid() {
        val ok = assertIs<WindscribeImport.Ok>(parseWindscribeConfig(config()))
        assertEquals(443, ok.account.port)
        assertEquals(key(3), ok.account.presharedKey)
        assertEquals(listOf("100.64.1.2/32"), ok.account.addresses)
        assertEquals(listOf("10.255.255.1"), ok.account.dns)
    }

    @Test fun noPresharedKey() = assertEquals(WindscribeImport.NoPresharedKey, parseWindscribeConfig(config(preshared = false)))

    @Test fun invalid() = assertEquals(WindscribeImport.Invalid(ConfigProblem.NO_INTERFACE), parseWindscribeConfig("hello"))

    @Test fun dnsFallback() {
        val ok = assertIs<WindscribeImport.Ok>(parseWindscribeConfig(config(dns = false)))
        assertEquals(listOf(WINDSCRIBE_DNS), ok.account.dns)
    }
}
