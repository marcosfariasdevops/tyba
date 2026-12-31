package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.decodeCharset
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.executeOrThrow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readCapped
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.charset
import io.ktor.http.contentLength
import io.ktor.http.takeFrom
import io.ktor.utils.io.charsets.name
import kotlinx.coroutines.withTimeoutOrNull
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
    /** API 2.5.0: the request fails when no whole answer arrived after this long; null waits as long as the call lasts. */
    val timeoutMillis: Long? = null,
)

@Serializable
public data class HttpResponse(
    val url: String,
    val status: Int,
    val headers: Map<String, String>,
    val body: String,
    val setCookies: List<String> = emptyList(),
)

public fun interface HttpFetcher {
    public suspend fun fetchWithoutRedirects(request: HttpRequest): HttpResponse
}

private const val MAX_REDIRECTS = 5

public class AllowlistedHttp(private val domains: List<String>, private val exactHosts: List<String> = emptyList(), private val inner: HttpFetcher) {
    public suspend fun fetch(request: HttpRequest): HttpResponse {
        var req = request
        repeat(MAX_REDIRECTS + 1) {
            // why: the URL is re-serialized from the parse we checked, so the engine cannot read a different host
            val url = runCatching { Url(req.url) }.getOrElse { throw ExtensionRejected("bad url: ${req.url}") }
            if (!isAllowed(url, domains) && !allowedExactly(url)) throw ExtensionRejected("host not in manifest domains: ${url.host}")
            req = req.copy(url = url.toString())
            val res = inner.fetchWithoutRedirects(req)
            val location = res.headers["location"]
            if (res.status !in 300..399 || location == null) return res
            val next = URLBuilder(url).takeFrom(location).buildString()
            req = if (res.status == 307 || res.status == 308) req.copy(url = next) else HttpRequest(next, headers = req.headers, binary = req.binary, timeoutMillis = req.timeoutMillis)
        }
        throw ExtensionRejected("too many redirects from ${request.url}")
    }

    // why: a server setting's IP literal or single-label host is matched as itself, never as a parent domain (ADR 0003)
    private fun allowedExactly(url: Url): Boolean = url.protocol.name in setOf("http", "https") && url.host.lowercase().removeSurrounding("[", "]").trimEnd('.') in exactHosts
}

// why: the QuickJS memory limit does not cover the host side, where the body is held before it reaches the script.
internal const val MAX_EXTENSION_BODY_BYTES: Long = 20L * 1024 * 1024

@OptIn(ExperimentalEncodingApi::class)
public class KtorFetcher(private val client: HttpClient) : HttpFetcher {
    /** The extensions' fetcher on [network]: no redirect is followed and no status throws, and a public name keeps only its public addresses (ADR 0004). */
    public constructor(network: AppNetwork) : this(
        network.httpClient(publicOnlyDns = true) {
            followRedirects = false
            expectSuccess = false
        },
    )

    override suspend fun fetchWithoutRedirects(request: HttpRequest): HttpResponse {
        val host = runCatching { Url(request.url).host }.getOrDefault(request.url)
        val limit = request.timeoutMillis ?: return send(request, host)
        // why: timed here and not around the call, so a wait for the rate limit does not count; a script can ask for less than 1 ms
        return withTimeoutOrNull(limit.coerceAtLeast(1)) { send(request, host) } ?: throw ExtensionTimedOut("no answer from $host in $limit ms")
    }

    private suspend fun send(request: HttpRequest, host: String): HttpResponse = client.prepareRequest(request.url) {
        method = HttpMethod.parse(request.method.uppercase())
        request.headers.forEach { (k, v) -> headers.append(k, v) }
        request.body?.let { setBody(it) }
    }.executeOrThrow { res ->
        val tooBig = ExtensionRejected("response over 20 MB from $host")
        if ((res.contentLength() ?: 0) > MAX_EXTENSION_BODY_BYTES) throw tooBig
        val bytes = res.bodyAsChannel().readCapped(MAX_EXTENSION_BODY_BYTES) ?: throw tooBig
        val headers = res.headers.entries().associate { (k, v) -> k.lowercase() to v.joinToString(", ") }
        val setCookies = res.headers.getAll("Set-Cookie").orEmpty()
        val body = if (request.binary) {
            Base64.encode(bytes)
        } else {
            decodeCharset(bytes, 0, bytes.size, res.charset()?.name ?: "UTF-8") ?: bytes.decodeToString()
        }
        HttpResponse(request.url, res.status.value, headers, body, setCookies)
    }
}
