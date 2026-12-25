@file:OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import cnames.structs.mpv_handle
import com.guyuuan.kmp.mpv.mpv.MPV_EVENT_LOG_MESSAGE
import com.guyuuan.kmp.mpv.mpv.MPV_EVENT_NONE
import com.guyuuan.kmp.mpv.mpv.MPV_FORMAT_BYTE_ARRAY
import com.guyuuan.kmp.mpv.mpv.MPV_FORMAT_INT64
import com.guyuuan.kmp.mpv.mpv.MPV_FORMAT_NODE_MAP
import com.guyuuan.kmp.mpv.mpv.mpv_command
import com.guyuuan.kmp.mpv.mpv.mpv_command_ret
import com.guyuuan.kmp.mpv.mpv.mpv_command_string
import com.guyuuan.kmp.mpv.mpv.mpv_create
import com.guyuuan.kmp.mpv.mpv.mpv_error_string
import com.guyuuan.kmp.mpv.mpv.mpv_event_log_message
import com.guyuuan.kmp.mpv.mpv.mpv_free
import com.guyuuan.kmp.mpv.mpv.mpv_free_node_contents
import com.guyuuan.kmp.mpv.mpv.mpv_get_property_string
import com.guyuuan.kmp.mpv.mpv.mpv_initialize
import com.guyuuan.kmp.mpv.mpv.mpv_node
import com.guyuuan.kmp.mpv.mpv.mpv_request_log_messages
import com.guyuuan.kmp.mpv.mpv.mpv_set_option_string
import com.guyuuan.kmp.mpv.mpv.mpv_set_property_string
import com.guyuuan.kmp.mpv.mpv.mpv_set_wakeup_callback
import com.guyuuan.kmp.mpv.mpv.mpv_terminate_destroy
import com.guyuuan.kmp.mpv.mpv.mpv_wait_event
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.MpvPort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.RawPicture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.rawPicture
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.cstr
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create
import kotlin.experimental.ExperimentalNativeApi

/**
 * libmpv in the app's process, with its picture on a [VideoScreen] or a [FloatingScreen]. It starts with the first load, not with the app, on [options]; when it
 * cannot, [obstacle] says why and nothing plays.
 */
internal class LibMpv(private val options: () -> Map<String, String>) : MpvPort {
    private class Running(val handle: CPointer<mpv_handle>, val screen: VideoScreen, val floating: FloatingScreen)

    private val self = StableRef.create(this)
    private val log = dispatch_queue_create("tyba.mpv.log", null)
    private val running = lazy { runCatchingExceptions(::start) }
    private val handle: CPointer<mpv_handle>? get() = running.value.getOrNull()?.handle

    val started: Boolean get() = running.isInitialized()

    /** Why there is no player; null when it runs. Starts it. */
    val obstacle: String? get() = running.value.exceptionOrNull()?.let { it.message ?: "The player did not start" }

    /** Where the picture is drawn; null before the start or when it failed. */
    val screen: VideoScreen? get() = if (started) running.value.getOrNull()?.screen else null

    /** Where it is drawn for the picture-in-picture window. */
    val floating: FloatingScreen? get() = if (started) running.value.getOrNull()?.floating else null

    private fun start(): Running {
        val handle = checkNotNull(mpv_create()) { "libmpv did not start" }
        return try {
            // why: its messages name addresses, which may hold a signature, so only a debug build prints them
            if (Platform.isDebugBinary) {
                mpv_request_log_messages(handle, "warn")
                mpv_set_wakeup_callback(handle, staticCFunction { me -> me?.asStableRef<LibMpv>()?.get()?.printLog() }, self.asCPointer())
            }
            // why: an option this libmpv does not know could be one that keeps a connection on its route, so it does not start without it
            for ((name, value) in options()) checked("option $name", mpv_set_option_string(handle, name, value))
            checked("start", mpv_initialize(handle))
            Running(handle, VideoScreen(handle), FloatingScreen(handle))
        } catch (e: IllegalStateException) {
            mpv_set_wakeup_callback(handle, null, null)
            mpv_terminate_destroy(handle)
            throw e
        }
    }

    // why: mpv calls this from its own threads and allows no call into it from there
    private fun printLog() = dispatch_async(log) {
        val handle = handle ?: return@dispatch_async
        while (true) {
            val event = mpv_wait_event(handle, 0.0)?.pointed ?: break
            if (event.event_id == MPV_EVENT_NONE) break
            if (event.event_id != MPV_EVENT_LOG_MESSAGE) continue
            event.data?.reinterpret<mpv_event_log_message>()?.pointed?.run { print("mpv [${prefix?.toKString()}] ${text?.toKString()}") }
        }
    }

    override fun get(name: String): String? {
        if (!started) return null
        val value = mpv_get_property_string(handle ?: return null, name) ?: return null
        return value.toKString().also { mpv_free(value) }
    }

    override fun set(name: String, value: String) {
        report("set $name", mpv_set_property_string(handle ?: return, name, value))
    }

    override fun command(line: String) {
        report(line.substringBefore(' '), mpv_command_string(handle ?: return, line))
    }

    /** The frame that plays, as pixels and without subtitles; null when there is none. Waits for mpv to make it, so not on the main thread. */
    fun picture(): RawPicture? = if (started) handle?.picture() else null

    override fun load(path: String) {
        report("loadfile", (handle ?: return).open(path))
    }

    override fun stop() {
        if (started) command("stop")
    }

    override fun close() {
        if (!started) return
        val open = running.value.getOrNull() ?: return
        mpv_set_wakeup_callback(open.handle, null, null)
        open.screen.hide()
        open.floating.hide()
        mpv_terminate_destroy(open.handle)
    }

    private fun report(what: String, code: Int) {
        if (code < 0 && Platform.isDebugBinary) println("mpv $what: ${mpv_error_string(code)?.toKString()}")
    }

    private fun checked(what: String, code: Int) = check(code >= 0) { "libmpv refused its $what: ${mpv_error_string(code)?.toKString()}" }
}

/** Opens the file or address [path] in place of the loaded one; negative when mpv refuses. */
internal fun CPointer<mpv_handle>.open(path: String): Int = memScoped { mpv_command(this@open, allocArrayOf("loadfile".cstr.ptr, path.cstr.ptr, null)) }

/** The picture this mpv stands at, as pixels and without subtitles; null when there is none. */
internal fun CPointer<mpv_handle>.picture(): RawPicture? = memScoped {
    val result = alloc<mpv_node>()
    val asked = allocArrayOf("screenshot-raw".cstr.ptr, "video".cstr.ptr, "bgr0".cstr.ptr, null)
    if (mpv_command_ret(this@picture, asked, result.ptr) < 0) return null
    try {
        val answer = result.takeIf { it.format == MPV_FORMAT_NODE_MAP }?.u?.list?.pointed ?: return null
        val numbers = mutableMapOf<String, Long>()
        var data: ByteArray? = null
        for (i in 0 until answer.num) {
            val name = answer.keys?.get(i)?.toKString() ?: continue
            val value = answer.values?.get(i) ?: continue
            when (value.format) {
                MPV_FORMAT_INT64 -> numbers[name] = value.u.int64
                MPV_FORMAT_BYTE_ARRAY -> data = value.u.ba?.pointed?.run { this.data?.readBytes(size.toInt()) }
                else -> Unit
            }
        }
        rawPicture(numbers, data)
    } finally {
        mpv_free_node_contents(result.ptr)
    }
}
