package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRequestHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.fileUriPath
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl

// why: googlevideo.com answers 403 to open-ended Range requests (mpv's default) and only serves bounded chunks. The desktop asks its curl for them
private const val CHUNK_BYTES = 10_485_760

// why: a playlist from a server names further addresses. FFmpeg opens nothing for a scheme that is not here, a redirect included, and its
// `http` goes through the proxy of the load, which adds the TLS (TlsBridge). `https` cannot be here: it needs `tls` and `httpproxy`, and a
// playlist may name `httpproxy` too, which FFmpeg dials directly. `tcp` is what `http` reaches the proxy with; no format below opens it for a playlist
private const val PROTOCOLS = "http,tcp,crypto,data"

// why: FFmpeg's RTSP, RTP and SDP readers are formats, not protocols: they open sockets of their own past the proxy, so only formats that
// read through a protocol are here
private const val FORMATS = "aac,ac3,aiff,amr,ape,asf,ass,av1,avi,caf,dash,eac3,flac,flv,h264,hevc,hls,live_flv,loas,m4v,matroska,mov,mp3," +
    "mpeg,mpegts,mpegvideo,ogg,rm,srt,vc1,wav,webvtt"

// why: port 9 answers nobody, so an address that mpv opens before a load named its proxy fails instead of going out directly
private const val NO_PROXY_YET = "http://127.0.0.1:9"
private const val PREVIEW_WIDTH = 256
internal const val NETWORK_TIMEOUT_SECONDS = 20

/** The options a libmpv that lives in the app starts with: every connection waits for the proxy of a load. The platform adds its video and audio outputs. */
public fun mpvOptions(): Map<String, String> = mapOf(
    "config" to "no",
    "terminal" to "no",
    // why: the app draws its own controls; mpv's OSD otherwise paints its progress bar into the video on every seek
    "osd-level" to "0",
    "osd-bar" to "no",
    "input-default-bindings" to "no",
    "cache" to "yes",
    // why: mpv's defaults (150 MiB ahead, 150 MiB back) per stream add up on a long session; these hold buffering steady for a remote stream (#8)
    "demuxer-max-bytes" to "${64L * 1024 * 1024}",
    "demuxer-max-back-bytes" to "${16L * 1024 * 1024}",
    "keep-open" to "yes",
    // why: mpv waits 60 s by default for a server that sends nothing
    "network-timeout" to "$NETWORK_TIMEOUT_SECONDS",
    "screenshot-format" to "png",
    "volume-max" to "200",
    "http-proxy" to NO_PROXY_YET,
    "stream-lavf-o" to "request_size=$CHUNK_BYTES,protocol_whitelist=[$PROTOCOLS]",
    "demuxer-lavf-o" to demuxerOptions(),
)

/**
 * What a libmpv that draws with OpenGL ES adds. ES takes the chroma of a hardware decoded frame only as luminance and alpha, and mpv's
 * separable scalers, lanczos by default, keep its first two channels, the first one twice: the picture turns green and magenta (#2255).
 * The bilinear one samples the planes where mpv reads alpha as the second channel.
 */
public fun openGlEsOptions(): Map<String, String> = mapOf("cscale" to "bilinear")

/** The options of a [PreviewMpv]: small pictures of local clips, with no connection anywhere, no sound and little memory. */
public fun previewOptions(): Map<String, String> = mapOf(
    "config" to "no",
    "terminal" to "no",
    "vo" to "null",
    "ao" to "null",
    "audio" to "no",
    "sid" to "no",
    "pause" to "yes",
    "idle" to "yes",
    "cache" to "no",
    "osd-level" to "0",
    "http-proxy" to NO_PROXY_YET,
    "stream-lavf-o" to "protocol_whitelist=[file]",
    "hwdec" to "no",
    // why: a keyframe decoded fast and small is enough for a preview; one thread keeps the decoder's frame pool small
    "vd-lavc-threads" to "1",
    "vd-lavc-fast" to "yes",
    "vd-lavc-skiploopfilter" to "all",
    "vf" to "scale=w=$PREVIEW_WIDTH:h=-2",
    "sws-scaler" to "fast-bilinear",
    "demuxer-max-bytes" to "${4L * 1024 * 1024}",
    "demuxer-max-back-bytes" to "0",
)

/** The `demuxer-lavf-o` value: the formats FFmpeg may read, and how many segments before the edge a live playlist opens ([liveBack]). */
internal fun demuxerOptions(liveBack: Int? = null): String = "format_whitelist=[$FORMATS]" + liveBack?.let { ",live_start_index=-$it" }.orEmpty()

private val LOCAL = Regex("^(?:/|file:/)", RegexOption.IGNORE_CASE)

/** Whether [url] is a file of this device: a path or a `file:` URI. */
internal fun isLocal(url: String): Boolean = LOCAL.containsMatchIn(url)

/** [url] as mpv opens it: [withoutTls], and a file URI as its path, since one with one slash, as the downloads store it, is a relative file name to mpv. */
internal fun playable(url: String): String = if (url.startsWith("file:", ignoreCase = true)) fileUriPath(url) else withoutTls(url)

// why: a file URI that names a host or has a query is no file here, and reading it as a path throws
private fun isFile(url: String): Boolean = isLocal(url) && runCatchingExceptions { playable(url) }.isSuccess

/**
 * Why a player whose connections all go through [TlsBridge] cannot play [source] by the app's rules; null when it can.
 * A session's cookies must be chosen anew for every address, which that bridge does not do.
 */
public fun routedRefusal(source: MediaSource): String? {
    val urls = listOf(source.url) + listOfNotNull(source.audioUrl) + source.subtitles.map { it.url }
    return when {
        source.headers is ExtensionRequestHeaders -> "This source plays through its signed-in web session, which the player here cannot use yet"
        urls.all { isFile(it) || it.startsWith("https://", ignoreCase = true) } -> null
        urls.any { isWebUrl(it) && !it.startsWith("https://", ignoreCase = true) } -> "This stream is not encrypted (http), and only https plays here"
        else -> "This address cannot be played here"
    }
}
