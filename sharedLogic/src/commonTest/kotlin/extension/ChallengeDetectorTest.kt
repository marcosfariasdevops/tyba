package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ChallengeDetectorTest {
    private val extensionId = "verify.ext"
    private val sensitiveUrl = "https://example.org/account?token=top-secret#frag"

    private fun response(
        status: Int,
        body: String,
        headers: Map<String, String> = emptyMap(),
        url: String = sensitiveUrl,
    ) = HttpResponse(url, status, headers, body)

    private fun detected(status: Int, body: String, headers: Map<String, String> = emptyMap()): ExtensionChallengeException = assertNotNull(ChallengeDetector.detect(extensionId, response(status, body, headers)))

    private fun assertSafeMessage(error: ExtensionChallengeException) {
        val message = error.message.orEmpty()
        assertFalse("https://" in message, message)
        assertFalse(sensitiveUrl in message, message)
        assertFalse("top-secret" in message, message)
        assertFalse("token=" in message, message)
    }

    @Test
    fun exceptionMessageNeverLeaksRawUrl() {
        for (kind in ChallengeKind.entries) {
            assertSafeMessage(ExtensionChallengeException(extensionId, sensitiveUrl, kind))
        }
    }

    @Test
    fun cfMitigatedChallengeHeaderIsCaseInsensitive() {
        for (headers in listOf(
            mapOf("cf-mitigated" to "challenge"),
            mapOf("CF-Mitigated" to "challenge"),
            mapOf("Cf-Mitigated" to "Challenge"),
        )) {
            val error = detected(403, "<html><body>Forbidden</body></html>", headers)
            assertEquals(ChallengeKind.VERIFY, error.kind)
            assertEquals(extensionId, error.extensionId)
            assertEquals(sensitiveUrl, error.url)
            assertSafeMessage(error)
        }
    }

    @Test
    fun cloudflareInterstitialMarkersVerifyOnlyFor403And503() {
        val interstitials = listOf(
            403 to "<html><head><title>Just a moment...</title></head><body>Enable JavaScript and cookies to continue</body></html>",
            403 to "<html><body><h1>Attention Required! | Cloudflare</h1></body></html>",
            503 to "<html><head><title>Checking your browser before accessing example.org</title></head></html>",
            503 to "<html><body><script>window._cf_chl_opt = {};</script><a href=\"/cdn-cgi/challenge-platform/h/b\">Cloudflare</a></body></html>",
            503 to "<html><body>cf-browser-verification</body></html>",
        )
        for ((status, body) in interstitials) {
            val error = detected(status, body)
            assertEquals(ChallengeKind.VERIFY, error.kind)
            assertEquals(extensionId, error.extensionId)
            assertEquals(sensitiveUrl, error.url)
            assertSafeMessage(error)
        }
    }

    @Test
    fun signInWallIsASignInChallenge() {
        val html = "<html><head><title>Sign in</title></head><body>" +
            "<form action=\"/login\"><input name=\"email\"><input type=\"password\" name=\"password\">" +
            "<button>Sign in to continue</button></form></body></html>"
        for (status in listOf(200, 401)) {
            val error = detected(status, html)
            assertEquals(ChallengeKind.SIGN_IN, error.kind)
            assertEquals(extensionId, error.extensionId)
            assertEquals(sensitiveUrl, error.url)
            assertSafeMessage(error)
        }
    }

    @Test
    fun plain403AndGeneric429AreNotChallenges() {
        assertNull(ChallengeDetector.detect(extensionId, response(403, "<html><body><h1>Forbidden</h1><p>Access denied.</p></body></html>")))
        assertNull(ChallengeDetector.detect(extensionId, response(429, """{"error":"Too many requests"}""", mapOf("retry-after" to "60"))))
    }

    @Test
    fun structuredJsonResponsesAreNotChallenges() {
        val body = """{"error":"unauthorized","message":"Sign in to continue","password":true}"""
        for (headers in listOf(
            mapOf("content-type" to "application/json"),
            mapOf("content-type" to "application/problem+json"),
            mapOf("content-type" to "application/json", "www-authenticate" to "Bearer realm=\"api\""),
        )) {
            assertNull(ChallengeDetector.detect(extensionId, response(401, body, headers)))
        }
    }

    @Test
    fun bearerChallengeOnStructuredJsonIsNotASignInWall() {
        val headers = mapOf(
            "content-type" to "application/json",
            "WWW-Authenticate" to "Bearer realm=\"api\", error=\"invalid_token\"",
        )
        assertNull(ChallengeDetector.detect(extensionId, response(401, """{"error":"invalid_token"}""", headers)))
    }

    @Test
    fun html401WithWwwAuthenticateIsStillASignInChallenge() {
        val error = detected(
            401,
            "<html><head><title>Sign in</title></head><body><form action=\"/login\"><input type=\"password\"></form></body></html>",
            mapOf("content-type" to "text/html; charset=utf-8", "WWW-Authenticate" to "Basic realm=\"example\""),
        )
        assertEquals(ChallengeKind.SIGN_IN, error.kind)
        assertSafeMessage(error)
    }

    @Test
    fun publicCatalogWithOptionalLoginIsNotASignInWall() {
        val html = """<title>Browse</title><nav><form action="/login"><input type="password"><button>Sign in</button></form></nav>
            <main><h1>Browse</h1><article>Public chapter</article></main>"""
        assertNull(ChallengeDetector.detect(extensionId, response(200, html)))
    }

    @Test
    fun benignContentIsNotAChallenge() {
        val benignHtml = "<html><head><title>Welcome</title></head><body>" +
            "<nav><a href=\"/login\">Sign in</a></nav><p>Verify your email to post a challenge to friends.</p></body></html>"
        assertNull(ChallengeDetector.detect(extensionId, response(200, benignHtml)))
        assertNull(ChallengeDetector.detect(extensionId, response(200, "<title>Just a moment...</title>")))
        assertNull(ChallengeDetector.detect(extensionId, response(403, "<h1>Please verify your account</h1>")))
        assertNull(ChallengeDetector.detect(extensionId, response(503, "Service Unavailable")))
    }
}
