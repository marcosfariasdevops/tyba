package io.gitlab.marcosfariasdev.tyba.harness

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.VerifiedExtension
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SessionRecordTest {
    private fun extension(code: String) = VerifiedExtension(
        Manifest("test.session", "Session", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.SEARCH, Capability.WEBVIEW), audience = Audience.GENERAL),
        code,
    )

    @Test fun cookiesGivenOnTheCommandLineAreSentAndNeverSaved() = runTest {
        val ext = extension(
            """globalThis.extension = { async search(q) {
                 await http.get("https://example.org/a");
                 const r = await http.get("https://example.org/b");
                 return { items: [{ id: r.body, type: "video", title: q, url: "https://example.org/v" }] };
               } };""",
        )
        val sent = mutableListOf<String?>()
        val live = HttpFetcher { req ->
            sent += req.headers["Cookie"]
            val rotated = if (req.url.endsWith("/a")) listOf("sid=rotated-value-2; Path=/") else emptyList()
            HttpResponse(req.url, 200, emptyMap(), "ok", rotated)
        }
        val rec = record(ext, "search", listOf("cats"), live, cookies = listOf(WebViewCookie("sid", "secret-value-1", "example.org")), userAgent = "Browser/1.0")
        assertEquals(listOf<String?>("sid=secret-value-1", "sid=rotated-value-2"), sent)
        val saved = json.encodeToString(rec)
        assertFalse("secret-value-1" in saved, saved)
        assertFalse("rotated-value-2" in saved, saved)
        assertTrue("Browser/1.0" in saved)
        replay(ext, json.decodeFromString<Recording>(saved))
    }

    @Test fun resolveUrlRecordsAndReplays() = runTest {
        val ext = extension("""globalThis.extension = { async resolveUrl(url) { return { kind: "item", id: url.split("/").pop() }; } };""")
        val rec = record(ext, "resolveUrl", listOf("https://example.org/w/42"), HttpFetcher { error("unused") })
        assertTrue("\"42\"" in json.encodeToString(rec.output))
        replay(ext, rec)
    }

    @Test fun cookiesAreReadFromTheCommandLine() {
        val parsed = cookiesOf(listOf("--cookies=example.org:sid=a=b; theme=dark", "--cookies=cdn.example.org:@env:JAR", "--grant=x"), env = { if (it == "JAR") "t=1" else null })
        assertEquals(listOf("sid" to "a=b", "theme" to "dark", "t" to "1"), parsed.map { it.name to it.value })
        assertEquals(listOf("example.org", "example.org", "cdn.example.org"), parsed.map { it.domain })
        assertFailsWith<IllegalArgumentException> { cookiesOf(listOf("--cookies=example.org:@env:NOPE"), env = { null }) }
        assertFailsWith<IllegalArgumentException> { cookiesOf(listOf("--cookies=sid=1"), env = { null }) }
    }
}
