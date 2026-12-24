package io.gitlab.marcosfariasdev.tyba.desktop.download

// why: ffmpeg opens what a manifest names by itself, so it may open only http, which goes to the DownloadBridge in http_proxy. tcp is what http
// runs on; https and httpproxy would dial the host they name past the bridge (#1668). HLS and DASH refuse tcp as an address, but other formats
// (IMF, concat, RTSP, SDP) open it or a socket of their own, so only HLS, DASH and what their segments and subtitles are in may be read.
// The stall timeout, in microseconds, is longer than the bridge takes to try an address again
private val NETWORK_INPUT = listOf(
    "-protocol_whitelist",
    "http,tcp,crypto",
    "-format_whitelist",
    "aac,ac3,dash,eac3,flac,hls,matroska,mov,mp3,mpegts,webvtt",
    "-rw_timeout",
    "90000000",
)
private val LOCAL_INPUT = listOf("-protocol_whitelist", "file")

/** ffmpeg args that join [video] and [audio] (local files only) into [out] (Matroska, stream copy). */
internal fun muxArgs(video: String, audio: String, out: String): List<String> = listOf("-hide_banner", "-nostdin", "-y") + LOCAL_INPUT + listOf("-i", video) + LOCAL_INPUT + listOf("-i", audio) + listOf("-map", "0:v:0", "-map", "1:a:0", "-c", "copy", "-f", "matroska", out)

internal data class ProbedStream(val index: Int, val type: String, val height: Int?, val bitrate: Long?)

/** ffprobe args (network inputs only) listing the streams of [url] as `[STREAM]` blocks of key=value lines. */
internal fun probeArgs(url: String): List<String> = listOf("-v", "error") + NETWORK_INPUT + listOf("-show_entries", "stream=index,codec_type,height,bit_rate", "-of", "default", "-i", url)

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
internal fun manifestArgs(url: String, indexes: List<Int>, out: String): List<String> = listOf("-hide_banner", "-nostdin", "-y") + NETWORK_INPUT + listOf("-i", url) +
    indexes.flatMap { listOf("-map", "0:$it") } + listOf("-c", "copy", "-f", "matroska", "-progress", "pipe:1", "-nostats", out)

/** The byte count of a `-progress` line ("total_size=12345"), else null. */
internal fun progressBytes(line: String): Long? = if (line.startsWith("total_size=")) line.substringAfter('=').trim().toLongOrNull() else null
