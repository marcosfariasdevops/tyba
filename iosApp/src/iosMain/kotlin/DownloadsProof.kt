@file:OptIn(ExperimentalNativeApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.ios.player.IosPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import org.koin.core.Koin
import platform.Foundation.NSTemporaryDirectory
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.time.Duration.Companion.minutes

/** How long the two files of the proof last, in milliseconds. */
private val WHOLE = 2_000L..2_150L

/** How many packets a join copies before its download is cancelled. */
private const val STOP_AFTER = 10

/** Proves that a download joins [video] with [audio] into a file that plays, for the simulator job of `ios.yml`, which reads the lines it prints. */
internal fun downloadsProofScreen(koin: Koin, video: String, audio: String): UIViewController {
    check(Platform.isDebugBinary) { "only a debug build proves the downloads" }
    val player = koin.get<IosPlayerPlatform>()
    return ComposeUIViewController {
        player.VideoSurface(Modifier.fillMaxSize())
        LaunchedEffect(video, audio) {
            val host = koin.get<DownloadHost>()
            val out = NSTemporaryDirectory().toPath() / "joined.part"
            prove("join") { proveJoin(host, player.engine, video.toPath(), audio.toPath(), out) }
            prove("join-refused") { proveRefusal(host, video.toPath(), audio.toPath(), out) }
            prove("join-cancelled") { proveCancellation(koin.get(), video.toPath(), audio.toPath(), out) }
            println("proof: done")
        }
    }
}

private suspend fun proveJoin(host: DownloadHost, engine: PlayerEngine, video: Path, audio: Path, out: Path) {
    host.mux(video, audio, out)
    engine.load(MediaSource(out.toString(), StreamKind.PROGRESSIVE, title = "proof"))
    engine.play()
    val state = withTimeout(1.minutes) { engine.state.first { it.ended || it.error != null } }
    println("proof: joined ${FileSystem.SYSTEM.metadata(out).size} bytes, position=${state.positionMillis} duration=${state.durationMillis} audio=${state.audioTracks.size}")
    check(state.error == null) { "the player said ${state.error}" }
    check(state.rendered) { "no picture" }
    check(state.audioTracks.size == 1) { "${state.audioTracks.size} audio tracks" }
    // why: a file cut short opens and ends as well as a whole one
    check(state.durationMillis in WHOLE) { "it lasts ${state.durationMillis} ms" }
}

/** The files the wrong way round have no video and no audio where they should. */
private suspend fun proveRefusal(host: DownloadHost, video: Path, audio: Path, out: Path) {
    val refusal = refusalOf { host.mux(audio, video, out) }
    check(refusal is IOException) { "gave $refusal" }
    check(!FileSystem.SYSTEM.exists(out)) { "it left a file" }
    println("proof: refused with ${refusal.message}")
}

private suspend fun proveCancellation(device: DeviceState, video: Path, audio: Path, out: Path) = coroutineScope {
    var packets = 0
    lateinit var download: Job
    val cancelling = object : Remuxer {
        override fun join(video: String, audio: String, out: String, proceed: () -> Boolean): String? = appRemuxer.join(video, audio, out) {
            if (packets++ == STOP_AFTER) download.cancel()
            proceed()
        }
    }
    download = launch(start = CoroutineStart.LAZY) { IosDownloadHost(out, device, cancelling).mux(video, audio, out) }
    download.join()
    check(download.isCancelled && packets == STOP_AFTER + 1) { "it went on for $packets packets" }
    check(!FileSystem.SYSTEM.exists(out)) { "it left a file" }
}
