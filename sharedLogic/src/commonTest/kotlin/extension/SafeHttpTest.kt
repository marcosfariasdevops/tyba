package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Which redirects [followRedirects] takes. */
class SafeHttpTest {
    private val asked = mutableListOf<String>()

    private suspend fun follow(vararg hops: String): String {
        val http = HttpClient(
            MockEngine { req ->
                asked += req.url.toString()
                val next = hops.getOrNull(asked.size)
                if (next == null) respond("ok") else respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, next))
            },
        )
        return http.followRedirects(hops.first(), headersFor = { mapOf("Cookie" to "sid=1") }) { it.bodyAsText() }
    }

    @Test fun aRedirectFromHttpsToHttpIsRefusedBeforeItIsAsked() = runTest {
        assertFailsWith<IOException> { follow("https://a.example/1", "https://b.example/2", "http://b.example/3") }
        assertEquals(listOf("https://a.example/1", "https://b.example/2"), asked)
    }

    @Test fun aRedirectThatStaysOnHttpOrGoesToHttpsIsFollowed() = runTest {
        assertEquals("ok", follow("http://a.example/1", "http://b.example/2", "https://b.example/3"))
        assertEquals(3, asked.size)
    }
}
