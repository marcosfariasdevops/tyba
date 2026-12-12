package io.gitlab.marcosfariasdev.tyba.desktop.player

import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import java.io.File

/** An mpv event: its id and, for an end-file event, the reason the file ended. */
internal data class MpvEvent(val id: Int, val endReason: Int? = null)

/** The libmpv client calls of one handle that [LibMpvPreviewDecoder] makes; tests replace it. */
internal interface PreviewMpv {
    /** Creates and initializes the handle with [options]; false when libmpv is missing or refuses them. */
    fun open(options: Map<String, String>): Boolean

    /** Runs an input command; false when mpv rejects it. */
    fun command(c: String): Boolean

    /** The next event within [timeoutSeconds]; id [MPV_EVENT_NONE] when none came. */
    fun nextEvent(timeoutSeconds: Double): MpvEvent

    fun close()
}

internal const val MPV_EVENT_NONE = 0
internal const val MPV_EVENT_END_FILE = 7
internal const val MPV_EVENT_PLAYBACK_RESTART = 21
internal const val MPV_END_FILE_ERROR = 4

/** [PreviewMpv] over libmpv through JNA. */
internal class JnaPreviewMpv : PreviewMpv {
    // why: mpv_kmp keeps its binding internal; every package points jna.library.path at the libmpv it loads (mpv-2.dll on Windows)
    private val lib by lazy { listOf("mpv", "mpv-2").firstNotNullOfOrNull { runCatching { NativeLibrary.getInstance(it) }.getOrNull() } }
    private var handle: Pointer? = null

    private fun call(name: String, vararg args: Any): Int = checkNotNull(lib).getFunction(name).invokeInt(args)

    override fun open(options: Map<String, String>): Boolean {
        val h = lib?.getFunction("mpv_create")?.invokePointer(emptyArray()) ?: return false
        options.forEach { (k, v) -> call("mpv_set_option_string", h, k, v) }
        if (call("mpv_initialize", h) < 0) {
            call("mpv_terminate_destroy", h)
            return false
        }
        handle = h
        return true
    }

    override fun command(c: String): Boolean = handle?.let { call("mpv_command_string", it, c) >= 0 } ?: false

    override fun nextEvent(timeoutSeconds: Double): MpvEvent {
        val h = handle ?: return MpvEvent(MPV_EVENT_NONE)
        val event = checkNotNull(lib).getFunction("mpv_wait_event").invokePointer(arrayOf(h, timeoutSeconds))
        val id = event.getInt(0)
        // why: mpv_event is {int event_id; int error; uint64 reply_userdata; void *data}, and mpv_event_end_file starts with its int reason
        return MpvEvent(id, if (id == MPV_EVENT_END_FILE) event.getPointer(EVENT_DATA_OFFSET)?.getInt(0) else null)
    }

    override fun close() {
        handle?.let { call("mpv_terminate_destroy", it) }
        handle = null
    }

    private companion object {
        const val EVENT_DATA_OFFSET = 16L
    }
}

/**
 * A second, hidden libmpv that only opens the local clips [MpvFrames] cuts from the playing mpv's cache (docs/player.md): no video output,
 * no audio, frames scaled to [PREVIEW_WIDTH] px before the screenshot. Opened on first use; one call at a time.
 */
internal class LibMpvPreviewDecoder(private val mpv: PreviewMpv = JnaPreviewMpv(), private val nanoTime: () -> Long = System::nanoTime) :
    PreviewDecoder,
    AutoCloseable {
    private var opened = false

    // why: creating and initializing the handle (and loading libmpv's decoders) is most of a first frame's wait
    override fun warm() {
        if (!opened) opened = mpv.open(OPTIONS)
    }

    override fun firstFrame(video: File, out: File): Boolean {
        warm()
        if (!opened) return false
        drain()
        if (!mpv.command("loadfile ${quoted(video.path)}")) return false
        val shot = firstPicture() && mpv.command("screenshot-to-file ${quoted(out.path)} video")
        // why: stopping frees the decoder and its frames between hovers (85 MB resident while a 1080p clip stays open, 25 MB after a stop)
        mpv.command("stop")
        return shot
    }

    // why: the previous clip's stop leaves its end-file event queued
    private fun drain() {
        while (mpv.nextEvent(0.0).id != MPV_EVENT_NONE) continue
    }

    // why: paused, mpv decodes the first picture and then reports the playback restart; a clip with no picture ends with an error instead
    private fun firstPicture(): Boolean {
        val deadline = nanoTime() + TIMEOUT_NANOS
        while (nanoTime() < deadline) {
            val event = mpv.nextEvent(WAIT_SECONDS)
            if (event.id == MPV_EVENT_PLAYBACK_RESTART) return true
            if (event.id == MPV_EVENT_END_FILE && event.endReason == MPV_END_FILE_ERROR) return false
        }
        return false
    }

    override fun close() {
        if (opened) mpv.close()
        opened = false
    }

    private companion object {
        const val PREVIEW_WIDTH = 256
        val OPTIONS = mapOf(
            "config" to "no",
            "terminal" to "no",
            "load-scripts" to "no",
            "vo" to "null",
            "ao" to "null",
            "audio" to "no",
            "sid" to "no",
            "pause" to "yes",
            "idle" to "yes",
            "cache" to "no",
            "osd-level" to "0",
            "hwdec" to "no",
            // why: a keyframe decoded fast and small is enough for a preview; one thread keeps the decoder's frame pool small
            "vd-lavc-threads" to "1",
            "vd-lavc-fast" to "yes",
            "vd-lavc-skiploopfilter" to "all",
            "vf" to "scale=w=$PREVIEW_WIDTH:h=-2",
            "sws-scaler" to "fast-bilinear",
            "screenshot-format" to "jpg",
            "screenshot-jpeg-quality" to "80",
            "demuxer-max-bytes" to "${4 * 1024 * 1024}",
            "demuxer-max-back-bytes" to "0",
        )
        const val WAIT_SECONDS = 0.05
        const val TIMEOUT_NANOS = 1_000_000_000L
    }
}
