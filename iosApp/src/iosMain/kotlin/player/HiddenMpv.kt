@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import cnames.structs.mpv_handle
import com.guyuuan.kmp.mpv.mpv.MPV_END_FILE_REASON_ERROR
import com.guyuuan.kmp.mpv.mpv.MPV_EVENT_END_FILE
import com.guyuuan.kmp.mpv.mpv.MPV_EVENT_NONE
import com.guyuuan.kmp.mpv.mpv.MPV_EVENT_PLAYBACK_RESTART
import com.guyuuan.kmp.mpv.mpv.mpv_command_string
import com.guyuuan.kmp.mpv.mpv.mpv_create
import com.guyuuan.kmp.mpv.mpv.mpv_event
import com.guyuuan.kmp.mpv.mpv.mpv_event_end_file
import com.guyuuan.kmp.mpv.mpv.mpv_initialize
import com.guyuuan.kmp.mpv.mpv.mpv_set_option_string
import com.guyuuan.kmp.mpv.mpv.mpv_terminate_destroy
import com.guyuuan.kmp.mpv.mpv.mpv_wait_event
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.PreviewEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.PreviewMpv
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.RawPicture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.previewOptions
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.pointed
import kotlinx.cinterop.reinterpret
import kotlin.time.Duration
import kotlin.time.DurationUnit

/** A second libmpv with no screen and no sound, so it may also run while the app is away. For one thread at a time. */
internal class HiddenMpv : PreviewMpv {
    private val handle: CPointer<mpv_handle>? by lazy(LazyThreadSafetyMode.NONE) {
        mpv_create()?.let { made ->
            val runs = previewOptions().all { (name, value) -> mpv_set_option_string(made, name, value) >= 0 } && mpv_initialize(made) >= 0
            if (!runs) mpv_terminate_destroy(made)
            made.takeIf { runs }
        }
    }

    override fun start(): Boolean = handle != null

    override fun load(path: String) {
        handle?.open(path)
    }

    override fun next(wait: Duration): PreviewEvent {
        val event = handle?.let { mpv_wait_event(it, wait.toDouble(DurationUnit.SECONDS)) }?.pointed ?: return PreviewEvent.NONE
        return when (event.event_id) {
            MPV_EVENT_NONE -> PreviewEvent.NONE

            // why: paused, mpv decodes the first picture and then reports the restart
            MPV_EVENT_PLAYBACK_RESTART -> PreviewEvent.PICTURE

            MPV_EVENT_END_FILE -> if (event.failed()) PreviewEvent.FAILED else PreviewEvent.OTHER

            else -> PreviewEvent.OTHER
        }
    }

    private fun mpv_event.failed() = data?.reinterpret<mpv_event_end_file>()?.pointed?.reason == MPV_END_FILE_REASON_ERROR

    override fun picture(): RawPicture? = handle?.picture()

    override fun stop() {
        mpv_command_string(handle ?: return, "stop")
    }
}
