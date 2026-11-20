package io.gitlab.marcosfariasdev.tyba.desktop.player

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** How far back a live HLS playlist reaches: [segments] of [segmentMillis] each. */
internal data class HlsWindow(val segments: Int, val segmentMillis: Long) {
    val millis get() = segments * segmentMillis
}

/** The live window of the media playlist at [url] (following a master playlist's first variant); null for on-demand or unreadable playlists. */
internal fun hlsWindowOf(url: String, fetch: (String) -> String?): HlsWindow? {
    val text = fetch(url) ?: return null
    val variant = variantOf(text) ?: return windowOf(text)
    return fetch(URI(url).resolve(variant).toString())?.let(::windowOf)
}

private fun variantOf(master: String): String? {
    val lines = master.lineSequence().map { it.trim() }.toList()
    val at = lines.indexOfFirst { it.startsWith("#EXT-X-STREAM-INF") }.takeIf { it >= 0 } ?: return null
    return lines.drop(at + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
}

private fun windowOf(media: String): HlsWindow? {
    if ("#EXT-X-ENDLIST" in media) return null
    val durations = media.lineSequence().filter { it.startsWith("#EXTINF:") }
        .mapNotNull { it.removePrefix("#EXTINF:").substringBefore(',').trim().toDoubleOrNull() }.toList()
    if (durations.isEmpty()) return null
    return HlsWindow(durations.size, (durations.average() * 1000).toLong())
}

/** The demuxer cache's seekable range in seconds of `time-pos`, from mpv's `demuxer-cache-state` JSON. */
internal fun cachedRangeOf(cacheState: String?): ClosedFloatingPointRange<Double>? {
    val range = cacheState?.let { Regex("\"seekable-ranges\":\\[\\{\"start\":(-?[0-9.]+),\"end\":(-?[0-9.]+)").find(it) } ?: return null
    val (start, end) = range.destructured
    return start.toDouble()..end.toDouble()
}

private val http by lazy { HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build() }

internal fun fetchText(url: String, headers: Map<String, String>): String? {
    val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(10))
    // why: HttpClient refuses restricted headers (Host, Connection, ...); the rest still identify the client
    headers.forEach { (k, v) -> runCatching { request.header(k, v) } }
    val response = http.send(request.build(), HttpResponse.BodyHandlers.ofString())
    return response.body().takeIf { response.statusCode() == 200 }
}
