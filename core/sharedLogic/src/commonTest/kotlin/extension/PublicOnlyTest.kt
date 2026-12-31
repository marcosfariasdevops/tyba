package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.IpAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.resolveLiteral
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PublicOnlyTest {
    private fun keep(host: String, vararg answers: String): List<String>? = publicOnly(host, answers.map(::resolveLiteral)) { a: IpAddress -> a }?.map { it.hostAddress }

    @Test fun aPublicNameThatResolvesOnlyLocallyIsRefused() {
        assertNull(keep("cdn.example.com", "192.168.1.1"))
        assertNull(keep("cdn.example.com", "::1", "fd00::1"))
        assertNull(keep("cdn.example.com"))
    }

    @Test fun aPublicNameKeepsOnlyItsPublicAddresses() {
        assertEquals(listOf("93.184.215.14"), keep("cdn.example.com", "127.0.0.1", "93.184.215.14"))
        assertEquals(listOf("93.184.215.14"), keep("cdn.example.com", "::1", "fd00::1", "93.184.215.14"))
    }

    @Test fun aLocalHostPassesThroughUnfiltered() {
        assertEquals(listOf("192.168.1.5"), keep("192.168.1.5", "192.168.1.5"))
        assertEquals(listOf("192.168.1.5"), keep("nas.local", "192.168.1.5"))
        assertEquals(listOf("0:0:0:0:0:0:0:1"), keep("[::1]", "::1"))
        assertEquals(emptyList(), keep("nas.lan"))
    }
}
