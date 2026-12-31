package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.network.NetworkClient
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.NetworkResponseBody
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.leavesHttps
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.executeOrThrow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readOrThrow
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.takeFrom
import io.ktor.utils.io.ByteReadChannel
import okio.Buffer
import okio.BufferedSink
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

private const val MAX_IMAGE_REDIRECTS = 20
private val REDIRECT_STATUSES = setOf(301, 302, 303, 307, 308)

/**
 * Coil network client for [HttpClient] without automatic redirects: it follows each redirect itself and resolves the owning extension's
 * allowlisted WebView session headers for every hop, so session Cookie/User-Agent never cross to a host the extension does not allow.
 * Explicit request headers (including extension-provided ones) stay on every hop.
 * A redirect that [leavesHttps] fails the request.
 */
class SessionSafeNetworkClient(
    http: HttpClient,
    private val sessionHeaders: suspend (extensionId: String, url: String, existingHeaders: Collection<String>) -> Map<String, String>,
) : NetworkClient {
    // why: a caller's client may follow redirects itself, which would send session headers to the next host before this client sees the hop
    private val http: HttpClient = HttpClient(
        http.engine,
        HttpClientConfig<HttpClientEngineConfig>().apply {
            followRedirects = false
            expectSuccess = false
        },
    )

    override suspend fun <T> executeRequest(request: NetworkRequest, block: suspend (NetworkResponse) -> T): T {
        val extensionId = request.extras.get(ExtensionImageId)
        val sessionKeys = request.extras.get(ExtensionSessionKeys).orEmpty()
        val explicit = request.headers.asMap()
            .filterKeys { name -> sessionKeys.none { it.equals(name, ignoreCase = true) } }
            .mapValues { (_, values) -> values.joinToString(", ") }
        val bodyBytes = request.body?.let { body ->
            val buffer = Buffer()
            body.writeTo(buffer)
            buffer.readByteArray()
        }
        var currentUrl = request.url
        var currentMethod = request.method
        var redirects = 0
        while (true) {
            val hopHeaders = if (extensionId == null) {
                explicit
            } else {
                explicit + sessionHeaders(extensionId, currentUrl, explicit.keys)
            }
            var nextUrl: String? = null
            var nextMethod = currentMethod
            val hop: Any? = http.prepareRequest(currentUrl) {
                method = HttpMethod.parse(currentMethod)
                hopHeaders.forEach { (name, value) -> headers.append(name, value) }
                bodyBytes?.let { setBody(it) }
            }.executeOrThrow { response ->
                val location = response.headers[HttpHeaders.Location]
                if (response.status.value in REDIRECT_STATUSES && location != null) {
                    nextUrl = runCatching { URLBuilder(Url(currentUrl)).takeFrom(location).buildString() }.getOrNull()
                        ?: throw IOException("bad redirect from $currentUrl")
                    nextMethod = if (response.status.value == 307 || response.status.value == 308) currentMethod else HttpMethod.Get.toString()
                    null
                } else {
                    val outHeaders = NetworkHeaders.Builder()
                    response.headers.entries().forEach { (name, values) -> values.forEach { outHeaders.add(name, it) } }
                    val network = NetworkResponse(
                        code = response.status.value,
                        requestMillis = response.requestTime.timestamp,
                        responseMillis = response.responseTime.timestamp,
                        headers = outHeaders.build(),
                        body = ChannelResponseBody(response.bodyAsChannel()),
                        delegate = response,
                    )
                    block(network)
                }
            }
            val next = nextUrl
            if (next == null) {
                // why: a hop with no next URL ran block, whose T the value shared with the redirect branch holds; T may be nullable, so a cast and not !!
                @Suppress("UNCHECKED_CAST")
                return hop as T
            }
            if (leavesHttps(currentUrl, next)) throw IOException("redirect from HTTPS to HTTP refused from $currentUrl")
            if (++redirects > MAX_IMAGE_REDIRECTS) throw IOException("too many redirects from ${request.url}")
            currentUrl = next
            currentMethod = nextMethod
        }
    }
}

private class ChannelResponseBody(private val channel: ByteReadChannel) : NetworkResponseBody {
    override suspend fun writeTo(sink: BufferedSink) {
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = channel.readOrThrow(buffer)
            if (n < 0) break
            if (n > 0) sink.write(buffer, 0, n)
        }
    }

    override suspend fun writeTo(fileSystem: FileSystem, path: Path) {
        fileSystem.sink(path).buffer().use { sink -> writeTo(sink) }
    }

    override fun close() {
        channel.cancel(null)
    }
}
