package io.gitlab.marcosfariasdev.tyba.core.extension

import io.ktor.client.HttpClient
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.takeFrom
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@Serializable
public data class HttpRequest(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    /** API 1.14.0: the response body comes back as base64 of the raw bytes. */
    val binary: Boolean = false,
)

@Serializable
public data class HttpResponse(val url: String, val status: Int, val headers: Map<String, String>, val body: String)

public fun interface HttpFetcher {
    public suspend fun fetchWithoutRedirects(request: HttpRequest): HttpResponse
}

/** True when [host] is one of [domains] or a subdomain of one; case and a trailing dot are ignored. */
public fun hostAllowed(host: String, domains: List<String>): Boolean {
    val h = host.lowercase().trimEnd('.')
    return domains.any { h == it || h.endsWith(".$it") }
}

public fun isAllowed(url: Url, domains: List<String>): Boolean {
    if (url.protocol.name != "https" && url.protocol.name != "http") return false
    return hostAllowed(url.host, domains)
}

private const val MAX_REDIRECTS = 5

public class AllowlistedHttp(private val domains: List<String>, private val inner: HttpFetcher) {
    public suspend fun fetch(request: HttpRequest): HttpResponse {
        var req = request
        repeat(MAX_REDIRECTS + 1) {
            // why: the URL is re-serialized from the parse we checked, so the engine cannot read a different host
            val url = runCatching { Url(req.url) }.getOrElse { throw ExtensionRejected("bad url: ${req.url}") }
            if (!isAllowed(url, domains)) throw ExtensionRejected("host not in manifest domains: ${url.host}")
            req = req.copy(url = url.toString())
            val res = inner.fetchWithoutRedirects(req)
            val location = res.headers["location"]
            if (res.status !in 300..399 || location == null) return res
            val next = URLBuilder(url).takeFrom(location).buildString()
            req = if (res.status == 307 || res.status == 308) req.copy(url = next) else HttpRequest(next, headers = req.headers, binary = req.binary)
        }
        throw ExtensionRejected("too many redirects from ${request.url}")
    }
}

@OptIn(ExperimentalEncodingApi::class)
public class KtorFetcher(
    private val client: HttpClient = HttpClient {
        followRedirects = false
        expectSuccess = false
    },
) : HttpFetcher {
    // shortcut: bodies are read whole (text, or base64 when binary), so huge responses are not supported; stream them if an extension needs that
    override suspend fun fetchWithoutRedirects(request: HttpRequest): HttpResponse {
        val res = client.request(request.url) {
            method = HttpMethod.parse(request.method.uppercase())
            request.headers.forEach { (k, v) -> headers.append(k, v) }
            request.body?.let { setBody(it) }
        }
        val headers = res.headers.entries().associate { (k, v) -> k.lowercase() to v.joinToString(", ") }
        return HttpResponse(request.url, res.status.value, headers, if (request.binary) Base64.encode(res.bodyAsBytes()) else res.bodyAsText())
    }
}
