package io.gitlab.marcosfariasdev.tyba.player

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The redirects Media3's requests of an extension session take. */
class WebViewSessionRedirectTest {
    private val asked = mutableListOf<Request>()

    private fun follow(vararg hops: String): Response {
        val client = OkHttpClient.Builder()
            .addInterceptor(WebViewSessionRedirectInterceptor(mapOf("Referer" to "r")) { url, _ -> mapOf("Cookie" to url) })
            // why: answers in place of the network
            .addInterceptor { chain ->
                asked += chain.request()
                val next = hops.getOrNull(asked.size)
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("").body("".toResponseBody())
                    .apply { if (next == null) code(200) else code(302).header("Location", next) }
                    .build()
            }
            .build()
        return client.newCall(Request.Builder().url(hops.first()).build()).execute()
    }

    private fun addresses() = asked.map { it.url.toString() }

    @Test fun aRedirectFromHttpsToHttpIsRefusedBeforeItIsAsked() {
        assertFailsWith<IOException> { follow("https://a.example/1", "http://a.example/2") }
        assertEquals(listOf("https://a.example/1"), addresses())
    }

    @Test fun otherRedirectsAreFollowedWithTheHeadersOfEachAddress() {
        val hops = listOf("http://a.example/1", "http://b.example/2", "https://b.example/3")
        assertEquals(200, follow(*hops.toTypedArray()).code)
        assertEquals(hops, addresses())
        assertEquals(hops, asked.map { it.header("Cookie") })
    }
}
