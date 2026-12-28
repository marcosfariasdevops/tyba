package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val BUNDLE = """globalThis.extension = { async streams(id) {
  const ask = (path) => http.get("https://example.org/" + path, { timeoutMillis: 200 }).then((r) => r.body, () => null);
  const got = await Promise.all(["hung", "moved", "good"].map(ask));
  return { streams: got.filter((b) => b !== null).map((b) => ({ url: "https://example.org/" + b, kind: "progressive" })) }; } };"""

/** API 2.5.0: `http.fetch` and `http.get` take `timeoutMillis`. */
class ApiV41Test {
    private val fetcher = KtorFetcher(
        HttpClient(
            MockEngine { request ->
                when (request.url.encodedPath) {
                    "/good" -> respond("v.mp4")
                    "/moved" -> respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "/hung"))
                    else -> awaitCancellation()
                }
            },
        ) {
            followRedirects = false
            expectSuccess = false
        },
    )

    @Test fun aRequestWithATimeoutFailsAloneAndTheCallGoesOn() = runTest {
        val manifest = manifest().copy(capabilities = setOf(Capability.STREAMS))
        ExtensionRuntime.load(VerifiedExtension(manifest, BUNDLE), fetcher, MemoryStore(), callTimeoutMillis = 10_000).use { runtime ->
            assertEquals(listOf("https://example.org/v.mp4"), runtime.streams("x").streams.map { it.url })
        }
    }
}
