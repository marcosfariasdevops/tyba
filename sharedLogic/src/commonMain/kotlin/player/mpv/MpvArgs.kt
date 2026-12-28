package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.primary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.shortLanguage

// why: mpv's ytdl_hook joins separate YouTube video/audio streams the same way; %len% quoting keeps URLs with ';' or ',' intact.
internal fun edlOf(vararg urls: String): String = "edl://" + urls.joinToString(";") { "!new_stream;!no_clip;!no_chapters;%${it.encodeToByteArray().size}%$it" }

/** The User-Agent value (key matched ignoring case) and the other headers as "Key: Value". */
internal fun headerArgs(headers: Map<String, String>): Pair<String?, List<String>> {
    val (ua, rest) = headers.entries.partition { it.key.equals("User-Agent", ignoreCase = true) }
    return ua.firstOrNull()?.value to rest.map { "${it.key}: ${it.value}" }
}

internal data class MpvTrack(
    val id: String,
    val type: String,
    val lang: String? = null,
    val title: String? = null,
    val height: Int? = null,
    val externalFilename: String? = null,
    val bitsPerSecond: Long? = null,
)

internal fun parseTracks(get: (String) -> String?): List<MpvTrack> {
    val n = get("track-list/count")?.toIntOrNull() ?: return emptyList()
    return (0 until n).mapNotNull { i ->
        val p = "track-list/$i/"
        MpvTrack(
            id = get(p + "id") ?: return@mapNotNull null,
            type = get(p + "type").orEmpty(),
            lang = get(p + "lang")?.let(::shortLanguage),
            title = get(p + "title"),
            height = get(p + "demux-h")?.toIntOrNull(),
            externalFilename = get(p + "external-filename"),
            bitsPerSecond = (get(p + "demux-bitrate") ?: get(p + "hls-bitrate"))?.toLongOrNull(),
        )
    }
}

internal fun pickVideoTrack(tracks: List<MpvTrack>, maxHeight: Int?): String? {
    val video = tracks.filter { it.type == "video" }.sortedByDescending { it.height ?: 0 }
    return (video.firstOrNull { maxHeight == null || (it.height ?: 0) <= maxHeight } ?: video.lastOrNull())?.id
}

// why: mpv picks the first track of the wanted language whatever its size; null keeps that pick (one size, or sizes unknown)
internal fun pickAudioTrack(tracks: List<MpvTrack>, language: String?, maxBitsPerSecond: Long?): String? {
    val audio = tracks.filter { it.type == "audio" }
    val pool = audio.filter { language != null && sameLanguage(it.lang, language) }.ifEmpty { audio }
        .mapNotNull { track -> track.bitsPerSecond?.let { track to it } }
    if (pool.map { it.second }.distinct().size < 2) return null
    val under = pool.filter { maxBitsPerSecond == null || it.second <= maxBitsPerSecond }
    return (under.maxByOrNull { it.second } ?: pool.minBy { it.second }).first.id
}

private fun sameLanguage(a: String?, b: String) = primary(a) == primary(b)

/** One entry of an HLS master playlist. */
internal data class HlsVariant(val bandwidth: Long, val height: Int?)

private const val STREAM_INF = "#EXT-X-STREAM-INF:"
private val HLS_ATTR = Regex("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)")
private val BANDWIDTH = Regex("(?<![-A-Z])BANDWIDTH=(\\d+)")
private val HEIGHT = Regex("RESOLUTION=\\d+x(\\d+)")

private fun hlsAttrs(line: String): Map<String, String> = HLS_ATTR.findAll(line.substringAfter(':')).associate { it.groupValues[1] to it.groupValues[2].removeSurrounding("\"") }

/** The variants of an HLS master playlist; empty for a media playlist. */
internal fun hlsVariantsOf(master: String): List<HlsVariant> = master.lineSequence()
    .map { it.trim() }
    .filter { it.startsWith(STREAM_INF) }
    .mapNotNull { line ->
        val bandwidth = BANDWIDTH.find(line)?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null
        HlsVariant(bandwidth, HEIGHT.find(line)?.groupValues?.get(1)?.toIntOrNull())
    }
    .toList()

private class OpenVariant(val bandwidth: Long, val audioGroup: String?, val url: String)

/**
 * The path that plays an HLS master without opening it: the media playlist of the variant mpv would open at [rate] (an `hls-bitrate` value),
 * joined with the one audio rendition of its group that fits [language] (else the default one). Null when the master lists no variant, or
 * one that is not a web address.
 */
