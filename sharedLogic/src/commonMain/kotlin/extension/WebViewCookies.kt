package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.isIpLiteral
import io.ktor.http.Url
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

internal data class ParsedSetCookie(
    val cookie: WebViewCookie,
    val delete: Boolean,
)

private val WEEKDAYS = setOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

private val COOKIE_EXPIRES_DASH = DateTimeFormatterBuilder()
    .parseCaseInsensitive()
    .appendPattern("EEE, dd-MMM-yyyy HH:mm:ss zzz")
    .toFormatter(Locale.US)

private val COOKIE_EXPIRES_TWO_DIGIT = DateTimeFormatterBuilder()
    .parseCaseInsensitive()
    .appendPattern("EEE, dd-MMM-yy HH:mm:ss zzz")
    .toFormatter(Locale.US)

/**
 * Splits a comma-joined `Set-Cookie` header string into individual cookie headers without breaking
 * `Expires=Thu, 10 Dec 2026 ...` dates.
 */
public fun splitSetCookieHeaders(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    val result = mutableListOf<String>()
    var start = 0
    var i = 0
    while (i < raw.length) {
        if (raw[i] == ',') {
            val before = raw.substring(start, i)
            val tailWord = before.trimEnd().takeLast(3).lowercase()
            val insideExpires = tailWord in WEEKDAYS && before.lowercase().contains("expires=") && !before.substringAfterLast("expires=", "").contains(';')
            val after = raw.substring(i + 1).trimStart()
            val firstSegment = after.substringBefore(';')
            val looksLikeCookieStart = '=' in firstSegment && !firstSegment.substringBefore('=').trim().contains(' ')
            if (!insideExpires && looksLikeCookieStart) {
                val part = raw.substring(start, i).trim()
                if (part.isNotEmpty()) result += part
                start = i + 1
            }
        }
        i++
    }
    val tail = raw.substring(start).trim()
    if (tail.isNotEmpty()) result += tail
    return result
}

/** Parses one `Set-Cookie` header relative to [requestUrl] at [nowMillis]; returns null when invalid or domain-mismatched. */
internal fun parseSetCookie(header: String, requestUrl: Url, nowMillis: Long): ParsedSetCookie? {
    val parts = header.split(';')
    val pair = parts.firstOrNull()?.trim() ?: return null
    val eq = pair.indexOf('=')
    if (eq <= 0) return null
    val name = pair.substring(0, eq).trim()
    if (name.isEmpty()) return null
    val value = pair.substring(eq + 1).trim()
    val requestHost = requestUrl.host.lowercase().removeSurrounding("[", "]").trimEnd('.')
    if (requestHost.isEmpty()) return null

    var domainAttr: String? = null
    var pathAttr: String? = null
    var maxAgeSeconds: Long? = null
    var expiresAt: Long? = null
    var secure = false
    var httpOnly = false

    for (attr in parts.drop(1)) {
        val trimmed = attr.trim()
        if (trimmed.isEmpty()) continue
        val sep = trimmed.indexOf('=')
        val attrName = (if (sep >= 0) trimmed.substring(0, sep) else trimmed).trim().lowercase()
        val attrVal = if (sep >= 0) trimmed.substring(sep + 1).trim() else ""
        when (attrName) {
            "domain" -> domainAttr = attrVal.lowercase().trimStart('.').trimEnd('.').removeSurrounding("[", "]")
            "path" -> if (attrVal.startsWith("/")) pathAttr = attrVal
            "max-age" -> maxAgeSeconds = attrVal.toLongOrNull()
            "expires" -> expiresAt = parseCookieDate(attrVal)
            "secure" -> secure = true
            "httponly" -> httpOnly = true
        }
    }

    val domain = if (domainAttr.isNullOrEmpty()) {
        requestHost
    } else {
        if (!cookieDomainMatchesHost(requestHost, domainAttr)) return null
        domainAttr
    }
    val path = pathAttr ?: defaultCookiePath(requestUrl.encodedPath)
    val resolvedExpiry = when {
        maxAgeSeconds != null -> if (maxAgeSeconds <= 0L) 0L else nowMillis.saturatingPlusMillis(maxAgeSeconds)
        else -> expiresAt
    }
    val delete = resolvedExpiry != null && resolvedExpiry <= nowMillis
    return ParsedSetCookie(
        cookie = WebViewCookie(
            name = name,
            value = if (delete) "" else value,
            domain = domain,
            path = path,
            expiresAtMillis = resolvedExpiry,
            secure = secure,
            httpOnly = httpOnly,
        ),
        delete = delete,
    )
}

private fun Long.saturatingPlusMillis(seconds: Long): Long {
    if (seconds <= 0L) {
        val minSeconds = (Long.MIN_VALUE - this) / 1000L
        return if (seconds <= minSeconds) Long.MIN_VALUE else this + seconds * 1000L
    }
    val maxSeconds = (Long.MAX_VALUE - this) / 1000L
    return if (seconds >= maxSeconds) Long.MAX_VALUE else this + seconds * 1000L
}

private fun cookieDomainMatchesHost(requestHost: String, domain: String): Boolean {
    if (requestHost == domain) return true
    if (isIpLiteral(requestHost) || isIpLiteral(domain)) return false
    // why: reject single-label supercookies like `Domain=com`
    if ('.' !in domain) return false
    return requestHost.endsWith(".$domain")
}

private fun defaultCookiePath(encodedPath: String): String {
    if (!encodedPath.startsWith("/")) return "/"
    val slash = encodedPath.lastIndexOf('/')
    return if (slash <= 0) "/" else encodedPath.substring(0, slash)
}

