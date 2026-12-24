package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import java.util.Locale

// why: mpv's ytdl_hook joins separate YouTube video/audio streams the same way; %len% quoting keeps URLs with ';' or ',' intact.
internal fun edlOf(vararg urls: String) = "edl://" + urls.joinToString(";") { "!new_stream;!no_clip;!no_chapters;%${it.toByteArray().size}%$it" }

/** The User-Agent value (key matched ignoring case) and the other headers as "Key: Value". */
internal fun headerArgs(headers: Map<String, String>): Pair<String?, List<String>> {
    val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
    val rest = headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }.map { "${it.key}: ${it.value}" }
    return ua to rest
}

internal data class MpvTrack(
    val id: String,
    val type: String,
    val lang: String?,
    val title: String?,
    val height: Int?,
    val externalFilename: String?,
    val bitsPerSecond: Long? = null,
)

// why: ISO 639-2 gives these languages a second, bibliographic code, which Matroska files use and Java does not list
private val BIBLIOGRAPHIC = mapOf(
    "alb" to "sq", "arm" to "hy", "baq" to "eu", "bur" to "my", "chi" to "zh", "cze" to "cs", "dut" to "nl", "fre" to "fr", "geo" to "ka", "ger" to "de",
    "gre" to "el", "ice" to "is", "mac" to "mk", "may" to "ms", "per" to "fa", "rum" to "ro", "slo" to "sk", "tib" to "bo", "wel" to "cy",
)

private val TWO_LETTER: Map<String, String> = Locale.getISOLanguages().associateBy { Locale.of(it).isO3Language } + BIBLIOGRAPHIC

/** [tag] with its three-letter language as the two-letter code the app compares languages by; as it came when the language has none. */
private fun shortLanguage(tag: String): String {
    val language = tag.takeWhile { it.isLetter() }
    return TWO_LETTER[language.lowercase()]?.let { it + tag.drop(language.length) } ?: tag
}

internal fun parseTracks(get: (String) -> String?): List<MpvTrack> {
    val n = get("track-list/count")?.toIntOrNull() ?: return emptyList()
    return (0 until n).mapNotNull { i ->
        val p = "track-list/$i/"
        val id = get(p + "id") ?: return@mapNotNull null
        MpvTrack(
            id,
            get(p + "type") ?: "",
            get(p + "lang")?.let(::shortLanguage),
            get(p + "title"),
            get(p + "demux-h")?.toIntOrNull(),
            get(p + "external-filename"),
            (get(p + "demux-bitrate") ?: get(p + "hls-bitrate"))?.toLongOrNull(),
        )
    }
}

internal fun pickVideoTrack(tracks: List<MpvTrack>, maxHeight: Int?): String? {
    val video = tracks.filter { it.type == "video" }.sortedByDescending { it.height ?: 0 }
    if (video.isEmpty()) return null
    if (maxHeight == null) return video.first().id
    return (video.firstOrNull { (it.height ?: 0) <= maxHeight } ?: video.last()).id
}

// why: mpv picks the first track of the wanted language whatever its size; null keeps that pick (one size, or sizes unknown)
internal fun pickAudioTrack(tracks: List<MpvTrack>, language: String?, maxBitsPerSecond: Long?): String? {
    val audio = tracks.filter { it.type == "audio" }
    val p = language?.substringBefore('-')?.lowercase()
    val pool = audio.filter { p != null && it.lang?.substringBefore('-')?.lowercase() == p }.ifEmpty { audio }
        .mapNotNull { track -> track.bitsPerSecond?.let { track to it } }
    if (pool.map { it.second }.distinct().size < 2) return null
    val under = pool.filter { maxBitsPerSecond == null || it.second <= maxBitsPerSecond }
    return (under.maxByOrNull { it.second } ?: pool.minBy { it.second }).first.id
}

/** One entry of an HLS master playlist. */
internal data class HlsVariant(val bandwidth: Long, val height: Int?)

