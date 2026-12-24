package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

/** How far back a live HLS playlist reaches: [segments] of [segmentMillis] each. */
internal data class HlsWindow(val segments: Int, val segmentMillis: Long) {
    val millis: Long get() = segments * segmentMillis
}

/** The live window of the media playlist at [url] (following a master playlist's first variant); null for on-demand or unreadable playlists. */
internal suspend fun hlsWindowOf(url: String, fetch: suspend (String) -> String?): HlsWindow? {
    val text = fetch(url) ?: return null
    val variant = variantOf(text) ?: return windowOf(text)
    return fetch(resolveUrl(url, variant))?.let(::windowOf)
}

private fun variantOf(master: String): String? {
    val lines = master.lineSequence().map { it.trim() }.dropWhile { !it.startsWith("#EXT-X-STREAM-INF") }.drop(1)
    return lines.firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
}

private fun windowOf(media: String): HlsWindow? {
    if ("#EXT-X-ENDLIST" in media) return null
    val durations = media.lineSequence().filter { it.startsWith("#EXTINF:") }
        .mapNotNull { it.removePrefix("#EXTINF:").substringBefore(',').trim().toDoubleOrNull() }.toList()
    if (durations.isEmpty()) return null
    return HlsWindow(durations.size, (durations.average() * 1000).toLong())
}

private val SEEKABLE_RANGE = Regex("\"seekable-ranges\":\\[\\{\"start\":(-?[0-9.]+),\"end\":(-?[0-9.]+)")

/** The demuxer cache's seekable range in seconds of `time-pos`, from mpv's `demuxer-cache-state` JSON. */
internal fun cachedRangeOf(cacheState: String?): ClosedFloatingPointRange<Double>? {
    val (start, end) = cacheState?.let(SEEKABLE_RANGE::find)?.destructured ?: return null
    return start.toDouble()..end.toDouble()
}
