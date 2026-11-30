package io.gitlab.marcosfariasdev.tyba.desktop.player

import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import java.io.File

/**
 * A second, hidden libmpv that only opens the local clips [MpvFrames] cuts from the playing mpv's cache (ADR 0132): no video output,
 * no audio, frames scaled to [PREVIEW_WIDTH] px before the screenshot. Created on first use; one call at a time.
 */
internal class LibMpvPreviewDecoder :
    PreviewDecoder,
    AutoCloseable {
    // why: mpv_kmp keeps its binding internal; every package points jna.library.path at the libmpv it loads (mpv-2.dll on Windows)
    private val lib by lazy { listOf("mpv", "mpv-2").firstNotNullOfOrNull { runCatching { NativeLibrary.getInstance(it) }.getOrNull() } }
    private var handle: Pointer? = null

    private fun call(name: String, vararg args: Any): Int = checkNotNull(lib).getFunction(name).invokeInt(args)
    private fun event(h: Pointer, timeoutSeconds: Double): Pointer = checkNotNull(lib).getFunction("mpv_wait_event").invokePointer(arrayOf(h, timeoutSeconds))

    private fun open(): Pointer? {
        handle?.let { return it }
        val h = lib?.getFunction("mpv_create")?.invokePointer(emptyArray()) ?: return null
        OPTIONS.forEach { (k, v) -> call("mpv_set_option_string", h, k, v) }
        if (call("mpv_initialize", h) < 0) {
            call("mpv_terminate_destroy", h)
            return null
        }
        handle = h
        return h
    }

    override fun firstFrame(video: File, out: File): Boolean {
        val h = open() ?: return false
        drain(h)
        if (call("mpv_command_string", h, "loadfile ${quoted(video.path)}") < 0) return false
        val shot = firstPicture(h) && call("mpv_command_string", h, "screenshot-to-file ${quoted(out.path)} video") >= 0
        // why: stopping frees the decoder and its frames between hovers (85 MB resident while a 1080p clip stays open, 25 MB after a stop)
        call("mpv_command_string", h, "stop")
        return shot
    }

    private fun drain(h: Pointer) {
        var id: Int
        do {
            id = event(h, 0.0).getInt(0)
        } while (id != EVENT_NONE)
    }

    // why: paused, mpv decodes the first picture and then reports the playback restart; a clip with no picture ends with an error instead
    private fun firstPicture(h: Pointer): Boolean {
        val deadline = System.nanoTime() + TIMEOUT_NANOS
        while (System.nanoTime() < deadline) {
            val event = event(h, WAIT_SECONDS)
            when (event.getInt(0)) {
                EVENT_PLAYBACK_RESTART -> return true
                EVENT_END_FILE -> if (event.getPointer(EVENT_DATA_OFFSET)?.getInt(0) == END_FILE_ERROR) return false
            }
        }
        return false
    }

    override fun close() {
        handle?.let { call("mpv_terminate_destroy", it) }
        handle = null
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
        const val EVENT_NONE = 0
        const val EVENT_END_FILE = 7
        const val EVENT_PLAYBACK_RESTART = 21

        // why: mpv_event is {int event_id; int error; uint64 reply_userdata; void *data}, and mpv_event_end_file starts with its int reason
        const val EVENT_DATA_OFFSET = 16L
        const val END_FILE_ERROR = 4
        const val WAIT_SECONDS = 0.05
        const val TIMEOUT_NANOS = 1_000_000_000L
    }
}
