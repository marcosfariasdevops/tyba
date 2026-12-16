package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.okHttp
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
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

private val SEEKABLE_RANGE = Regex("\\{\"start\":(-?[0-9.]+),\"end\":(-?[0-9.]+)\\}")

/** Every seekable range of the demuxer cache (a seek leaves the old one cached beside the new), in seconds of `time-pos`. */
internal fun cachedRangesOf(cacheState: String?): List<ClosedFloatingPointRange<Double>> {
    val ranges = cacheState?.substringAfter("\"seekable-ranges\":[", "")?.substringBefore(']').orEmpty()
    return SEEKABLE_RANGE.findAll(ranges).map { it.groupValues[1].toDouble()..it.groupValues[2].toDouble() }.toList()
}

private const val MAX_PLAYLIST_BYTES = 1_000_000L

/** Fetches [url] through [client] (the stream's relay, like mpv) or the app client; at most 1 MB of body. */
internal fun fetchText(url: String, headers: Map<String, String>, client: OkHttpClient? = null): String? {
    val http = (client ?: AppNetwork.okHttp()).newBuilder().callTimeout(Duration.ofSeconds(10)).build()
    val request = Request.Builder().url(url)
    headers.forEach { (k, v) -> runCatching { request.header(k, v) } }
    return http.newCall(request.build()).execute().use { r ->
        if (r.code != 200) {
            null
        } else {
            r.body.source().let { s ->
                s.request(MAX_PLAYLIST_BYTES)
                s.buffer.readUtf8(minOf(s.buffer.size, MAX_PLAYLIST_BYTES))
            }
        }
    }
}