// why: YouTube lists every auto-dub as an audio rendition (#215); FFmpeg's HLS demuxer opens every media playlist of a master before it plays, so 40 dubs take minutes
internal fun hlsOpenPath(master: String, masterUrl: String, rate: String, language: String?, audioOnly: Boolean): String? {
    val lines = master.lines().map { it.trim() }
    val variants = lines.withIndex().filter { it.value.startsWith(STREAM_INF) }.mapNotNull { (i, line) ->
        val uri = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return@mapNotNull null
        val attrs = hlsAttrs(line)
        OpenVariant(attrs["BANDWIDTH"]?.toLongOrNull() ?: return@mapNotNull null, attrs["AUDIO"], resolveUrl(masterUrl, uri))
    }
    if (variants.isEmpty()) return null
    val cap = rate.toLongOrNull()
    // why: mpv's own hls-bitrate rule, so the sizes and the reopen logic stay as they were
    val variant = if (cap == null) variants.maxBy { it.bandwidth } else variants.filter { it.bandwidth <= cap }.maxByOrNull { it.bandwidth } ?: variants.minBy { it.bandwidth }
    val renditions = lines.filter { it.startsWith("#EXT-X-MEDIA:") }.map(::hlsAttrs)
        .filter { it["TYPE"] == "AUDIO" && it["GROUP-ID"] == variant.audioGroup && it["URI"] != null }
    val pool = renditions.filter { language != null && sameLanguage(it["LANGUAGE"], language) }.ifEmpty { renditions }
    val audio = (pool.firstOrNull { it["DEFAULT"] == "YES" } ?: pool.firstOrNull())?.get("URI")?.let { resolveUrl(masterUrl, it) }
    // why: the master comes from a remote server, and mpv would open a file://, av:// or edl:// variant as its top-level path
    if (!isWebUrl(variant.url) || (audio != null && !isWebUrl(audio))) return null
    return when {
        audio == null -> variant.url
        audioOnly -> audio
        else -> edlOf(variant.url, audio)
    }
}

/** The `hls-bitrate` value that opens the tallest variant under [maxHeight] (the shortest when none is under; the tallest for null). */
internal fun hlsRateOf(variants: List<HlsVariant>, maxHeight: Int?): String {
    // why: mpv opens the variant with the highest BANDWIDTH at or under the value, so the pick's own bandwidth opens the pick even when
    // a taller variant has a lower bandwidth (VP9 next to AVC); only another variant with the same bandwidth can open instead
    val sized = variants.mapNotNull { variant -> variant.height?.let { variant to it } }
    if (sized.isEmpty()) return "max"
    val height = sized.filter { maxHeight == null || it.second <= maxHeight }.maxOfOrNull { it.second } ?: sized.minOf { it.second }
    return sized.filter { it.second == height }.maxOf { it.first.bandwidth }.toString()
}

private val SCHEME = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")
private val ORIGIN = Regex("^[A-Za-z][A-Za-z0-9+.-]*://[^/?#]*")

/** [reference] as seen from [base] (RFC 3986, section 5.2); an absolute one comes back byte for byte, since a signed URL must. */
internal fun resolveUrl(base: String, reference: String): String {
    val origin = ORIGIN.find(base)?.value
    if (origin == null || SCHEME.containsMatchIn(reference)) return reference
    if (reference.startsWith("//")) return origin.substringBefore("//") + reference
    val path = base.removePrefix(origin).substringBefore('#').substringBefore('?')
    if (reference.startsWith("?")) return origin + path + reference
    val end = reference.indexOfAny(charArrayOf('?', '#')).let { if (it < 0) reference.length else it }
    val target = reference.substring(0, end).let { if (it.startsWith("/")) it else path.substringBeforeLast('/', "") + "/" + it }
    val segments = target.split('/').drop(1)
    val kept = ArrayDeque<String>()
    for (s in segments) {
        when (s) {
            "." -> Unit
            ".." -> kept.removeLastOrNull()
            else -> kept += s
        }
    }
    val folder = if (segments.last() == "." || segments.last() == "..") "/" else ""
    return origin + "/" + kept.joinToString("/") + folder.takeIf { kept.isNotEmpty() }.orEmpty() + reference.substring(end)
}

/**
 * [tracks] with the added ones in the order of their [addresses]: they are added without waiting, so they come in the order their servers
 * answer. A track of the file itself keeps its place.
 */
internal fun inSourceOrder(tracks: List<MpvTrack>, addresses: List<String>): List<MpvTrack> {
    val place = addresses.withIndex().associate { (at, address) -> address to at }
    val added = tracks.filter { it.externalFilename != null }.sortedBy { place[it.externalFilename] ?: addresses.size }.iterator()
    return tracks.map { if (it.externalFilename == null) it else added.next() }
}

/** mpv command-line quoting. */
internal fun quoted(s: String): String = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

/**
 * The `af` value for the two audio switches; empty clears the chain.
 * Silence is cut only without a picture: the cut audio keeps contiguous timestamps, so next to video it would drift out of sync.
 */
public fun audioFilters(skipSilence: Boolean, normalize: Boolean, hasVideo: Boolean): String {
    val chain = buildList {
        if (skipSilence && !hasVideo) add("silenceremove=stop_periods=-1:stop_duration=0.5:stop_threshold=-45dB")
        if (normalize) add("dynaudnorm=f=250:g=15")
    }
    return if (chain.isEmpty()) "" else "lavfi=[${chain.joinToString(",")}]"
}
