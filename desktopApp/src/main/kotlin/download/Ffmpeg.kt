package io.gitlab.marcosfariasdev.tyba.desktop.download

// why: a source's URL must not open local files or other protocols; httpproxy is how ffmpeg tunnels https through the relay/proxy in http_proxy; the stall timeout is 30 s in microseconds
private val NETWORK_INPUT = listOf("-protocol_whitelist", "http,https,tls,tcp,crypto,httpproxy", "-rw_timeout", "30000000")
private val LOCAL_INPUT = listOf("-protocol_whitelist", "file")

// why: a CR or LF in a header would let a source inject extra headers into -headers
private fun clean(s: String) = s.replace("\r", "").replace("\n", "")

/** `-user_agent` and `-headers` input options for [headers] (User-Agent matched ignoring case; others as "K: V\r\n" joined; CR and LF removed from names and values, a header with an empty name dropped). */
internal fun ffmpegHeaderArgs(headers: Map<String, String>): List<String> {
    val all = headers.entries.map { clean(it.key) to clean(it.value) }.filter { it.first.isNotEmpty() }
    val ua = all.firstOrNull { it.first.equals("User-Agent", ignoreCase = true) }?.second
    val rest = all.filter { !it.first.equals("User-Agent", ignoreCase = true) }
    return (if (ua != null) listOf("-user_agent", ua) else emptyList()) +
        (if (rest.isNotEmpty()) listOf("-headers", rest.joinToString("") { "${it.first}: ${it.second}\r\n" }) else emptyList())
}

/** ffmpeg args that join [video] and [audio] (local files only) into [out] (Matroska, stream copy). */
internal fun muxArgs(video: String, audio: String, out: String): List<String> = listOf("-hide_banner", "-nostdin", "-y") + LOCAL_INPUT + listOf("-i", video) + LOCAL_INPUT + listOf("-i", audio) + listOf("-map", "0:v:0", "-map", "1:a:0", "-c", "copy", "-f", "matroska", out)

internal data class ProbedStream(val index: Int, val type: String, val height: Int?, val bitrate: Long?)

/** ffprobe args (network inputs only) listing the streams of [url] as `[STREAM]` blocks of key=value lines. */
internal fun probeArgs(url: String, headers: Map<String, String>): List<String> = listOf("-v", "error") + NETWORK_INPUT + ffmpegHeaderArgs(headers) + listOf("-show_entries", "stream=index,codec_type,height,bit_rate", "-of", "default", "-i", url)

/** Parses ffprobe's default writer output ("[STREAM]", "index=0", "codec_type=video", "height=1080", "bit_rate=N/A", "[/STREAM]"). */
internal fun parseProbe(output: String): List<ProbedStream> {
    val out = mutableListOf<ProbedStream>()
    val kv = mutableMapOf<String, String>()
    var inStream = false
    for (line in output.lineSequence().map { it.trim() }) {
        when {
            line == "[STREAM]" -> {
                kv.clear()
                inStream = true
            }

            line == "[/STREAM]" -> {
                if (inStream) {
                    val index = kv["index"]?.toIntOrNull()
                    if (index != null) out += ProbedStream(index, kv["codec_type"] ?: "", kv["height"]?.toIntOrNull(), kv["bit_rate"]?.toLongOrNull())
                }
                inStream = false
            }

            inStream && '=' in line -> kv[line.substringBefore('=')] = line.substringAfter('=')
        }
    }
    return out
}

/** Stream indexes to map: the video with the highest height <= maxHeight (none under: the lowest; null cap: the highest), none when audioOnly; the audio with the highest bitrate (unknown = lowest). */
internal fun pickManifestStreams(streams: List<ProbedStream>, maxHeight: Int?, audioOnly: Boolean): List<Int> {
    val videos = if (audioOnly) emptyList() else streams.filter { it.type == "video" }
    val under = videos.filter { maxHeight == null || (it.height ?: 0) <= maxHeight }
    val video = if (under.isNotEmpty()) under.maxBy { it.height ?: 0 } else videos.minByOrNull { it.height ?: 0 }
    val audio = streams.filter { it.type == "audio" }.maxByOrNull { it.bitrate ?: -1L }
    return listOfNotNull(video?.index, audio?.index)
}

/** ffmpeg args that save [url] (HLS/DASH) into [out] (Matroska, stream copy), mapping [indexes], progress as key=value on stdout. */
internal fun manifestArgs(url: String, headers: Map<String, String>, indexes: List<Int>, out: String): List<String> = listOf("-hide_banner", "-nostdin", "-y") + NETWORK_INPUT + ffmpegHeaderArgs(headers) + listOf("-i", url) +
    indexes.flatMap { listOf("-map", "0:$it") } + listOf("-c", "copy", "-f", "matroska", "-progress", "pipe:1", "-nostats", out)

/** The byte count of a `-progress` line ("total_size=12345"), else null. */
internal fun progressBytes(line: String): Long? = if (line.startsWith("total_size=")) line.substringAfter('=').trim().toLongOrNull() else null
