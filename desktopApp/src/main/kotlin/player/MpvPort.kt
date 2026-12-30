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
internal const val CHUNK_BYTES = 10_485_760L

/** The options libmpv starts with. */
internal val MPV_OPTIONS = mapOf(
    // why: the app draws its own controls; mpv's OSD otherwise paints its progress bar into the video on every seek
    "osd-level" to "0",
    "osd-bar" to "no",
    "cache" to "yes",
    "demuxer-max-bytes" to "$DEMUXER_BYTES",
    "demuxer-max-back-bytes" to "$DEMUXER_BACK_BYTES",
    "keep-open" to "yes",
    // why: mpv waits 60 s by default for a server that sends nothing
    "network-timeout" to "20",
    "screenshot-format" to "png",
    "volume-max" to "200",
    "stream-lavf-o" to "protocol_whitelist=[$MPV_PROTOCOLS]",
    "demuxer-lavf-o" to demuxerOptions(),
)

// why: apart from MPV_OPTIONS, since libmpv does not start at all with an option it does not know, and only 0.42 or later built with curl knows
// these: on macOS the libmpv is the one Homebrew installed (#2134). mpv leaves curl off by default with some FFmpeg versions
internal val CURL_OPTIONS = mapOf("curl-enabled" to "yes", "curl-max-request-size" to "$CHUNK_BYTES")

/** Has a libmpv that started open addresses with its curl, through [set], which answers below 0 what it refuses; false when it has no curl. */
internal fun useCurl(set: (String, String) -> Int): Boolean {
    if (CURL_OPTIONS.all { (name, value) -> set(name, value) >= 0 }) return true
    val _ = set("stream-lavf-o", "protocol_whitelist=[$MPV_PROTOCOLS_WITHOUT_CURL]")
    return false
}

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
    /** Whether libmpv may open `https` itself; without its curl it gets the media from the app over loopback. */
    val opensHttps: Boolean get() = true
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
    private val setup: Result<Boolean> by lazy {
        runCatching {
            check(local.setup()) { "libmpv failed to initialize" }
            renderer.ensureContext()
            useCurl(mpv::setProperty).also { if (!it) log.log(System.Logger.Level.INFO, "libmpv ${mpv.getProperty("mpv-version")} has no curl, the app fetches its media") }
        }.onFailure { log.log(System.Logger.Level.WARNING, "nothing plays, libmpv did not start: ${it.message?.lineSequence()?.firstOrNull()}") }
    }
    private val ready: Boolean get() = setup.getOrThrow()

    override val opensHttps get() = setup.getOrDefault(true)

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
