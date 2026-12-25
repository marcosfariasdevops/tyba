@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import cnames.structs.mpv_handle
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_API_TYPE_OPENGL
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_FLIP_Y
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_OPENGL_FBO
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_OPENGL_INIT_PARAMS
import com.guyuuan.kmp.mpv.mpv.mpv_opengl_fbo
import com.guyuuan.kmp.mpv.mpv.mpv_opengl_init_params
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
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
internal class VideoScreen(private val handle: CPointer<mpv_handle>) {
    private val queue = dispatch_queue_create("tyba.video", null)
    private val gl: EAGLContext

    /** Null while the app is off the screen or the picture floats. */
    private var render: MpvRender? = null
    private var framebuffer = 0u
    private var renderbuffer = 0u
    private var width = 0
    private var height = 0

    /** How many frames reached the layer. */
    @Volatile var drawn = 0
        private set

    /** The one view the picture is on; the main thread makes it and moves it between the places that show the player. */
    val view: PictureView by lazy { PictureView(::resize) }

    init {
        // why: the app links OpenGL ES weakly, since Apple deprecated it: an iOS without it still runs the rest of the app
        check(dlsym(RTLD_DEFAULT, "glGenFramebuffers") != null) { "This iOS has no OpenGL ES, which the player draws with" }
        gl = checkNotNull(runCatching { EAGLContext(kEAGLRenderingAPIOpenGLES3) }.getOrNull()) { "The player got no OpenGL ES context" }
        var made = Result.success(Unit)
        dispatch_sync(queue) {
            made = runCatchingExceptions {
                buffers()
                open()
            }
        }
        made.getOrThrow()
    }

    private fun buffers() = memScoped {
        check(EAGLContext.setCurrentContext(gl)) { "The player cannot use its OpenGL ES context" }
        val name = alloc<UIntVar>()
        glGenFramebuffers(1, name.ptr)
        framebuffer = name.value
        glGenRenderbuffers(1, name.ptr)
        renderbuffer = name.value
    }

    /** Starts mpv's renderer. Runs on [queue]. */
    private fun open() {
        EAGLContext.setCurrentContext(gl)
        render = MpvRender(
            handle,
            MPV_RENDER_API_TYPE_OPENGL,
            setUp = {
                val symbols = alloc<mpv_opengl_init_params>()
                symbols.get_proc_address = staticCFunction { _, symbol -> dlsym(RTLD_DEFAULT, symbol?.toKString()) }
                symbols.get_proc_address_ctx = null
                listOf(MPV_RENDER_PARAM_OPENGL_INIT_PARAMS to symbols.ptr)
            },
        ) { dispatch_async(queue) { draw(always = false) } }
    }

    /** Draws the frame mpv has ready, or with [always] the last one again. Runs on [queue]. */
    private fun draw(always: Boolean) {
        val render = render ?: return
        if (!render.ready() && !always) return
        EAGLContext.setCurrentContext(gl)
        if (width == 0 || height == 0) return render.skip()
        glBindFramebuffer(GL_FRAMEBUFFER.toUInt(), framebuffer)
        memScoped {
            val target = alloc<mpv_opengl_fbo>()
            target.fbo = framebuffer.toInt()
            target.w = width
            target.h = height
            target.internal_format = 0
            with(render) { draw(MPV_RENDER_PARAM_OPENGL_FBO to target.ptr, MPV_RENDER_PARAM_FLIP_Y to flag(true)) }
        }
        glBindRenderbuffer(GL_RENDERBUFFER.toUInt(), renderbuffer)
        gl.presentRenderbuffer(GL_RENDERBUFFER.toULong())
        render.shown()
        drawn++
    }

    /** Fits the framebuffer to [layer], or to nothing when it is null: the view is not on a screen. Called on the main thread. */
    private fun resize(layer: CAEAGLLayer?) = dispatch_sync(queue) {
        if (layer == null) {
            width = 0
            height = 0
        } else if (render != null) {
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

    /** Ends all drawing before it returns, for the background, where iOS ends an app that uses the GPU, or for another renderer. */
    fun hide() = dispatch_sync(queue) {
        // why: the floating window opens and closes in the background too, where one call into OpenGL ES can end the app
        val open = render ?: return@dispatch_sync
        EAGLContext.setCurrentContext(gl)
        open.close()
        render = null
        glFinish()
    }

    /** Draws again, in the foreground and with no other renderer; called on the main thread. */
    fun show() {
        dispatch_sync(queue) { if (render == null) runCatchingExceptions(::open).onFailure { println("video: ${it.message}") } }
        view.fit()
    }
}
