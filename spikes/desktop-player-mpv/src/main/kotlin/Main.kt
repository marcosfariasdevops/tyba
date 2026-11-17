import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.guyuuan.kmp.mpv.LocalMpvPlayer
import com.guyuuan.kmp.mpv.Mpv
import com.guyuuan.kmp.mpv.MpvComposeView
import com.guyuuan.kmp.mpv.config.MpvConfig
import com.guyuuan.kmp.mpv.config.MpvLogLevel
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import androidx.compose.runtime.remember
import com.guyuuan.kmp.mpv.rememberMpvPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.system.exitProcess

data class Case(val name: String, val url: String, val separateAudioUrl: String? = null, val vod: Boolean, val video: Boolean = true)

val PROPS = listOf(
    "time-pos", "duration", "avsync", "frame-drop-count", "decoder-frame-drop-count", "demuxer-cache-duration",
    "paused-for-cache", "hwdec-current", "video-codec", "video-params/w", "video-params/h", "video-params/pixelformat",
    "estimated-vf-fps", "audio-codec-name", "audio-params/samplerate", "audio-params/channel-count", "audio-params/format",
    "current-tracks/audio/external",
)
const val CLOCK_TICKS_PER_SECOND = 100.0
const val GLIBC_LC_NUMERIC = 1

// why: mpv_kmp 0.1.0 calls setlocale(4, "C"), which is LC_NUMERIC on macOS but LC_MONETARY on glibc, so mpv_create refuses to start.
fun forceCNumericLocale() {
    com.sun.jna.NativeLibrary.getInstance("c").getFunction("setlocale").invokePointer(arrayOf<Any>(GLIBC_LC_NUMERIC, "C"))
}

val outDir = File(System.getenv("XDG_DATA_HOME") ?: (System.getProperty("user.home") + "/.local/share"), "tyba-spike").apply { mkdirs() }
val overlayText = mutableStateOf("starting")

fun cases(args: Array<String>): List<Case> {
    val gpac = "https://download.tsi.telecom-paristech.fr/gpac/DASH_CONFORMANCE/TelecomParisTech/mp4-onDemand"
    val all = listOf(
        Case("1a-separate-av", "$gpac/mp4-onDemand-h264bl_hd.mp4", separateAudioUrl = "$gpac/mp4-onDemand-aaclc_high.mp4", vod = true),
        Case("1a-edl-separate-av", edlOf("$gpac/mp4-onDemand-h264bl_hd.mp4", "$gpac/mp4-onDemand-aaclc_high.mp4"), vod = true),
        Case("1b-dash-mpd", "https://dash.akamaized.net/akamai/bbb_30fps/bbb_30fps.mpd", vod = true),
        Case("2-live-hls", "https://demo.unified-streaming.com/k8s/live/stable/scte35.isml/.m3u8", vod = false),
        Case("3-podcast-mp3", System.getenv("PODCAST_URL") ?: "", vod = true, video = false),
    )
    return if (args.isEmpty()) all else args.flatMap { a -> all.filter { it.name.startsWith(a) } }
}

// why: mpv's ytdl_hook joins separate YouTube video/audio streams the same way; %len% quoting keeps URLs with ';' or ',' intact.
fun edlOf(vararg streams: String) =
    "edl://" + streams.joinToString(";") { "!new_stream;!no_clip;!no_chapters;%${it.toByteArray().size}%$it" }

fun processCpuSeconds(): Double {
    val fields = File("/proc/self/stat").readText().substringAfterLast(')').trim().split(' ')
    val utime = fields[11].toLong()
    val stime = fields[12].toLong()
    return (utime + stime) / CLOCK_TICKS_PER_SECOND
}

