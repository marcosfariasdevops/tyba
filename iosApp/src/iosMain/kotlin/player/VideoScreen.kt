@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import cnames.structs.mpv_handle
import cnames.structs.mpv_render_context
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_API_TYPE_OPENGL
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_API_TYPE
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_BLOCK_FOR_TARGET_TIME
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_FLIP_Y
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_INVALID
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_OPENGL_FBO
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_OPENGL_INIT_PARAMS
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_SKIP_RENDERING
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_UPDATE_FRAME
import com.guyuuan.kmp.mpv.mpv.mpv_opengl_fbo
import com.guyuuan.kmp.mpv.mpv.mpv_opengl_init_params
import com.guyuuan.kmp.mpv.mpv.mpv_render_context_create
import com.guyuuan.kmp.mpv.mpv.mpv_render_context_free
import com.guyuuan.kmp.mpv.mpv.mpv_render_context_render
import com.guyuuan.kmp.mpv.mpv.mpv_render_context_report_swap
import com.guyuuan.kmp.mpv.mpv.mpv_render_context_set_update_callback
import com.guyuuan.kmp.mpv.mpv.mpv_render_context_update
import com.guyuuan.kmp.mpv.mpv.mpv_render_param
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.cstr
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import platform.EAGL.EAGLContext
import platform.EAGL.kEAGLRenderingAPIOpenGLES3
import platform.EAGL.presentRenderbuffer
import platform.EAGL.renderbufferStorage
import platform.QuartzCore.CAEAGLLayer
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create
import platform.darwin.dispatch_sync
import platform.gles3.GL_COLOR_ATTACHMENT0
import platform.gles3.GL_FRAMEBUFFER
import platform.gles3.GL_RENDERBUFFER
import platform.gles3.GL_RENDERBUFFER_HEIGHT
import platform.gles3.GL_RENDERBUFFER_WIDTH
import platform.gles3.glBindFramebuffer
import platform.gles3.glBindRenderbuffer
import platform.gles3.glFinish
import platform.gles3.glFramebufferRenderbuffer
import platform.gles3.glGenFramebuffers
import platform.gles3.glGenRenderbuffers
import platform.gles3.glGetRenderbufferParameteriv
import platform.posix.RTLD_DEFAULT
import platform.posix.dlsym
import kotlin.concurrent.Volatile

/**
 * Draws mpv's picture with OpenGL ES through its render API, on a queue of its own: mpv says when a frame is ready, and the queue draws it
 * into the layer of [view]. Only the queue touches the GL context, so stopping it is waiting for the queue.
 */
internal class VideoScreen(handle: CPointer<mpv_handle>) {
    private val self = StableRef.create(this)
    private val queue = dispatch_queue_create("tyba.video", null)
    private val gl: EAGLContext
    private var render: CPointer<mpv_render_context>? = null
    private var framebuffer = 0u
    private var renderbuffer = 0u
    private var width = 0
    private var height = 0
    private var hidden = false

    /** How many frames reached the layer. */
    @Volatile var drawn = 0
        private set

    /** The one view the picture is on; the main thread makes it and moves it between the places that show the player. */
    val view: PictureView by lazy { PictureView(::resize) }

    init {
        // why: the app links OpenGL ES weakly, since Apple deprecated it: an iOS without it still runs the rest of the app
        check(dlsym(RTLD_DEFAULT, "glGenFramebuffers") != null) { "This iOS has no OpenGL ES, which the player draws with" }
        gl = checkNotNull(runCatching { EAGLContext(kEAGLRenderingAPIOpenGLES3) }.getOrNull()) { "The player got no OpenGL ES context" }
        var failure: String? = null
        dispatch_sync(queue) { failure = open(handle) }
        failure?.let(::error)
    }

    /** Makes the framebuffer and mpv's renderer; what went wrong, or null. */
    private fun open(handle: CPointer<mpv_handle>): String? = memScoped {
        if (!EAGLContext.setCurrentContext(gl)) return "The player cannot use its OpenGL ES context"
        val name = alloc<UIntVar>()
        glGenFramebuffers(1, name.ptr)
        framebuffer = name.value
        glGenRenderbuffers(1, name.ptr)
        renderbuffer = name.value
        val symbols = alloc<mpv_opengl_init_params>()
        symbols.get_proc_address = staticCFunction { _, symbol -> dlsym(RTLD_DEFAULT, symbol?.toKString()) }
        symbols.get_proc_address_ctx = null
        val context = alloc<CPointerVar<mpv_render_context>>()
        val code = mpv_render_context_create(
            context.ptr,
            handle,
            params(MPV_RENDER_PARAM_API_TYPE to MPV_RENDER_API_TYPE_OPENGL.cstr.ptr, MPV_RENDER_PARAM_OPENGL_INIT_PARAMS to symbols.ptr),
        )
        if (code < 0) return "libmpv cannot draw here ($code)"
        render = context.value
        mpv_render_context_set_update_callback(render, staticCFunction { me -> me?.asStableRef<VideoScreen>()?.get()?.wake() }, self.asCPointer())
        null
    }

