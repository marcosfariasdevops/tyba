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

private val SEEKABLE_RANGE = Regex("\\{\"start\":(-?[0-9.]+),\"end\":(-?[0-9.]+)\\}")

/** Every seekable range of the demuxer cache (a seek leaves the old one beside the new), in seconds of `time-pos`, from mpv's `demuxer-cache-state` JSON. */
internal fun cachedRangesOf(cacheState: String?): List<ClosedFloatingPointRange<Double>> {
    val ranges = cacheState?.substringAfter("\"seekable-ranges\":[", "")?.substringBefore(']').orEmpty()
    return SEEKABLE_RANGE.findAll(ranges).map { it.groupValues[1].toDouble()..it.groupValues[2].toDouble() }.toList()
}
