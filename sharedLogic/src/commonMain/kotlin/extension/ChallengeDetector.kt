package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import com.fleeksoft.ksoup.Ksoup

/** What the source asks the user to do before the same request can succeed. */
public enum class ChallengeKind { VERIFY, SIGN_IN }

private fun challengeMessage(extensionId: String, kind: ChallengeKind): String = when (kind) {
    ChallengeKind.VERIFY -> "$extensionId requires browser verification"
    ChallengeKind.SIGN_IN -> "$extensionId requires sign-in"
}

/**
 * A source answered with a web challenge or sign-in wall instead of its content. [url] is the allowlisted final URL to open in the
 * extension's interactive browser; the message never contains it or its query/user credentials, so it is safe to log or show.
 */
public class ExtensionChallengeException(public val extensionId: String, public val url: String, public val kind: ChallengeKind) : ExtensionRejected(challengeMessage(extensionId, kind))

/** Recognizes strong, bounded web challenge and sign-in responses; generic errors, HTML and binary bodies pass through. */
public object ChallengeDetector {
    // why: bounded so a huge normal page is not scanned for markers, and short so a marker has to appear near the start of the response
    private const val MAX_SCAN_CHARS = 512 * 1024

    private val CF_STATUSES = setOf(403, 503)
    private val CF_MITIGATED_CHALLENGE = Regex("""(?:^|[^a-z])challenge(?:[^a-z]|$)""")

    private val CF_MARKERS = listOf(
        "just a moment...",
        "attention required! | cloudflare",
        "checking your browser before accessing",
        "enable javascript and cookies to continue",
        "cf-browser-verification",
        "cf_chl_",
        "cdn-cgi/challenge-platform",
    )

    private val LOGIN_TEXT = Regex("""\b(?:sign[\s-]?in(?:to)?|log[\s-]?in(?:to)?|login|authentication required)\b""", RegexOption.IGNORE_CASE)

    private val REQUIRED_LOGIN_TEXT = Regex(
        listOf(
            """\b(?:sign[\s-]?in|log[\s-]?in|login)\s+(?:(?:is|are)\s+)?required\b""",
            """\b(?:sign[\s-]?in|log[\s-]?in|login)\s+(?:is\s+)?needed\b""",
            """\b(?:sign[\s-]?in|log[\s-]?in|login)\s+to\s+(?:continue|view|access|read|browse|proceed|see)\b""",
            """\b(?:please|must|you\s+must|you\s+need\s+to)\s+(?:sign[\s-]?in|log[\s-]?in)\b""",
            """\b(?:requires?|needs?)\s+(?:a\s+)?(?:sign[\s-]?in|log[\s-]?in|login)\b""",
            """\bauthentication\s+required\b""",
        ).joinToString("|"),
        RegexOption.IGNORE_CASE,
    )

    private fun HttpResponse.header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    private fun HttpResponse.contentType(): String? = header("content-type")?.substringBefore(';')?.trim()?.lowercase()

    private fun HttpResponse.isBinary(html: String, contentType: String?): Boolean {
        if (!contentType.isNullOrEmpty()) {
            val textual = contentType.startsWith("text/") ||
                contentType == "application/xhtml+xml" ||
                contentType == "application/xml" ||
                contentType == "application/json" ||
                contentType == "application/problem+json" ||
                contentType.endsWith("+xml") ||
                contentType.endsWith("+json")
            if (!textual) return true
        }
        return html.any { ch -> ch == '\u0000' || (ch < ' ' && ch != '\n' && ch != '\r' && ch != '\t') }
    }

    private fun isHtml(html: String, contentType: String?): Boolean = when (contentType) {
        null, "" -> html.trimStart().removePrefix("\uFEFF").startsWith("<")
        "text/html", "application/xhtml+xml" -> true
        else -> false
    }

    private fun hasCfMitigatedChallenge(response: HttpResponse): Boolean {
        val value = response.header("cf-mitigated")?.lowercase() ?: return false
        return CF_MITIGATED_CHALLENGE.containsMatchIn(value)
    }

    private fun looksLikeCloudflareInterstitial(html: String): Boolean = CF_MARKERS.any { html.contains(it, ignoreCase = true) }

    private fun looksLikeSignInWall(status: Int, html: String): Boolean {
        if (status != 200 && status != 401 && status != 403) return false
        if (!html.contains("password", ignoreCase = true)) return false
        val document = Ksoup.parse(html)
        val password = document.select("input").any { it.attr("type").equals("password", ignoreCase = true) }
        if (!password) return false
        if (status == 401) return true
        if (LOGIN_TEXT.containsMatchIn(document.title())) return true
        if (document.select("h1").firstOrNull()?.text()?.let(LOGIN_TEXT::containsMatchIn) == true) return true
        return REQUIRED_LOGIN_TEXT.containsMatchIn(document.text())
    }

    // why: a WebView gives no status, and Cloudflare puts a script of its own on ordinary pages too, so only what its check page alone holds counts
    private val CHECK_PAGE_MARKERS = listOf("_cf_chl_opt", "cf-browser-verification")

    /** Detects a browser check in the [html] a WebView ended on, or null. */
    public fun detectPage(extensionId: String, url: String, html: String): ExtensionChallengeException? {
        val start = html.take(MAX_SCAN_CHARS)
        if (CHECK_PAGE_MARKERS.none { start.contains(it) }) return null
        return ExtensionChallengeException(extensionId, url, ChallengeKind.VERIFY)
    }

    /** Detects a challenge in [response] for [extensionId], or null when the response is ordinary content or a generic HTTP failure. */
    public fun detect(extensionId: String, response: HttpResponse): ExtensionChallengeException? {
        val cfHeader = hasCfMitigatedChallenge(response)
        val status = response.status
        if (!cfHeader && status !in CF_STATUSES && status != 200 && status != 401 && status != 403) return null
        val html = response.body.take(MAX_SCAN_CHARS)
        val contentType = response.contentType()
        if (response.isBinary(html, contentType)) return null
        if (cfHeader) return ExtensionChallengeException(extensionId, response.url, ChallengeKind.VERIFY)
        if (!isHtml(html, contentType)) return null
        if (status in CF_STATUSES && looksLikeCloudflareInterstitial(html)) {
            return ExtensionChallengeException(extensionId, response.url, ChallengeKind.VERIFY)
        }
        if (looksLikeSignInWall(status, html)) {
            return ExtensionChallengeException(extensionId, response.url, ChallengeKind.SIGN_IN)
        }
        return null
    }
}
