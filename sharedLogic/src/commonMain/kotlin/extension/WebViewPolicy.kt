package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.ktor.http.Url
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private const val MAX_INTERCEPT_REGEX_LEN = 256
private const val INTERCEPT_REGEX_BUDGET_NANOS = 50_000_000L
private const val STORAGE_HASH_HEX_CHARS = 12

/**
 * Domain allowlist and interception policy enforced around every extension WebView session (ADR 0003).
 * Matches [domains] via [hostAllowed] and [exactHosts] strictly by exact lowercase host.
 */
public data class WebViewPolicy(
    val extensionId: String,
    val domains: List<String>,
    val exactHosts: List<String> = emptyList(),
) {
    /** True when [host] is permitted by [domains] or [exactHosts]. */
    public fun isHostAllowed(host: String): Boolean {
        val bare = host.trim().lowercase().removeSurrounding("[", "]").trimEnd('.')
        if (bare.isEmpty()) return false
        return hostAllowed(bare, domains) || bare in exactHosts
    }

    /** True only when [rawUrl] is an `http` or `https` URL without userInfo whose host is allowed. */
    public fun isUrlAllowed(rawUrl: String): Boolean {
        val url = parseAllowedUrlOrNull(rawUrl) ?: return false
        return isHostAllowed(url.host)
    }

    /** Parses [rawUrl], validates it against the allowlist, and returns its canonical string form; throws [ExtensionRejected] otherwise. */
    public fun canonicalAllowedUrl(rawUrl: String): String {
        val url = parseAllowedUrlOrNull(rawUrl) ?: throw ExtensionRejected("webview url not allowed: $rawUrl")
        if (!isHostAllowed(url.host)) throw ExtensionRejected("webview host not in manifest domains: ${url.host}")
        return url.toString()
    }

    /** True for `about:blank` (initial empty document before navigation). */
    public fun isBlankUrl(rawUrl: String): Boolean = rawUrl.equals("about:blank", ignoreCase = true)

    /** True when [cookie] has a non-blank name and a domain allowed by this policy. */
    public fun isCookieAllowed(cookie: WebViewCookie): Boolean {
        if (cookie.name.isBlank()) return false
        val domain = cookie.domain.trim().trimStart('.')
        return isHostAllowed(domain)
    }

    /** True when [url] is allowed and matches any pattern in [patterns]. */
    public fun matchesIntercept(url: String, patterns: List<String>): Boolean {
        if (patterns.isEmpty() || !isUrlAllowed(url)) return false
        return patterns.any { raw -> matchesPattern(url, raw) }
    }

    private fun parseAllowedUrlOrNull(rawUrl: String): Url? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val url = runCatching { Url(trimmed) }.getOrNull() ?: return null
        if (url.protocol.name != "http" && url.protocol.name != "https") return null
        if (url.host.isBlank()) return null
        // why: userInfo in URLs (`https://allowed.com@evil.com`) is a classic parser confusion vector
        if (url.user != null || url.password != null) return null
        return url
    }

    private fun matchesPattern(url: String, raw: String): Boolean {
        val pattern = raw.trim()
        if (pattern.isEmpty()) return false
        val regexBody = when {
            pattern.startsWith("/") && pattern.endsWith("/i") && pattern.length > 3 -> pattern.substring(1, pattern.length - 2) to true
            pattern.startsWith("/") && pattern.endsWith("/") && pattern.length > 2 -> pattern.substring(1, pattern.length - 1) to false
            else -> null
        }
        if (regexBody != null && regexBody.first.length <= MAX_INTERCEPT_REGEX_LEN) {
            val options = if (regexBody.second) setOf(RegexOption.IGNORE_CASE) else emptySet()
            val compiled = runCatching { Regex(regexBody.first, options) }.getOrNull()
            // why: an extension pattern can backtrack catastrophically; a match past the time budget counts as no match
            if (compiled != null) {
                return try {
                    compiled.containsMatchIn(DeadlineChars(url, TimeSource.Monotonic.markNow() + INTERCEPT_REGEX_BUDGET_NANOS.nanoseconds))
                } catch (_: RegexBudgetExceeded) {
                    false
                }
            }
        }
        return url.contains(pattern, ignoreCase = true)
    }
}

/** Builds the policy ExtensionRepository and ExtensionRuntime enforce: manifest domains, usable user grants and server hosts (ADR 0003). */
internal fun webViewPolicyFor(manifest: Manifest, grantedDomains: List<String>, settings: Map<String, String>): WebViewPolicy {
    val grants = usableGrants(manifest, grantedDomains)
    val picked = normalizedSettings(manifest, settings)
    val server = serverGrants(manifest, picked)
    return WebViewPolicy(manifest.id, manifest.domains + grants + server.domains, server.exact)
}

/** Deterministic filesystem-safe directory name for [extensionId], preventing path traversal or collisions. */
public fun sanitizedExtensionStorageName(extensionId: String): String {
    val safe = extensionId.lowercase().replace(Regex("[^a-z0-9_-]"), "_").trim('_').ifEmpty { "ext" }.take(48)
    val hash = sha256(extensionId.encodeToByteArray()).toHexString().take(STORAGE_HASH_HEX_CHARS)
    return "$safe-$hash"
}

private class RegexBudgetExceeded : RuntimeException()

/**
 * A [CharSequence] that throws once [deadline] passes, so a regex scanning it stops instead of running on.
 * why: a clock read per character is fine for URL-length input and needs no thread to interrupt the match.
 */
private class DeadlineChars(private val chars: CharSequence, private val deadline: TimeMark) : CharSequence {
    override val length: Int get() = chars.length

    override fun get(index: Int): Char {
        if (deadline.hasPassedNow()) throw RegexBudgetExceeded()
        return chars[index]
    }

    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = DeadlineChars(chars.subSequence(startIndex, endIndex), deadline)

    override fun toString(): String = chars.toString()
}