private fun parseCookieDate(raw: String): Long? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    val formatters = listOf(DateTimeFormatter.RFC_1123_DATE_TIME, COOKIE_EXPIRES_DASH, COOKIE_EXPIRES_TWO_DIGIT)
    for (fmt in formatters) {
        val parsed = runCatching { ZonedDateTime.parse(text, fmt).toInstant().toEpochMilli() }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}

/** True when [cookie] is active at [nowMillis] and applies to [url] per RFC 6265 domain, path, and `Secure` rules. */
public fun cookieMatchesUrl(cookie: WebViewCookie, url: Url, nowMillis: Long): Boolean {
    if (cookie.name.isBlank()) return false
    val exp = cookie.expiresAtMillis
    if (exp != null && exp <= nowMillis) return false
    if (cookie.secure && url.protocol.name != "https") return false
    val reqHost = url.host.lowercase().removeSurrounding("[", "]").trimEnd('.')
    val cookieDom = cookie.domain.trim().lowercase().trimStart('.').trimEnd('.')
    if (reqHost.isEmpty() || cookieDom.isEmpty()) return false
    val domainMatch = reqHost == cookieDom || (!isIpLiteral(reqHost) && '.' in cookieDom && reqHost.endsWith(".$cookieDom"))
    if (!domainMatch) return false
    val reqPath = url.encodedPath.ifEmpty { "/" }
    val cookiePath = cookie.path.ifEmpty { "/" }
    return reqPath == cookiePath || (cookiePath.endsWith("/") && reqPath.startsWith(cookiePath)) || reqPath.startsWith("$cookiePath/")
}

/** Builds a merged `Cookie` header combining [existing] with [jarCookies] (skipping names already set by the caller). */
public fun mergeCookieHeader(existing: String?, jarCookies: List<WebViewCookie>): String? {
    val existingPairs = existing.orEmpty()
        .split(';')
        .mapNotNull { it.trim().takeIf(String::isNotEmpty) }
    val existingNames = existingPairs.mapTo(HashSet()) { it.substringBefore('=').trim() }
    val added = jarCookies.filter { it.name !in existingNames }.map { "${it.name}=${it.value}" }
    val combined = existingPairs + added
    return combined.takeIf { it.isNotEmpty() }?.joinToString("; ")
}

internal fun mergeCookies(existing: List<WebViewCookie>, updates: List<ParsedSetCookie>, nowMillis: Long): List<WebViewCookie> {
    val map = LinkedHashMap<Triple<String, String, String>, WebViewCookie>()
    for (c in existing) {
        val exp = c.expiresAtMillis
        if (exp != null && exp <= nowMillis) continue
        map[cookieKey(c)] = c
    }
    for (u in updates) {
        val key = cookieKey(u.cookie)
        map.remove(key)
        val exp = u.cookie.expiresAtMillis
        if (!u.delete && (exp == null || exp > nowMillis)) {
            map[key] = u.cookie
        }
    }
    return map.values.toList()
}

private fun cookieKey(c: WebViewCookie): Triple<String, String, String> = Triple(c.name, c.domain.trim().lowercase().trimStart('.'), c.path.ifEmpty { "/" })

/** Formats [cookie] as a `Set-Cookie` header suitable for seeding a native cookie manager. */
public fun formatSetCookie(cookie: WebViewCookie): String = buildString {
    append(cookie.name).append('=').append(cookie.value)
    append("; Domain=").append(cookie.domain.trim().trimStart('.'))
    append("; Path=").append(cookie.path.ifEmpty { "/" })
    if (cookie.secure) append("; Secure")
    if (cookie.httpOnly) append("; HttpOnly")
}

/**
 * Wraps [inner] inside [AllowlistedHttp] so `http.fetch` automatically shares cookies and `User-Agent`
 * with an extension's isolated [WebViewSessionStore].
 */
internal class CookieJarHttp(
    private val policy: WebViewPolicy,
    private val session: WebViewSessionStore,
    private val inner: HttpFetcher,
    private val clock: () -> Long = System::currentTimeMillis,
) : HttpFetcher {
    override suspend fun fetchWithoutRedirects(request: HttpRequest): HttpResponse {
        val url = runCatching { Url(request.url) }.getOrNull()
        val now = clock()
        val snap = session.snapshot()
        val headers = request.headers.toMutableMap()
        if (url != null) {
            val matching = snap.cookies.filter { policy.isCookieAllowed(it) && cookieMatchesUrl(it, url, now) }
            val cookieKey = headers.keys.firstOrNull { it.equals("cookie", ignoreCase = true) }
            val merged = mergeCookieHeader(cookieKey?.let(headers::get), matching)
            if (merged != null) {
                if (cookieKey != null) headers[cookieKey] = merged else headers["Cookie"] = merged
            }
        }
        val ua = snap.userAgent
        if (!ua.isNullOrBlank() && headers.keys.none { it.equals("user-agent", ignoreCase = true) }) {
            headers["User-Agent"] = ua
        }
        val response = inner.fetchWithoutRedirects(request.copy(headers = headers))
        if (url != null) {
            val rawSetCookies = response.setCookies.ifEmpty {
                response.headers.entries
                    .firstOrNull { it.key.equals("set-cookie", ignoreCase = true) }
                    ?.value
                    ?.let(::splitSetCookieHeaders)
                    .orEmpty()
            }
            if (rawSetCookies.isNotEmpty()) {
                session.applySetCookies(url, rawSetCookies, policy, clock())
            }
        }
        return response
    }
}
