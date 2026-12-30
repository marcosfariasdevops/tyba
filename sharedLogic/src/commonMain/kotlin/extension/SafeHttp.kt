package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.executeOrThrow
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.prepareRequest
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.isSecure
import io.ktor.http.takeFrom
import okio.IOException

internal const val MAX_SAFE_REDIRECTS: Int = 20
private val SAFE_REDIRECT_STATUSES = setOf(301, 302, 303, 307, 308)

internal fun resolveRedirectUrl(current: String, location: String): String? = runCatching { URLBuilder(Url(current)).takeFrom(location).buildString() }.getOrNull()

/** Whether a redirect [from] an HTTPS address would go on [to] an unencrypted one, which a client that follows redirects by hand refuses as Ktor does. */
public fun leavesHttps(from: String, to: String): Boolean = Url(from).protocol.isSecure() && !Url(to).protocol.isSecure()

/**
 * Performs a request following at most [maxRedirects] redirects by hand, asking [headersFor] for the headers of every hop: session-derived
 * headers are re-resolved per URL and never forwarded across authorities, while explicit headers from [headersFor] stay for each hop.
 * A redirect that [leavesHttps] fails the request.
 */
internal suspend fun <T> HttpClient.followRedirects(
    url: String,
    method: HttpMethod = HttpMethod.Get,
    maxRedirects: Int = MAX_SAFE_REDIRECTS,
    headersFor: (String) -> Map<String, String>,
    onRequest: HttpRequestBuilder.() -> Unit = {},
    onResponse: suspend (HttpResponse) -> T,
): T {
    // why: callers may hand over a client that follows redirects itself; deriving a redirect-free client over the same engine keeps every
    // hop visible here so session headers can be re-resolved before the next request is sent
    val client = HttpClient(
        engine,
        HttpClientConfig<HttpClientEngineConfig>().apply {
            followRedirects = false
            expectSuccess = false
        },
    )
    try {
        var currentUrl = url
        var currentMethod = method
        var redirects = 0
        while (true) {
            var nextUrl: String? = null
            var nextMethod = currentMethod
            val result: Any? = client.prepareRequest(currentUrl) {
                this.method = currentMethod
                headersFor(currentUrl).forEach { (name, value) -> headers.append(name, value) }
                onRequest()
            }.executeOrThrow { response ->
                val location = response.headers[HttpHeaders.Location]
                if (response.status.value in SAFE_REDIRECT_STATUSES && location != null) {
                    nextUrl = resolveRedirectUrl(currentUrl, location) ?: throw IOException("bad redirect from $currentUrl")
                    nextMethod = if (response.status.value == 307 || response.status.value == 308) currentMethod else HttpMethod.Get
                    null
                } else {
                    onResponse(response)
                }
            }
            val next = nextUrl
            if (next == null) {
                // why: a hop with no next URL ran onResponse, whose T the Any? shared with the redirect branch holds; T may be nullable, so a cast and not !!
                @Suppress("UNCHECKED_CAST")
                return result as T
            }
            if (leavesHttps(currentUrl, next)) throw IOException("redirect from HTTPS to HTTP refused from $currentUrl")
            if (++redirects > maxRedirects) throw IOException("too many redirects from $url")
            currentUrl = next
            currentMethod = nextMethod
        }
    } finally {
        client.close()
    }
}
