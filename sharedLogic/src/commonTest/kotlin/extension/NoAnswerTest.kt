package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelDownException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramRefusal
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WRAPS = """globalThis.extension = { async search(q) {
    if (q === "mirror") { try { await http.get("https://example.org/dead"); } catch (e) { await http.get("https://example.org/alive"); } throw new Error("nothing found"); }
    try { await http.get("https://example.org/dead"); } catch (e) { throw new Error("could not load the page"); } } };"""

class NoAnswerTest {
    private val timeout = HttpRequestTimeoutException("https://example.org/dead", 10_000)

    @Test fun onlyAWaitInVainIsNoAnswer() {
        assertTrue(timeout.isNoAnswer())
        assertTrue(IllegalStateException("wrapped", timeout).isNoAnswer())
        assertTrue(TunnelDownException("The WireGuard tunnel is not up").isNoAnswer())
        assertTrue(TelegramException(TelegramRefusal.NoAnswer).isNoAnswer())
        assertFalse(IOException("Connection refused").isNoAnswer())
        assertFalse(IllegalArgumentException("HTTP 503 from https://example.org").isNoAnswer())
        assertFalse(ExtensionRejected("rate limited by example.org; try again in 1 min").isNoAnswer())
    }

    @Test fun aTimeoutInsideAScriptIsNoAnswerWhateverTheScriptSays() = runTest {
        val fetcher = HttpFetcher { if (it.url.endsWith("dead")) throw timeout else HttpResponse(it.url, 200, emptyMap(), "") }
        ExtensionRuntime.load(VerifiedExtension(manifest(), WRAPS), fetcher, MemoryStore()).use { rt ->
            val wrapped = assertFails { rt.search("x") }
            assertTrue("could not load the page" in wrapped.message.orEmpty(), wrapped.message)
            assertTrue(wrapped.isNoAnswer())
            assertFalse(assertFails { rt.search("mirror") }.isNoAnswer(), "another address answered")
        }
    }

    @Test fun aCallThatRunsOutOfTimeIsNoAnswer() = runTest {
        val bundle = "globalThis.extension = { async search() { await http.get(\"https://example.org/hang\"); } };"
        ExtensionRuntime.load(VerifiedExtension(manifest(), bundle), HttpFetcher { awaitCancellation() }, MemoryStore(), callTimeoutMillis = 200).use { rt ->
            val e = assertFails { rt.search("x") }
            assertEquals("test.ext.search timed out", e.message)
            assertTrue(e.isNoAnswer())
        }
    }
}