/** The variants of an HLS master playlist; empty for a media playlist. */
internal fun hlsVariantsOf(master: String): List<HlsVariant> = master.lineSequence()
    .map { it.trim() }
    .filter { it.startsWith("#EXT-X-STREAM-INF:") }
    .mapNotNull { line ->
        val bandwidth = Regex("(?<![-A-Z])BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null
        HlsVariant(bandwidth, Regex("RESOLUTION=\\d+x(\\d+)").find(line)?.groupValues?.get(1)?.toIntOrNull())
    }
    .toList()

private val HLS_ATTR = Regex("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)")

private fun hlsAttrs(line: String): Map<String, String> = HLS_ATTR.findAll(line.substringAfter(':')).associate { it.groupValues[1] to it.groupValues[2].removeSurrounding("\"") }

/**
 * The path that plays an HLS master without opening it: the media playlist of the variant mpv would open at [rate] (an `hls-bitrate` value),
 * joined with the one audio rendition of its group that fits [language] (else the default one). Null when the master lists no variant.
 */
// why: YouTube lists every auto-dub as an audio rendition (#215); FFmpeg's HLS demuxer opens every media playlist of a master before it plays, so 40 dubs take minutes
internal fun hlsOpenPath(master: String, masterUrl: String, rate: String, language: String?, audioOnly: Boolean, allowed: (String) -> Boolean = ::isWebUrl): String? {
    val lines = master.lines().map { it.trim() }
    val base = runCatching { java.net.URI(masterUrl) }.getOrNull()
    fun resolve(uri: String) = base?.let { runCatching { it.resolve(uri).toString() }.getOrNull() } ?: uri
    val variants = lines.withIndex().filter { it.value.startsWith("#EXT-X-STREAM-INF:") }.mapNotNull { (i, line) ->
        val uri = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return@mapNotNull null
        val attrs = hlsAttrs(line)
        Triple(attrs["BANDWIDTH"]?.toLongOrNull() ?: return@mapNotNull null, attrs["AUDIO"], resolve(uri))
    }
    if (variants.isEmpty()) return null
    val cap = rate.toLongOrNull()
    // why: mpv's own hls-bitrate rule, so the sizes and the reopen logic stay as they were
    val variant = if (cap == null) variants.maxBy { it.first } else variants.filter { it.first <= cap }.maxByOrNull { it.first } ?: variants.minBy { it.first }
    val renditions = lines.filter { it.startsWith("#EXT-X-MEDIA:") }.map(::hlsAttrs)
        .filter { it["TYPE"] == "AUDIO" && it["GROUP-ID"] == variant.second && it["URI"] != null }
    val p = language?.substringBefore('-')?.lowercase()
    val pool = renditions.filter { p != null && it["LANGUAGE"]?.substringBefore('-')?.lowercase() == p }.ifEmpty { renditions }
    val audio = (pool.firstOrNull { it["DEFAULT"] == "YES" } ?: pool.firstOrNull())?.get("URI")?.let(::resolve)
    // why: the master comes from a remote server, and mpv would open a file://, av:// or edl:// variant as its top-level path
    if (!allowed(variant.third) || (audio != null && !allowed(audio))) return null
    return when {
        audio == null -> variant.third
        audioOnly -> audio
        else -> edlOf(variant.third, audio)
    }
}

/** The `hls-bitrate` value that opens the tallest variant under [maxHeight] (the shortest when none is under; the tallest for null). */
internal fun hlsRateOf(variants: List<HlsVariant>, maxHeight: Int?): String {
    // why: mpv opens the variant with the highest BANDWIDTH at or under the value, so the pick's own bandwidth opens the pick even when
    // a taller variant has a lower bandwidth (VP9 next to AVC); only another variant with the same bandwidth can open instead
    val sized = variants.mapNotNull { variant -> variant.height?.let { variant to it } }
    if (sized.isEmpty()) return "max"
    val under = sized.filter { maxHeight == null || it.second <= maxHeight }
    val height = under.maxOfOrNull { it.second } ?: sized.minOf { it.second }
    return sized.filter { it.second == height }.maxOf { it.first.bandwidth }.toString()
}

// why: http-proxy covers HTTP and HTTPS only. A playlist from a server can name any other scheme, and FFmpeg opens those with sockets of its
// own past the proxy, the DNS-over-HTTPS and the tunnel (#1663), so it opens nothing that is not here. mpv's curl opens http and https, so
// tcp, tls and httpproxy stay out: a playlist can name httpproxy too, and it dials the host it is given
internal const val MPV_PROTOCOLS = "http,https,crypto,data"

// why: FFmpeg's RTSP, RTP and SDP readers are formats, not protocols, so MPV_PROTOCOLS does not stop them: only formats that read through a
// protocol are here
private const val MPV_FORMATS = "aac,ac3,aiff,amr,ape,asf,ass,av1,avi,caf,dash,eac3,flac,flv,h264,hevc,hls,live_flv,loas,m4v,matroska,mov,mp3," +
    "mpeg,mpegts,mpegvideo,ogg,rm,srt,vc1,wav,webvtt"

/** The `demuxer-lavf-o` value: the formats FFmpeg may read, and how many segments before the edge a live playlist opens ([liveBack]). */
internal fun demuxerOptions(liveBack: Int? = null): String = "format_whitelist=[$MPV_FORMATS]" + liveBack?.let { ",live_start_index=-$it" }.orEmpty()

/** mpv command-line quoting. */
internal fun quoted(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

/**
 * The `af` value for the two audio switches; empty clears the chain.
 * Silence is cut only without a picture: the cut audio keeps contiguous timestamps, so next to video it would drift out of sync.
 */
internal fun audioFilters(skipSilence: Boolean, normalize: Boolean, hasVideo: Boolean): String {
    val chain = buildList {
        if (skipSilence && !hasVideo) add("silenceremove=stop_periods=-1:stop_duration=0.5:stop_threshold=-45dB")
        if (normalize) add("dynaudnorm=f=250:g=15")
    }
    return if (chain.isEmpty()) "" else "lavfi=[${chain.joinToString(",")}]"
}
