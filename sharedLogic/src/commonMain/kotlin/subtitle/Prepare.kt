package io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/**
 * [subs] made readable for [readable]: a track whose declared or URL format is readable passes through untouched (format filled in);
 * any other is read (local path, `file://`, or HTTP GET with [headers]), converted by forEngine and written to [dir] as
 * `<sha1(url)>.<ext>` (reused when it exists); on any failure the original track passes through. At most [parallelism] at a time, [timeoutMillis] each.
 */
public suspend fun prepareSubtitles(
    subs: List<Subtitle>,
    headers: Map<String, String>,
    readable: Set<SubtitleFormat>,
    http: HttpClient,
    dir: File,
    parallelism: Int = 4,
    timeoutMillis: Long = 10_000,
): List<Subtitle> {
    val gate = Semaphore(parallelism)
    return coroutineScope {
        subs.map { s -> async { gate.withPermit { prepareOne(s, headers, readable, http, dir, timeoutMillis) } } }.awaitAll()
    }
}

private fun Subtitle.withFormat(f: SubtitleFormat) = copy(format = f.name.lowercase())

private suspend fun prepareOne(
    s: Subtitle,
    headers: Map<String, String>,
    readable: Set<SubtitleFormat>,
    http: HttpClient,
    dir: File,
    timeoutMillis: Long,
): Subtitle {
    resolveSubtitleFormat(s.format, s.url, null)?.takeIf { it in readable }?.let { return s.withFormat(it) }
    val cached = File(dir, sha1(s.url) + ".vtt")
    if (cached.isFile) return s.copy(url = cached.path, format = "vtt")
    return try {
        withTimeoutOrNull(timeoutMillis) {
            val text = read(s.url, headers, http)
            val sniffed = resolveSubtitleFormat(s.format, s.url, text)
            if (sniffed != null && sniffed in readable) {
                s.withFormat(sniffed)
            } else {
                dir.mkdirs()
                cached.writeText(forEngine(text, s.format, s.url, readable).text)
                s.copy(url = cached.path, format = "vtt")
            }
        } ?: s
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: Exception) {
        s
    }
}

private suspend fun read(url: String, headers: Map<String, String>, http: HttpClient): String = when {
    url.startsWith("file:") -> File(URI(url)).readText()
    !url.contains("://") -> File(url).readText()
    else -> http.get(url) { headers.forEach { (k, v) -> header(k, v) } }.also { check(it.status.isSuccess()) { "HTTP ${it.status.value}" } }.bodyAsText()
}

private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.encodeToByteArray()).joinToString("") { "%02x".format(Locale.ROOT, it) }
