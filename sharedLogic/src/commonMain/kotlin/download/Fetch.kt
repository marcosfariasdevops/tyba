package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.followRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.requestHeadersFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readOrThrow
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.request
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

/** Sidecar of [part] holding the full size (decimal text) of the file being fetched into it. */
internal fun totalFile(part: Path): Path = (part.toString() + ".total").toPath()

private const val RESTART = -1L

private const val MAX_RETRY_AFTER_SECONDS = 86_400L

/** The server said that it is busy (429, 503), and maybe for how long. */
internal class ServerBusyException(message: String, val retryAfterMillis: Long?) : IOException(message)

/**
 * Downloads [url] into [part], resuming from part's current length with a Range request, but only when it can prove
 * the server serves the same file: the full size is kept in [totalFile] and must match the response's Content-Range.
 * Otherwise (no sidecar, 416 with another size, a different range or total) it restarts from byte 0.
 * Sends [headers] (Streams.playerHeaders). Returns the final length. Throws IOException on an HTTP error or a body shorter than announced; the part file stays for the retry.
 * Cancellation leaves [part] as is, so the next call resumes. [onAnswer] gets the address the file came from in the end, and its full size.
 */
public suspend fun fetchTo(
    http: HttpClient,
    url: String,
    headers: Map<String, String>,
    part: Path,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    onAnswer: (address: String, total: Long?) -> Unit = { _, _ -> },
    onProgress: (done: Long, total: Long?) -> Unit = { _, _ -> },
): Long {
    val sidecar = totalFile(part)
    fun reset() {
        part.deleteQuietly()
        sidecar.deleteQuietly()
    }
    repeat(2) {
        var have = part.size()
        val known = knownTotal(part)
        if (have > 0 && known == null) {
            reset()
            have = 0
        }
        val r = http.followRedirects(
            url,
            headersFor = { hop -> requestHeadersFor(hop, headers) },
            onRequest = { if (have > 0) header(HttpHeaders.Range, "bytes=$have-") },
        ) { resp ->
            if (resp.status == HttpStatusCode.RequestedRangeNotSatisfiable && have > 0) {
                if (have == known) return@followRedirects have
                reset()
                return@followRedirects RESTART
            }
            if (!resp.status.isSuccess()) throw refusal(resp, url)
            val append = resp.status == HttpStatusCode.PartialContent
            if (append) {
                val m = Regex("""bytes (\d+)-\d+/(\d+)""").matchEntire(resp.headers[HttpHeaders.ContentRange]?.trim() ?: "")
                if (m == null || m.groupValues[1].toLong() != have || m.groupValues[2].toLong() != known) {
                    reset()
                    return@followRedirects RESTART
                }
            } else {
                // why: the size of this answer must never stand beside the start of the file that was there before
                part.deleteQuietly()
                val len = resp.contentLength()
                if (len != null) sidecar.writeText(len.toString()) else sidecar.deleteQuietly()
            }
            val total = if (append) known else resp.contentLength()
            onAnswer(resp.request.url.toString(), total)
            val channel = resp.bodyAsChannel()
            withContext(ioDispatcher) {
                part.openSink(append).buffer().use { out ->
                    var done = if (append) have else 0L
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = channel.readOrThrow(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        onProgress(done, total)
                    }
                }
            }
            val have2 = part.size()
            if (total != null && have2 < total) throw IOException("Download cut short: $have2 of $total bytes")
            have2
        }
        if (r != RESTART) return r
    }
    error("unreachable: the second attempt starts from 0")
}

private fun refusal(resp: HttpResponse, url: String): IOException {
    val message = "HTTP ${resp.status.value} for $url"
    if (resp.status != HttpStatusCode.TooManyRequests && resp.status != HttpStatusCode.ServiceUnavailable) return IOException(message)
    val seconds = resp.headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull()?.coerceIn(0, MAX_RETRY_AFTER_SECONDS)
    return ServerBusyException(message, seconds?.times(1000))
}
