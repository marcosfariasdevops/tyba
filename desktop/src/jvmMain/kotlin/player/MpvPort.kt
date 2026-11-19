package io.gitlab.marcosfariasdev.tyba.desktop.player

import com.guyuuan.kmp.mpv.LocalMpvPlayer
import com.guyuuan.kmp.mpv.Mpv
import com.guyuuan.kmp.mpv.config.MpvConfig
import kotlinx.coroutines.CoroutineScope

private const val GLIBC_LC_NUMERIC = 1

// why: googlevideo.com answers 403 to open-ended Range requests (mpv's default) and only serves bounded chunks
private const val CHUNK_BYTES = "10485760"

// why: mpv_kmp 0.1.0 calls setlocale(4, "C"), which is LC_NUMERIC on macOS but LC_MONETARY on glibc, so mpv_create refuses to start.
private fun forceCNumericLocale() {
    com.sun.jna.NativeLibrary.getInstance("c").getFunction("setlocale").invokePointer(arrayOf<Any>(GLIBC_LC_NUMERIC, "C"))
}

/** What MpvEngine needs from libmpv; tests replace it. */
internal interface MpvPort {
    fun get(name: String): String?
    fun set(name: String, value: String)
    fun command(c: String)
    fun load(path: String)
    fun stop()
    fun close()
}

/** The real one: owns Mpv, LocalMpvPlayer and the renderer; initializes lazily on first use. mpv_kmp keeps a process-wide singleton: create one per process. */
internal class LibMpvPort(scope: CoroutineScope) : MpvPort {
    private val mpv: Mpv
    private val local: LocalMpvPlayer

    init {
        forceCNumericLocale()
        // why: the app draws its own controls; mpv's OSD otherwise paints its progress bar into the video on every seek
        mpv = Mpv(MpvConfig(other = mapOf("osd-level" to "0", "osd-bar" to "no", "cache" to "yes", "keep-open" to "yes", "screenshot-format" to "png", "curl-max-request-size" to CHUNK_BYTES)))
        local = LocalMpvPlayer(mpv, scope) {}
    }

    // why: setup() runs mpv_initialize and starts the event loop (rememberMpvPlayer does it for you); without it the render context fails and mpv's event queue fills. Lazy, so a host without libmpv fails only on playback.
    val renderer = MpvRenderer(mpv)
    private val ready by lazy {
        check(local.setup()) { "libmpv failed to initialize" }
        renderer.ensureContext()
    }

    override fun get(name: String) = ready.let { mpv.getProperty(name) }
    override fun set(name: String, value: String) { ready; mpv.setProperty(name, value) }
    override fun command(c: String) { ready; mpv.commandString(c) }
    override fun load(path: String) { ready; mpv.load(path) }
    override fun stop() { mpv.stop() }
    override fun close() {
        renderer.release()
        local.close()
    }
}
