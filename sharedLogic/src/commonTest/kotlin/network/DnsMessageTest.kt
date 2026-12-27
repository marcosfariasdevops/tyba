package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import okio.IOException
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private fun String.unhex(): ByteArray = filterNot { it == ' ' }.let { hex -> ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() } }

private const val QUESTION = "0161 07 6578616d706c65 00 0001 0001"

class DnsMessageTest {
    @Test fun aQueryAsksForOneRecordTypeWithTheIdZero() {
        assertContentEquals("0000 0100 0001 0000 0000 0000 $QUESTION".unhex(), dnsQuery("a.example", DnsType.A))
        assertContentEquals("0000 0100 0001 0000 0000 0000 0161 07 6578616d706c65 00 001c 0001".unhex(), dnsQuery("a.example.", DnsType.AAAA))
    }

    @Test fun aNameDnsCannotAskForIsRefused() {
        for (host in listOf("", ".", "a..b", ".a", "a b", "a\u0000b", "é.example", "l".repeat(64) + ".example", List(5) { "l".repeat(60) }.joinToString("."))) {
            assertFailsWith<IOException>(host) { dnsQuery(host, DnsType.A) }
        }
    }

    @Test fun theAddressesAfterAnAliasAreRead() {
        val message = "0000 8180 0001 0003 0000 0000 $QUESTION" +
            " c00c 0005 0001 0000003c 0004 0162c00e" +
            " c027 0001 0001 0000003c 0004 5db8d822" +
            " 0162 c00e 0001 0001 0000003c 0004 5db8d823"
        assertEquals(listOf("93.184.216.34", "93.184.216.35"), dnsAddresses(message.unhex(), DnsType.A).map { it.hostAddress })
        assertEquals(emptyList(), dnsAddresses(message.unhex(), DnsType.AAAA))
    }

    @Test fun anIpv6AddressIsRead() {
        val message = "0000 8180 0000 0001 0000 0000 00 001c 0001 0000003c 0010 26064700000000000000000000001111"
        assertEquals(listOf("2606:4700:0:0:0:0:0:1111"), dnsAddresses(message.unhex(), DnsType.AAAA).map { it.hostAddress })
    }

    @Test fun anErrorAnswerFails() {
        for (code in listOf("8183", "8182", "8185")) assertFailsWith<IOException> { dnsAddresses("0000 $code 0000 0000 0000 0000".unhex(), DnsType.A) }
    }

    @Test fun aMalformedAnswerFails() {
        val malformed = mapOf(
            "empty" to "",
            "a short header" to "0000 8180 0000",
            "a query" to "0000 0100 0000 0000 0000 0000",
            "an answer that is not there" to "0000 8180 0000 0001 0000 0000",
            "a label past the end" to "0000 8180 0000 0001 0000 0000 3f61",
            "a reserved label type" to "0000 8180 0000 0001 0000 0000 80 0001 0001 0000003c 0004 01020304",
            "data past the end" to "0000 8180 0000 0001 0000 0000 00 0001 0001 0000003c 0005 01020304",
            "an IPv4 address of another size" to "0000 8180 0000 0001 0000 0000 00 0001 0001 0000003c 0003 010203",
            "a pointer cut short" to "0000 8180 0000 0001 0000 0000 c0",
        )
        for ((what, message) in malformed) assertFailsWith<IOException>(what) { dnsAddresses(message.unhex(), DnsType.A) }
    }

    @Test fun arbitraryBytesEitherReadOrFailAsAnIoError() {
        val random = Random(1625)
        repeat(5_000) {
            val message = random.nextBytes(random.nextInt(80)).also { if (it.size > 3) it[2] = 0x81.toByte() }
            runCatching { dnsAddresses(message, DnsType.A) }.onFailure { assertEquals(true, it is IOException, "$it") }
        }
    }
}
