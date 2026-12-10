package io.gitlab.marcosfariasdev.tyba.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import kotlinx.serialization.json.Json

internal fun isLoopbackProxyChallenge(host: String?, realm: String?): Boolean {
    val bare = host?.trim()?.substringBefore(':')?.lowercase() ?: return false
    return bare == "127.0.0.1" && realm == "tyba"
}

internal fun parseCookieHeader(cookieHeader: String?, domain: String): List<WebViewCookie> {
    if (cookieHeader.isNullOrBlank()) return emptyList()
    val normalizedDomain = domain.trim().lowercase().trimStart('.').trimEnd('.')
    if (normalizedDomain.isEmpty()) return emptyList()
    return cookieHeader.split(';').mapNotNull { part ->
        val trimmed = part.trim()
        val eq = trimmed.indexOf('=')
        if (eq <= 0) return@mapNotNull null
        val name = trimmed.substring(0, eq).trim()
        if (name.isEmpty()) return@mapNotNull null
        val value = trimmed.substring(eq + 1).trim()
        WebViewCookie(name = name, value = value, domain = normalizedDomain, path = "/")
    }
}

internal fun selectorWaitScript(selector: String): String {
    val quoted = Json.encodeToString(selector)
    return "Boolean(document.querySelector($quoted))"
}

internal fun unquoteEvalResult(raw: String?): String? {
    if (raw == null || raw == "null") return null
    return runCatching { Json.decodeFromString<String>(raw) }.getOrElse { raw }
}

internal fun allowedCookieOrigins(policy: WebViewPolicy, extraHosts: Collection<String> = emptyList()): List<String> {
    val hosts = (policy.domains + policy.exactHosts + extraHosts)
        .map { it.trim().lowercase().trimStart('.').trimEnd('.') }
        .filter { it.isNotEmpty() && policy.isHostAllowed(it) }
        .distinct()
    return hosts.flatMap { host ->
        if (host in policy.exactHosts || host == "localhost") {
            listOf("https://$host", "http://$host")
        } else {
            listOf("https://$host")
        }
    }.distinct()
}
