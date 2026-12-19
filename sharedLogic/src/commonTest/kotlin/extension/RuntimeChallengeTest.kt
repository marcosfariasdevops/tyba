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
