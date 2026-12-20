package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class RuntimeChallengeTest {
    @Test
    fun httpGetPreservesTypedChallengeThroughQuickJs() = runTest { assertChallenge("") }

    @Test
    fun successfulFinallyCallKeepsOriginalChallenge() = runTest { assertChallenge("store.get('cleanup');") }

    @Test
    fun scriptHandlesJson401WithBearerChallenge() = runTest {
        val url = "https://example.org/api/items"
        val body = """{"error":"invalid_token","message":"Bearer token required"}"""
        val code = """
            globalThis.extension = {
              async search() {
                const res = await http.get("$url");
                return {
                  items: [{
                    id: String(res.status),
                    type: "video",
                    title: res.body,
                    url: res.url,
                  }],
                };
              },
            };
        """.trimIndent()
        val fetcher = HttpFetcher {
            HttpResponse(
                url = url,
                status = 401,
                headers = mapOf(
                    "content-type" to "application/json",
                    "WWW-Authenticate" to "Bearer realm=\"api\"",
                ),
                body = body,
            )
        }
        ExtensionRuntime.load(VerifiedExtension(manifest(), code), fetcher, MemoryStore()).use { runtime ->
            val item = runtime.search("q").items.single()
            assertEquals("401", item.id)
            assertEquals(body, item.title)
            assertEquals(url, item.url)
        }
    }

    private suspend fun assertChallenge(cleanup: String) {
        val url = "https://example.org/api/items?token=top-secret"
        val code = """
            globalThis.extension = {
              async search() {
                try { await http.get("$url"); } finally { $cleanup }
                return { items: [] };
              },
            };
        """.trimIndent()
        val fetcher = HttpFetcher {
            HttpResponse(
                url = url,
                status = 403,
                headers = mapOf("cf-mitigated" to "challenge"),
                body = "<html><head><title>Just a moment...</title></head></html>",
            )
        }
        ExtensionRuntime.load(VerifiedExtension(manifest(), code), fetcher, MemoryStore()).use { runtime ->
            val error = assertFailsWith<ExtensionChallengeException> { runtime.search("q") }
            assertEquals("test.ext", error.extensionId)
            assertEquals(url, error.url)
            assertEquals(ChallengeKind.VERIFY, error.kind)
            assertFalse("top-secret" in error.message.orEmpty())
        }
    }
}