    /** [entries] as mpv reads them: up to an entry of type 0. */
    private fun MemScope.params(vararg entries: Pair<UInt, COpaquePointer>): CPointer<mpv_render_param> {
        val params = allocArray<mpv_render_param>(entries.size + 1)
        entries.forEachIndexed { i, (type, data) ->
            params[i].type = type
            params[i].data = data
        }
        params[entries.size].type = MPV_RENDER_PARAM_INVALID
        params[entries.size].data = null
        return params
    }

    // why: mpv calls this from its own threads and allows no call into it from there
    private fun wake() = dispatch_async(queue) { draw(always = false) }

    /** Draws the frame mpv has ready, or with [always] the last one again. Runs on [queue]. */
    private fun draw(always: Boolean) {
        val render = render ?: return
        // why: iOS ends an app that uses the GPU in the background
        if (hidden) return
        val ready = (mpv_render_context_update(render) and MPV_RENDER_UPDATE_FRAME.toULong()) != 0uL
        if (!ready && !always) return
        EAGLContext.setCurrentContext(gl)
        if (width == 0 || height == 0) return skip(render)
        glBindFramebuffer(GL_FRAMEBUFFER.toUInt(), framebuffer)
        memScoped {
            val target = alloc<mpv_opengl_fbo>()
            target.fbo = framebuffer.toInt()
            target.w = width
            target.h = height
            target.internal_format = 0
            // why: waiting for the frame's time here would hold back the main thread, which waits for this queue on a resize
            mpv_render_context_render(
                render,
                params(MPV_RENDER_PARAM_OPENGL_FBO to target.ptr, MPV_RENDER_PARAM_FLIP_Y to flag(true), MPV_RENDER_PARAM_BLOCK_FOR_TARGET_TIME to flag(false)),
            )
        }
        glBindRenderbuffer(GL_RENDERBUFFER.toUInt(), renderbuffer)
        gl.presentRenderbuffer(GL_RENDERBUFFER.toULong())
        mpv_render_context_report_swap(render)
        drawn++
    }

    // why: mpv waits for every frame to be taken, seen or not
    private fun skip(render: CPointer<mpv_render_context>): Unit = memScoped {
        mpv_render_context_render(render, params(MPV_RENDER_PARAM_SKIP_RENDERING to flag(true), MPV_RENDER_PARAM_BLOCK_FOR_TARGET_TIME to flag(false)))
    }

    private fun MemScope.flag(on: Boolean): COpaquePointer = alloc<IntVar>().also { it.value = if (on) 1 else 0 }.ptr

    /** Fits the framebuffer to [layer], or to nothing when it is null: the view is not on a screen. Called on the main thread. */
    private fun resize(layer: CAEAGLLayer?) = dispatch_sync(queue) {
        if (layer == null) {
            width = 0
            height = 0
        } else if (!hidden) {
            EAGLContext.setCurrentContext(gl)
            glBindFramebuffer(GL_FRAMEBUFFER.toUInt(), framebuffer)
            glBindRenderbuffer(GL_RENDERBUFFER.toUInt(), renderbuffer)
            val fits = gl.renderbufferStorage(GL_RENDERBUFFER.toULong(), fromDrawable = layer)
            glFramebufferRenderbuffer(GL_FRAMEBUFFER.toUInt(), GL_COLOR_ATTACHMENT0.toUInt(), GL_RENDERBUFFER.toUInt(), renderbuffer)
            width = if (fits) measured(GL_RENDERBUFFER_WIDTH) else 0
            height = if (fits) measured(GL_RENDERBUFFER_HEIGHT) else 0
            draw(always = true)
        }
    }

    private fun measured(side: Int): Int = memScoped {
        val pixels = alloc<IntVar>()
        glGetRenderbufferParameteriv(GL_RENDERBUFFER.toUInt(), side.toUInt(), pixels.ptr)
        pixels.value
    }

    /** Ends all drawing before it returns, for the background. */
    fun hide() = dispatch_sync(queue) {
        if (!hidden) {
            hidden = true
            EAGLContext.setCurrentContext(gl)
            glFinish()
        }
    }

    /** Draws again; called on the main thread. */
    fun show() {
        dispatch_sync(queue) { hidden = false }
        view.fit()
    }

    fun close() = dispatch_sync(queue) {
        EAGLContext.setCurrentContext(gl)
        mpv_render_context_set_update_callback(render, null, null)
        mpv_render_context_free(render)
        render = null
    }
}