fun main(args: Array<String>) {
    val todo = cases(args)
    Logger.setMinSeverity(Severity.Info)
    application {
        val state = rememberWindowState(size = DpSize(1280.dp, 720.dp))
        Window(onCloseRequest = ::exitApplication, state = state, title = "tyba spike: libmpv") {
            remember { forceCNumericLocale() }
            val player = rememberMpvPlayer(
                MpvConfig(other = mapOf("screenshot-format" to "png", "cache" to "yes"), logLevel = MpvLogLevel.Warn)
            )
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                MpvComposeView(Modifier.fillMaxSize(), player = player) {
                    Box(Modifier.fillMaxSize()) {
                        Text(overlayText.value, color = Color.Yellow, fontSize = 20.sp,
                            modifier = Modifier.align(Alignment.TopStart).background(Color(0x99000000)).padding(8.dp))
                    }
                }
            }
            LaunchedEffect(Unit) {
                val mpv = (player as LocalMpvPlayer).mpv
                println("SPIKE libmpv mpv-version=${mpv.getProperty("mpv-version")} ffmpeg=${mpv.getProperty("ffmpeg-version")} " +
                    "scale=${window.graphicsConfiguration.defaultTransform.scaleX} session=${System.getenv("XDG_SESSION_TYPE")} " +
                    "DISPLAY=${System.getenv("DISPLAY")} WAYLAND_DISPLAY=${System.getenv("WAYLAND_DISPLAY")} " +
                    "toolkit=${java.awt.Toolkit.getDefaultToolkit().javaClass.name} flatpak=${System.getenv("FLATPAK_ID")}")
                if (mpv.getProperty("mpv-version") == null) { println("SPIKE libmpv init failed"); exitProcess(2) }
                val results = withContext(Dispatchers.IO) { todo.map { it to runCase(mpv, it) } }
                println("SPIKE SUMMARY")
                results.forEach { (c, ok) -> println("SPIKE RESULT ${c.name} ${if (ok) "PASS" else "FAIL"}") }
                System.out.flush()
                exitProcess(if (results.all { it.second }) 0 else 1)
            }
        }
    }
}

fun d(mpv: Mpv, p: String) = mpv.getProperty(p)?.toDoubleOrNull()

fun log(mpv: Mpv, tag: String) {
    println("SPIKE [$tag] " + PROPS.joinToString(" ") { "$it=${mpv.getProperty(it)}" })
    overlayText.value = "$tag  t=${mpv.getProperty("time-pos")?.take(7)}  ${mpv.getProperty("video-params/w") ?: "-"}x${mpv.getProperty("video-params/h") ?: "-"}"
}

suspend fun runCase(mpv: Mpv, c: Case): Boolean {
    println("SPIKE === ${c.name} url=${c.url} separateAudio=${c.separateAudioUrl}")
    // why: audio-files is a ':'-separated path list, so setting it to a URL splits at "https:"; change-list appends one item verbatim.
    mpv.commandString("change-list audio-files clr \"\"")
    c.separateAudioUrl?.let { mpv.commandString("change-list audio-files append \"$it\"") }
    mpv.load(c.url)
    var waited = 0
    while ((d(mpv, "time-pos") ?: 0.0) < 0.5 && waited < 90) { delay(500); waited++ }
    if ((d(mpv, "time-pos") ?: 0.0) < 0.5) { log(mpv, "${c.name}:timeout"); return false }

    val cpu0 = processCpuSeconds(); val t0 = System.nanoTime()
    val start = d(mpv, "time-pos")!!
    val sync = mutableListOf<Double>()
    repeat(8) { delay(1000); log(mpv, "${c.name}:play"); d(mpv, "avsync")?.let { sync += abs(it) } }
    val cpuPercent = (processCpuSeconds() - cpu0) / ((System.nanoTime() - t0) / 1e9) * 100
    val advanced = (d(mpv, "time-pos") ?: 0.0) - start
    val hasVideo = mpv.getProperty("video-params/w") != null
    val hasAudio = mpv.getProperty("audio-params/samplerate") != null
    if (c.video) {
        val f = File(outDir, "${c.name}-mpv.png")
        mpv.commandString("screenshot-to-file \"${f.path}\" video")
        delay(1500)
        println("SPIKE screenshot ${f.path} exists=${f.exists()} bytes=${f.length()}")
    }
    windowShot(c.name)

    var seekOk = true
    if (c.vod) {
        val target = ((d(mpv, "duration") ?: 60.0) * 0.5).coerceAtMost(600.0)
        mpv.commandString("seek $target absolute")
        delay(4000)
        val pos = d(mpv, "time-pos") ?: 0.0
        seekOk = pos in target..(target + 8)
        log(mpv, "${c.name}:after-seek-to-$target")
        repeat(3) { delay(1000); log(mpv, "${c.name}:post-seek"); d(mpv, "avsync")?.let { sync += abs(it) } }
    }
    val maxSync = sync.maxOrNull() ?: 0.0
    val ok = advanced > 6 && hasAudio && (hasVideo == c.video) && seekOk && maxSync < 0.1
    println("SPIKE VERDICT ${c.name} ok=$ok advanced=${"%.2f".format(advanced)}s video=$hasVideo audio=$hasAudio seekOk=$seekOk " +
        "maxAbsAvsync=${"%.4f".format(maxSync)} cpu=${"%.0f".format(cpuPercent)}% (of one core, whole JVM)")
    mpv.commandString("stop")
    delay(500)
    return ok
}

// why: Robot reads the XWayland root window, which is black; build.sh grabs our X window from the host on request.
suspend fun windowShot(name: String) {
    File(outDir, "$name.shot-request").writeText(name)
    delay(2000)
}
