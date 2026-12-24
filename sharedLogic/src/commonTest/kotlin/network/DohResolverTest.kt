package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.testing.breakBodiesOff
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val URL = "https://dns.quad9.net/dns-query"
private const val TYPE_AAAA: Byte = 28

private fun answer(vararg addresses: String): ByteArray {
    val records = addresses.map { resolveLiteral(it).bytes }.map { byteArrayOf(0, 0, if (it.size == 4) 1 else TYPE_AAAA, 0, 1, 0, 0, 0, 60, 0, it.size.toByte()) + it }
    return records.fold(byteArrayOf(0, 0, 0x81.toByte(), 0x80.toByte(), 0, 0, 0, addresses.size.toByte(), 0, 0, 0, 0), ByteArray::plus)
}

private val NXDOMAIN = byteArrayOf(0, 0, 0x81.toByte(), 0x83.toByte(), 0, 0, 0, 0, 0, 0, 0, 0)

class DohResolverTest {
    private var status = HttpStatusCode.OK

    /** A resolver that answers the AAAA question with [v6] and the A question with [v4]; null never answers. */
    // why: the engine's own dispatcher is a real one, on which the timeout of the test's clock would pass before any answer
    private fun TestScope.client(v6: ByteArray?, v4: ByteArray?) = HttpClient(MockEngine) {
        engine {
            dispatcher = UnconfinedTestDispatcher(testScheduler)
            addHandler { request ->
                assertEquals(URL, request.url.toString())
                assertEquals(HttpMethod.Post, request.method)
                assertEquals("application/dns-message", request.headers[HttpHeaders.Accept])
                assertEquals("application/dns-message", request.body.contentType?.toString())
                val query = request.body.toByteArray()
                respond((if (query[query.size - 3] == TYPE_AAAA) v6 else v4) ?: awaitCancellation(), status)
            }
        }
    }

    private suspend fun lookup(client: HttpClient) = dohLookup(client, URL, "a.example").map { it.hostAddress }

    @Test fun bothFamiliesAreAskedAndTheirAddressesTakeTurns() = runTest {
        assertEquals(listOf("2001:db8:0:0:0:0:0:1", "192.0.2.1", "192.0.2.2"), lookup(client(answer("2001:db8::1"), answer("192.0.2.1", "192.0.2.2"))))
    }

    @Test fun oneFamilyMayHaveNoAnswer() = runTest {
        assertEquals(listOf("192.0.2.1"), lookup(client(answer(), answer("192.0.2.1"))))
        assertEquals(listOf("192.0.2.1"), lookup(client(NXDOMAIN, answer("192.0.2.1"))))
        assertEquals(listOf("192.0.2.1"), lookup(client(null, answer("192.0.2.1"))))
    }

    @Test fun aNameWithNoAddressFails() = runTest {
        assertFailsWith<IOException> { lookup(client(NXDOMAIN, NXDOMAIN)) }
        assertFailsWith<IOException> { lookup(client(answer(), answer())) }
        assertFailsWith<IOException> { lookup(client(null, null)) }
    }

    @Test fun anErrorStatusOrAnAnswerThatIsNoDnsFails() = runTest {
        assertFailsWith<IOException> { lookup(client("<html>".encodeToByteArray(), "<html>".encodeToByteArray())) }
        assertFailsWith<IOException> { lookup(client(ByteArray(64 * 1024 + 1), ByteArray(64 * 1024 + 1))) }
        status = HttpStatusCode.Forbidden
        assertFailsWith<IOException> { lookup(client(answer("2001:db8::1"), answer("192.0.2.1"))) }
    }

    @Test fun anAnswerThatBrokeOffFails() = runTest {
        assertFailsWith<IOException> { lookup(client(answer("2001:db8::1"), answer("192.0.2.1")).config { breakBodiesOff() }) }
    }

    @Test fun aPresetIsReachedAtItsOwnAddresses() {
        assertEquals(DohProvider.QUAD9.bootstrap.size, NetworkSettings(doh = DohProvider.QUAD9).dohBootstrap("DNS.quad9.net").size)
        assertEquals(emptyList(), NetworkSettings(doh = DohProvider.CUSTOM, dohUrl = "https://dns.example/q").dohBootstrap("dns.example"))
    }

    // why: the resolver's client reaches the resolver alone, so a redirect or an old setting cannot lead it elsewhere
    @Test fun anotherHostIsNotTheResolver() {
        for (settings in listOf(NetworkSettings(doh = DohProvider.QUAD9), NetworkSettings(), NetworkSettings(doh = DohProvider.CUSTOM, dohUrl = "http://dns.example/q"))) {
            assertFailsWith<IOException> { settings.dohBootstrap("dns.example") }
        }
    }
}
