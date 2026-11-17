package io.gitlab.marcosfariasdev.tyba.core.download

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Downloads [url] into [part], resuming from part's current length with a Range request.
 * Sends [headers] (Streams.playerHeaders). Returns the final length. Throws IOException on an HTTP error.
 * Cancellation leaves [part] as is, so the next call resumes.
 */
public suspend fun fetchTo(
    http: HttpClient,
    url: String,
    headers: Map<String, String>,
    part: File,
    onProgress: (done: Long, total: Long?) -> Unit = { _, _ -> },
): Long {
    val have = if (part.exists()) part.length() else 0L
    return http.prepareGet(url) {
        headers.forEach { (k, v) -> header(k, v) }
        if (have > 0) header(HttpHeaders.Range, "bytes=$have-")
    }.execute { resp ->
        if (resp.status == HttpStatusCode.RequestedRangeNotSatisfiable && have > 0) return@execute have
        if (!resp.status.isSuccess()) throw java.io.IOException("HTTP ${resp.status.value} for $url")
        val append = resp.status == HttpStatusCode.PartialContent
        val total = resp.contentLength()?.let { if (append) it + have else it }
        val channel = resp.bodyAsChannel()
        withContext(Dispatchers.IO) {
            FileOutputStream(part, append).use { out ->
                var done = if (append) have else 0L
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = channel.readAvailable(buf, 0, buf.size)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    onProgress(done, total)
                }
            }
        }
        part.length()
    }
}
