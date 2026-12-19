package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest

/** Most intercepted sub-resource entries a WebView load returns to an extension. */
public const val MAX_WEBVIEW_INTERCEPTED: Int = 500

/** Per-response body cap captured for a matched SPA fetch/XHR request (256 KiB). */
public const val MAX_WEBVIEW_INTERCEPT_BODY_CHARS: Int = 256 * 1024

/** Total response-body cap across every intercepted entry in one load result (1 MiB). */
public const val MAX_WEBVIEW_INTERCEPT_BODY_TOTAL_CHARS: Int = 4 * MAX_WEBVIEW_INTERCEPT_BODY_CHARS

private const val MAX_WEBVIEW_HEADERS: Int = 64
private const val MAX_WEBVIEW_HEADER_NAME_CHARS: Int = 128
private const val MAX_WEBVIEW_HEADER_VALUE_CHARS: Int = 4 * 1024
private const val MAX_INTERCEPT_URL_CHARS: Int = 8 * 1024
private const val MAX_INTERCEPT_METHOD_CHARS: Int = 16

/** Keeps only syntactically valid, bounded request headers so a CR/LF or oversized value cannot reach an engine. */
public fun sanitizeWebViewRequestHeaders(headers: Map<String, String>): Map<String, String> {
    if (headers.isEmpty()) return emptyMap()
    val out = LinkedHashMap<String, String>()
    for ((rawName, rawValue) in headers) {
        if (out.size >= MAX_WEBVIEW_HEADERS) break
        val name = rawName.trim()
        if (!isHeaderName(name)) continue
        if (rawValue.length > MAX_WEBVIEW_HEADER_VALUE_CHARS) continue
        if (rawValue.any { it == '\r' || it == '\n' || it == '\u0000' }) continue
        out[name] = rawValue.trim()
    }
    return out
}

private fun isHeaderName(name: String): Boolean = name.isNotEmpty() && name.length <= MAX_WEBVIEW_HEADER_NAME_CHARS && name.all(::isHeaderTokenChar)

private fun isHeaderTokenChar(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' ||
    c == '!' || c == '#' || c == '$' || c == '%' || c == '&' || c == '\'' || c == '*' || c == '+' ||
    c == '-' || c == '.' || c == '^' || c == '_' || c == '`' || c == '|' || c == '~'

/**
 * Re-applies the allowlist and intercept patterns to driver-captured entries, bounds headers/URLs/methods,
 * keeps response bodies only when [captureResponseBody] is true, and enforces per-body, total-body and entry caps.
 */
public fun boundedInterceptedRequests(
    requests: List<InterceptedRequest>,
    policy: WebViewPolicy,
    patterns: List<String>,
    captureResponseBody: Boolean,
): List<InterceptedRequest> {
    if (requests.isEmpty() || patterns.isEmpty()) return emptyList()
    val out = ArrayList<InterceptedRequest>(minOf(requests.size, MAX_WEBVIEW_INTERCEPTED))
    var bodyBudget = MAX_WEBVIEW_INTERCEPT_BODY_TOTAL_CHARS
    for (raw in requests) {
        if (out.size >= MAX_WEBVIEW_INTERCEPTED) break
        val url = raw.url.trim()
        if (url.length > MAX_INTERCEPT_URL_CHARS) continue
        if (!policy.matchesIntercept(url, patterns)) continue
        val method = raw.method.trim().uppercase().take(MAX_INTERCEPT_METHOD_CHARS).ifEmpty { "GET" }
        val headers = sanitizeWebViewRequestHeaders(raw.headers)
        val status = raw.responseStatus?.takeIf { it in 100..599 }
        var body: String? = null
        var truncated = false
        val rawBody = raw.responseBody
        if (captureResponseBody && rawBody != null) {
            val limit = minOf(MAX_WEBVIEW_INTERCEPT_BODY_CHARS, bodyBudget)
            when {
                limit <= 0 -> {
                    body = ""
                    truncated = true
                }

                rawBody.length > limit -> {
                    body = rawBody.take(limit)
                    truncated = true
                }

                else -> {
                    body = rawBody
                    truncated = raw.responseBodyTruncated
                }
            }
            bodyBudget -= body.length
        }
        out += InterceptedRequest(url, method, headers, status, body, truncated)
    }
    return out
}

/**
 * Combines native sub-resource captures with the document-start fetch/XHR hook without double-reporting:
 * a script entry matching a native entry by URL and method upgrades that entry (keeping the script's response
 * fields and merging headers); unmatched entries from either side survive in order.
 */
public fun mergeInterceptedRequests(native: List<InterceptedRequest>, script: List<InterceptedRequest>): List<InterceptedRequest> {
    if (native.isEmpty()) return script
    if (script.isEmpty()) return native
    val scriptByKey = HashMap<String, ArrayDeque<Int>>()
    script.forEachIndexed { index, entry ->
        scriptByKey.getOrPut(interceptKey(entry)) { ArrayDeque() }.addLast(index)
    }
    val used = BooleanArray(script.size)
    val out = ArrayList<InterceptedRequest>(native.size + script.size)
    for (n in native) {
        val index = scriptByKey[interceptKey(n)]?.removeFirstOrNull()
        if (index == null) {
            out += n
        } else {
            used[index] = true
            val s = script[index]
            out += InterceptedRequest(
                url = s.url.ifBlank { n.url },
                method = s.method.trim().ifBlank { n.method }.uppercase().take(MAX_INTERCEPT_METHOD_CHARS).ifEmpty { "GET" },
                headers = n.headers + s.headers,
                responseStatus = s.responseStatus,
                responseBody = s.responseBody,
                responseBodyTruncated = s.responseBodyTruncated,
            )
        }
    }
    script.forEachIndexed { index, s ->
        if (!used[index]) {
            out += s.copy(method = s.method.trim().uppercase().take(MAX_INTERCEPT_METHOD_CHARS).ifEmpty { "GET" })
        }
    }
    return out
}

private fun interceptKey(entry: InterceptedRequest): String = entry.url.trim().substringBefore('#') + "\u0000" + entry.method.trim().uppercase()
