package io.gitlab.marcosfariasdev.tyba.desktop.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestStream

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

// why: FFmpeg 7.1.1 and later refuse an HLS segment that is not named as media (.ts, .m4s), and sites name theirs as images, which the player
// takes (mpv sets this for HLS). The whitelists above still hold. Only once FFmpeg refused: an older one stops at the option, and so does DASH
private fun networkInput(anySegmentName: Boolean) = NETWORK_INPUT + if (anySegmentName) listOf("-extension_picky", "0") else emptyList()

/** Whether [error], from ffprobe, refuses an HLS playlist for how its segments are named. */
internal fun refusesSegmentNames(error: String): Boolean = "allowed_segment_extensions" in error || "mismatches allowed extensions" in error

/** ffmpeg args that join [video] and [audio] (local files only) into [out] (Matroska, stream copy). */
internal fun muxArgs(video: String, audio: String, out: String): List<String> = listOf("-hide_banner", "-nostdin", "-y") + LOCAL_INPUT + listOf("-i", video) + LOCAL_INPUT + listOf("-i", audio) + listOf("-map", "0:v:0", "-map", "1:a:0", "-c", "copy", "-f", "matroska", out)

/** ffprobe args (network inputs only) listing the streams of [url] as `[STREAM]` blocks of key=value lines, its programs with the indexes of their streams in `[PROGRAM]` blocks, and its format in a `[FORMAT]` block. */
internal fun probeArgs(url: String, anySegmentName: Boolean = false): List<String> = listOf("-v", "error") + networkInput(anySegmentName) + listOf("-show_entries", "stream=index,codec_type,height,bit_rate:program=program_id:program_stream=index:format=format_name", "-of", "default", "-i", url)

/** Parses ffprobe's default writer output ("[STREAM]", "index=0", "codec_type=video", "height=1080", "bit_rate=N/A", "[/STREAM]"). */
internal fun parseProbe(output: String): List<ManifestStream> {
    val out = mutableListOf<ManifestStream>()
    val programs = mutableMapOf<Int, MutableSet<Int>>()
    val kv = mutableMapOf<String, String>()
    var inStream = false
    var inProgram = false
    var program: Int? = null
    for (line in output.lineSequence().map { it.trim() }) {
        when {
            line == "[PROGRAM]" -> {
                inProgram = true
                program = null
            }

            line == "[/PROGRAM]" -> inProgram = false

            line == "[STREAM]" -> {
                kv.clear()
                inStream = true
            }

            line == "[/STREAM]" -> {
                if (inStream) {
                    val index = kv["index"]?.toIntOrNull()
                    // why: a program lists its streams by index alone, and each stream comes again after the programs
                    if (inProgram) {
                        val id = program
                        if (index != null && id != null) programs.getOrPut(index) { mutableSetOf() } += id
                    } else if (index != null) {
                        out += ManifestStream(index, kv["codec_type"] ?: "", kv["height"]?.toIntOrNull(), kv["bit_rate"]?.toLongOrNull())
                    }
                }
                inStream = false
            }

            inStream && '=' in line -> kv[line.substringBefore('=')] = line.substringAfter('=')

            inProgram && line.startsWith("program_id=") -> program = line.substringAfter('=').toIntOrNull()
        }
    }
    return out.map { it.copy(programs = programs[it.index].orEmpty()) }
}

/** Whether ffprobe's [output] names a DASH manifest. */
internal fun isDash(output: String): Boolean = output.lineSequence().any { it.trim() == "format_name=dash" }

/**
 * ffmpeg args that save [url] (HLS/DASH) into [out] (Matroska, stream copy), mapping [indexes], progress as key=value on stdout. [apart]: with an
 * input for each of them, which reads only that stream. [anySegmentName]: with segments of an HLS playlist taken whatever their names.
 */
// why: ffmpeg ends a DASH input with the first track that ends, so in one input a track that ends early cuts the others off
internal fun manifestArgs(url: String, indexes: List<Int>, out: String, apart: Boolean = false, anySegmentName: Boolean = false): List<String> = listOf("-hide_banner", "-nostdin", "-y") +
    List(if (apart) indexes.size else 1) { networkInput(anySegmentName) + listOf("-i", url) }.flatten() +
    indexes.flatMapIndexed { input, index -> listOf("-map", "${if (apart) input else 0}:$index") } + listOf("-c", "copy", "-f", "matroska", "-progress", "pipe:1", "-nostats", out)

/** The byte count of a `-progress` line ("total_size=12345"), else null. */
internal fun progressBytes(line: String): Long? = if (line.startsWith("total_size=")) line.substringAfter('=').trim().toLongOrNull() else null
