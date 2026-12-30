package io.gitlab.marcosfariasdev.tyba.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_STATE_KEY
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPagePayload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewExtractPageScript
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewInterceptHookScript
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

internal val webViewJson: Json = Json { ignoreUnknownKeys = true }

internal fun pageExtractScript(userScript: String?, stateKey: String = WEBVIEW_SCRIPT_STATE_KEY): String = webViewExtractPageScript(userScript, stateKey)

internal fun interceptHookScript(policy: WebViewPolicy, patterns: List<String>, captureResponseBody: Boolean): String = webViewInterceptHookScript(policy.domains, policy.exactHosts, patterns, captureResponseBody)

internal fun pageLoadResult(page: WebViewPagePayload, url: String, intercepted: List<InterceptedRequest>, userAgent: String?): WebViewResult = WebViewResult(url = url, html = page.html, scriptResult = page.scriptResult, intercepted = intercepted, userAgent = userAgent, scriptError = page.scriptError)

internal fun parsePagePayload(raw: String): WebViewPagePayload? = runCatching { webViewJson.decodeFromString(WebViewPagePayload.serializer(), raw) }.getOrNull()
