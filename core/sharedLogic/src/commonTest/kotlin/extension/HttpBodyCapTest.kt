package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.gitlab.marcosfariasdev.tyba.testing.breakBodiesOff
import io.gitlab.marcosfariasdev.tyba.testing.brokenBodyEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalEncodingApi::class)
class HttpBodyCapTest {
    private val cap = MAX_EXTENSION_BODY_BYTES.toInt()

    private fun fetcher(size: Int, withLength: Boolean) = KtorFetcher(
        HttpClient(
            MockEngine {
                val headers = if (withLength) headersOf(HttpHeaders.ContentLength, size.toString()) else headersOf()
                respond(ByteArray(size) { 'a'.code.toByte() }, HttpStatusCode.OK, headers)
            },
        ),
    )

    @Test fun textAtTheCapPassesWithAndWithoutLength() = runTest {
        for (withLength in listOf(true, false)) {
            val res = fetcher(cap, withLength).fetchWithoutRedirects(HttpRequest("https://a.example/"))
            assertEquals(cap, res.body.length)
        }
    }

    @Test fun binaryAtTheCapPassesWithAndWithoutLength() = runTest {
        for (withLength in listOf(true, false)) {
            val res = fetcher(cap, withLength).fetchWithoutRedirects(HttpRequest("https://a.example/", binary = true))
            assertEquals(cap, Base64.decode(res.body).size)
        }
    }

    @Test fun aBodyThatBrokeOffIsNoAnswer() = runTest {
        val http = HttpClient(MockEngine { respond("[1, 2") }) { breakBodiesOff() }
        assertFailsWith<IOException> { KtorFetcher(http).fetchWithoutRedirects(HttpRequest("https://a.example/")) }
        assertFailsWith<IOException> { HttpClient(brokenBodyEngine()).getCapped("https://a.example/", max = 100) }
    }

    @Test fun oneByteOverTheCapIsRefused() = runTest {
        for (withLength in listOf(true, false)) {
            for (binary in listOf(true, false)) {
                val e = assertFailsWith<ExtensionRejected> { fetcher(cap + 1, withLength).fetchWithoutRedirects(HttpRequest("https://a.example/x", binary = binary)) }
                assertTrue("a.example" in e.message.orEmpty() && "20 MB" in e.message.orEmpty())
            }
        }
    }
}
