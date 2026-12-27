@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import cnames.structs.mpv_handle
import cnames.structs.mpv_render_context
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_API_TYPE
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_BLOCK_FOR_TARGET_TIME
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_INVALID
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_SKIP_RENDERING
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_UPDATE_FRAME
import com.guyuuan.kmp.mpv.mpv.mpv_render_context_create
import com.guyuuan.kmp.mpv.mpv.mpv_render_context_free
import com.guyuuan.kmp.mpv.mpv.mpv_render_context_render
import com.guyuuan.kmp.mpv.mpv.mpv_render_context_report_swap
import com.guyuuan.kmp.mpv.mpv.mpv_render_context_set_update_callback
import com.guyuuan.kmp.mpv.mpv.mpv_render_context_update
import com.guyuuan.kmp.mpv.mpv.mpv_render_param
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.cstr
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.value

/**
 * mpv's render API of the kind [api], for the queue that draws with it; mpv takes one at a time. [onFrame] says that a frame may be ready,
 * from mpv's own threads, which allow no call into mpv.
 */
internal class MpvRender(handle: CPointer<mpv_handle>, api: String, setUp: MemScope.() -> List<Pair<UInt, COpaquePointer>> = { emptyList() }, onFrame: () -> Unit) {
    private val self = StableRef.create(onFrame)
    private val context: CPointer<mpv_render_context>

    init {
        context = memScoped {
            val made = alloc<CPointerVar<mpv_render_context>>()
            val code = mpv_render_context_create(made.ptr, handle, params(listOf(MPV_RENDER_PARAM_API_TYPE to api.cstr.ptr) + setUp()))
            if (code < 0) self.dispose()
            check(code >= 0) { "libmpv cannot draw here ($code)" }
            checkNotNull(made.value)
        }
        mpv_render_context_set_update_callback(context, staticCFunction { me -> me?.asStableRef<() -> Unit>()?.get()?.invoke() }, self.asCPointer())
    }

    /** Whether mpv has a frame that was not drawn. */
    fun ready(): Boolean = (mpv_render_context_update(context) and MPV_RENDER_UPDATE_FRAME.toULong()) != 0uL

    /** Draws the newest frame on [target]; false when mpv cannot. [shown] comes after it. */
    fun MemScope.draw(vararg target: Pair<UInt, COpaquePointer>): Boolean = // why: waiting for the frame's time here would hold back the main thread, which waits for this queue on a resize
        mpv_render_context_render(context, params(target.toList() + (MPV_RENDER_PARAM_BLOCK_FOR_TARGET_TIME to flag(false)))) >= 0

    /** Tells mpv that the drawn frame is on the screen. */
    fun shown() = mpv_render_context_report_swap(context)

    // why: mpv waits for every frame to be taken, seen or not
    fun skip(): Unit = memScoped { draw(MPV_RENDER_PARAM_SKIP_RENDERING to flag(true)) }

    /** Ends it; mpv drops the picture it still has. */
    fun close() {
        mpv_render_context_set_update_callback(context, null, null)
        mpv_render_context_free(context)
        self.dispose()
    }
}

internal fun MemScope.flag(on: Boolean): COpaquePointer = alloc<IntVar>().also { it.value = if (on) 1 else 0 }.ptr

/** [entries] as mpv reads them: up to an entry of type 0. */
private fun MemScope.params(entries: List<Pair<UInt, COpaquePointer>>): CPointer<mpv_render_param> {
    val params = allocArray<mpv_render_param>(entries.size + 1)
    entries.forEachIndexed { i, (type, data) ->
        params[i].type = type
        params[i].data = data
    }
    params[entries.size].type = MPV_RENDER_PARAM_INVALID
    params[entries.size].data = null
    return params
}
