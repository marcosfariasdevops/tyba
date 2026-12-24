package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.ktor.http.Url

/** The extension id that owns [source] (`extensionId` or `extensionId#sourceId`), or null for blank, on-device, torrent, RSS and built-in sources. */
public fun extensionIdOfSource(source: String?): String? {
    val raw = source?.trim().orEmpty()
    if (raw.isEmpty() || raw == LOCAL_SOURCE || raw == TORRENT_SOURCE || raw == RSS_SOURCE || isBuiltInSource(raw)) return null
    return parseSourceKey(raw).first.takeIf { it.isNotBlank() }
}

/**
 * An installed extension's allowlisted WebView session snapshot and policy, able to resolve missing `Cookie` and `User-Agent` headers for a URL
 * without opening a QuickJS runtime. A redirect-aware transport re-runs [headersFor] for every hop so policy and cookie matching stay per-URL.
 */
public class WebViewSessionRequest internal constructor(
    public val extensionId: String,
    private val policy: WebViewPolicy,
    private val cookies: List<WebViewCookie>,
    private val userAgent: String?,
    private val nowMillis: Long,
) {
    /** Missing allowlisted `Cookie`/`User-Agent` for [url]; empty for a disallowed URL or when nothing applies. */
    public fun headersFor(url: String, existingHeaders: Collection<String> = emptyList()): Map<String, String> = headersFor(listOf(url), existingHeaders)

    /** Missing allowlisted headers for all [urls]: a cookie is included only when it matches every URL the single header map serves. */
    public fun headersFor(urls: Collection<String>, existingHeaders: Collection<String> = emptyList()): Map<String, String> {
        if (urls.isEmpty()) return emptyMap()
        val hasCookie = existingHeaders.any { it.equals("Cookie", ignoreCase = true) }
        val hasUserAgent = existingHeaders.any { it.equals("User-Agent", ignoreCase = true) }
        if (hasCookie && hasUserAgent) return emptyMap()
        val targets = urls.map { raw ->
            if (!policy.isUrlAllowed(raw)) return emptyMap()
            runCatching { Url(raw.trim()) }.getOrNull() ?: return emptyMap()
        }
        val matching = if (hasCookie) {
            emptyList()
        } else {
            cookies.filter { cookie -> policy.isCookieAllowed(cookie) && targets.all { target -> cookieMatchesUrl(cookie, target, nowMillis) } }
        }
        return buildMap {
            if (!hasCookie) mergeCookieHeader(null, matching)?.let { put("Cookie", it) }
            if (!hasUserAgent) userAgent?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
        }
    }

    /** True when a URL or redirect hop could still receive a default missing from [existingHeaders]. */
    internal fun canProvideMissingHeaders(existingHeaders: Collection<String>): Boolean {
        val hasCookie = existingHeaders.any { it.equals("Cookie", ignoreCase = true) }
        val hasUserAgent = existingHeaders.any { it.equals("User-Agent", ignoreCase = true) }
        val cookiePossible = !hasCookie && cookies.any { cookie ->
            (cookie.expiresAtMillis?.let { it > nowMillis } ?: true) && policy.isCookieAllowed(cookie)
        }
        return cookiePossible || (!hasUserAgent && !userAgent.isNullOrBlank())
    }
}

/**
 * A merged header map that remembers the extension's explicit headers and its resolved session context, so transports can re-resolve session
 * `Cookie`/`User-Agent` on every redirect hop (and drop them for disallowed hosts) while preserving explicit extension-provided headers.
 */
public class ExtensionRequestHeaders internal constructor(
    public val extensionId: String,
    public val explicit: Map<String, String>,
    public val request: WebViewSessionRequest?,
    public val sessionKeys: Set<String>,
    private val merged: Map<String, String>,
) : Map<String, String> by merged {
    override fun equals(other: Any?): Boolean = merged == other
    override fun hashCode(): Int = merged.hashCode()
    override fun toString(): String = merged.toString()
}

/** [headers]' explicit extension-provided values, or [headers] itself when it carries no session defaults. */
public fun explicitRequestHeaders(headers: Map<String, String>): Map<String, String> = (headers as? ExtensionRequestHeaders)?.explicit ?: headers

/** [headers] with its session defaults re-resolved for [url]; explicit extension-provided headers always win. */
public fun requestHeadersFor(url: String, headers: Map<String, String>): Map<String, String> {
    val owned = headers as? ExtensionRequestHeaders ?: return headers
    val added = owned.request?.headersFor(url, owned.explicit.keys).orEmpty()
    return if (added.isEmpty()) owned.explicit else owned.explicit + added
}

/** [headers] with its session defaults re-resolved for every URL in [urls]; explicit extension-provided headers always win. */
public fun requestHeadersFor(urls: Collection<String>, headers: Map<String, String>): Map<String, String> {
    val owned = headers as? ExtensionRequestHeaders ?: return headers
    val added = owned.request?.headersFor(urls, owned.explicit.keys).orEmpty()
    return if (added.isEmpty()) owned.explicit else owned.explicit + added
}

/**
 * [headers] plus missing allowlisted WebView session `Cookie` and `User-Agent` for [source]'s requests to [urls]. Explicit values win
 * case-insensitively; non-extension sources, uninstalled extensions and disallowed URLs get no session values. The returned map remembers
 * the explicit headers and session context for redirect-aware transports; compare equal to its merged entries.
 */
public suspend fun ExtensionRepository.mergeWebViewSessionHeaders(
    source: String?,
    headers: Map<String, String>,
    urls: Collection<String>,
): Map<String, String> {
    val extensionId = extensionIdOfSource(source) ?: return headers
    val explicit = explicitRequestHeaders(headers)
    if (urls.isEmpty()) return explicit
    val session = webViewSessionFor(extensionId) ?: return explicit
    val added = session.headersFor(urls, explicit.keys)
    return when {
        added.isNotEmpty() -> ExtensionRequestHeaders(extensionId, explicit, session, added.keys, explicit + added)
        session.canProvideMissingHeaders(explicit.keys) -> ExtensionRequestHeaders(extensionId, explicit, session, emptySet(), explicit)
        else -> explicit
    }
}

/** [streams] with `playerHeaders` merged for [source]'s stream, subtitle and translate URLs; explicit headers win. */
internal suspend fun ExtensionRepository.streamsWithWebViewSessionHeaders(source: String?, streams: Streams): Streams {
    val urls = buildList {
        streams.streams.forEach { add(it.url) }
        streams.subtitles.forEach {
            add(it.url)
            it.translateUrl?.let(::add)
        }
    }
    val merged = mergeWebViewSessionHeaders(source, streams.playerHeaders, urls)
    return if (merged === streams.playerHeaders) streams else streams.copy(playerHeaders = merged)
}
