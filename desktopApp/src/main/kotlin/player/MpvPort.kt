package io.gitlab.marcosfariasdev.tyba.desktop.player

import com.guyuuan.kmp.mpv.LocalMpvPlayer
import com.guyuuan.kmp.mpv.Mpv
import com.guyuuan.kmp.mpv.config.MpvConfig
import com.sun.jna.NativeLibrary
import com.sun.jna.Platform
import com.sun.jna.WString
import kotlinx.coroutines.CoroutineScope

/** The C [library] whose number format libmpv reads, and the value of `LC_NUMERIC` there. */
internal data class CLocale(val library: String, val numeric: Int)

// why: glibc numbers LC_NUMERIC 1, Apple's and Microsoft's C libraries 4. The libmpv the Windows package carries is linked to the Universal C
// Runtime, whose locale is apart from the one of msvcrt, and Windows has no library named "c": asking for it stopped every start (#2026)
internal fun cLocale(os: Int): CLocale = when (os) {
    Platform.WINDOWS -> CLocale("ucrtbase", 4)
    Platform.LINUX -> CLocale("c", 1)
    else -> CLocale("c", 4)
}

// why: googlevideo.com answers 403 to open-ended Range requests (mpv's default) and only serves bounded chunks
private const val CHUNK_BYTES = "10485760"

/** The options libmpv starts with. */
internal val MPV_OPTIONS = mapOf(
    // why: the app draws its own controls; mpv's OSD otherwise paints its progress bar into the video on every seek
    "osd-level" to "0",
    "osd-bar" to "no",
    "cache" to "yes",
    "demuxer-max-bytes" to "$DEMUXER_BYTES",
    "demuxer-max-back-bytes" to "$DEMUXER_BACK_BYTES",
    "keep-open" to "yes",
    // why: #2132, frames are rendered on the UI thread, where mpv's software render waits for each frame's time: 50 ms ahead by default,
    // which held that thread for most of every second of video. render.h names 0 for this
    "video-timing-offset" to "0",
    "screenshot-format" to "png",
    // why: without curl FFmpeg opens HTTPS itself, which MPV_PROTOCOLS refuses; mpv leaves curl off by default with some FFmpeg versions
    "curl-enabled" to "yes",
    "curl-max-request-size" to CHUNK_BYTES,
    "volume-max" to "200",
    "stream-lavf-o" to "protocol_whitelist=[$MPV_PROTOCOLS]",
    "demuxer-lavf-o" to demuxerOptions(),
)

// why: libmpv refuses to start unless numbers have a decimal point. mpv_kmp 0.1.0 asks for it with setlocale(4, "C"), which on glibc is
// LC_MONETARY, and on Windows asks msvcrt, which libmpv does not read
private fun forceCNumericLocale() {
    val (library, numeric) = cLocale(Platform.getOSType())
    NativeLibrary.getInstance(library).getFunction("setlocale").invokePointer(arrayOf<Any>(numeric, "C"))
}

/** Takes `no_proxy` and `NO_PROXY` out of this process's environment. */
// why: libmpv's curl reads them there at each connection and opens a host they list past http-proxy (#1666), and mpv has no option against it.
// A program the app starts later goes without them too; the ones that use the network are given their route
private fun forgetNoProxy() {
    listOf("no_proxy", "NO_PROXY").forEach { name ->
        if (Platform.isWindows()) {
            // why: curl asks Windows itself and not the C library, which has a copy of its own
            NativeLibrary.getInstance("kernel32").getFunction("SetEnvironmentVariableW").invokeInt(arrayOf<Any?>(WString(name), null))
        } else {
            NativeLibrary.getInstance("c").getFunction("unsetenv").invokeInt(arrayOf<Any>(name))
        }
    }
}

private val log = System.getLogger("tyba.player")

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
        mpv = Mpv(MpvConfig(other = MPV_OPTIONS))
        local = LocalMpvPlayer(mpv, scope) {}
    }

    // why: setup() runs mpv_initialize and starts the event loop (rememberMpvPlayer does it for you); without it the render context fails and mpv's event queue fills. Lazy, so a host without libmpv fails only on playback.
    val renderer = MpvRenderer(mpv)

    // why: kept, not retried: after a failed load setup() answers true on the next call, which would hide that there is no libmpv
    private val setup: Result<Unit> by lazy {
        runCatching {
            check(local.setup()) { "libmpv failed to initialize" }
            renderer.ensureContext()
        }.onFailure { log.log(System.Logger.Level.WARNING, "nothing plays, libmpv did not start: ${it.message?.lineSequence()?.firstOrNull()}") }
    }
    private val ready: Unit get() = setup.getOrThrow()

    override fun get(name: String) = ready.let { mpv.getProperty(name) }

    // why: the player applies its settings when the app starts, so on a host without libmpv every start crashed a coroutine and showed a crash
    // report. Without the library setup() throws on the event thread and answers false on any other, so any failure counts; load still throws it
    override fun set(name: String, value: String) {
        // why: with no proxy of the app's, curl follows the environment, and then these belong to it
        if (name == "http-proxy" && value.isNotEmpty()) forgetNoProxy()
        if (setup.isSuccess) mpv.setProperty(name, value)
    }
    override fun command(c: String) {
        ready
        mpv.commandString(c)
    }
    override fun load(path: String) {
        ready
        mpv.load(path)
    }
    override fun stop() {
        mpv.stop()
    }
    override fun close() {
        renderer.release()
        local.close()
    }
}

// why: mpv's defaults (150 MiB ahead, 150 MiB back) per stream add up on a long session; these hold buffering steady for a remote stream (#8)
private const val DEMUXER_BYTES = 64L * 1024 * 1024
private const val DEMUXER_BACK_BYTES = 16L * 1024 * 1024
