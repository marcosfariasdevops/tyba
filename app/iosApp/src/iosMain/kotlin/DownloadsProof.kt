@file:OptIn(ExperimentalNativeApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.ios.player.IosPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.heapProbe
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RestOfFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SystemDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.readFully
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** How long the two files of the proof last, in milliseconds. */
private val WHOLE = 2_000L..2_150L

private const val PIECE_BYTES = 1024 * 1024
private const val WHOLE_MEBIBYTES = 512
private const val SLOW_MEBIBYTES = 30

/** How much memory the app may take, in mebibytes, while nobody reads a body, and while it reads one as fast as it can. */
private const val MOST_STALLED = 48L
private const val MOST_HELD = 192L

private val STALL = 5.seconds

/** How many packets a join copies before its download is cancelled. */
private const val STOP_AFTER = 10

/** What `scripts/ios/downloads-proof.sh` brings: a [video] and its [audio] as files, and the address of the server with their playlists. */
internal class DownloadsProofMedia(video: String, audio: String, val server: String) {
    val video = video.toPath()
    val audio = audio.toPath()
}

/** Proves that a download joins a video with its audio and saves a playlist, for the simulator job of `ios.yml`, which reads the lines it prints. */
internal fun downloadsProofScreen(koin: Koin, media: DownloadsProofMedia): UIViewController {
    check(Platform.isDebugBinary) { "only a debug build proves the downloads" }
    val player = koin.get<IosPlayerPlatform>()
    return ComposeUIViewController {
        player.VideoSurface(Modifier.fillMaxSize())
        LaunchedEffect(media) {
            val host = koin.get<DownloadHost>()
            val out = NSTemporaryDirectory().toPath() / "joined.part"
            prove("join") {
                host.mux(media.video, media.audio, out)
                provePlays(player.engine, out)
            }
            prove("join-refused") { proveRefusal(host, media, out) }
            prove("join-cancelled") { proveCancellation(koin, media, out) }
            for ((name, manifest) in listOf("playlist" to "/master.m3u8", "playlist-images" to "/images.m3u8", "dash" to "/manifest.mpd", "dash-counted" to "/counted.mpd")) {
                prove(name) {
                    host.save(media.server + manifest, out)
                    provePlays(player.engine, out)
                }
            }
            prove("playlist-hole") { proveHole(host, media.server + "/hole.m3u8", out) }
            prove("whole") { proveBounded(koin.get(), media.server + "/whole") }
            prove("off-screen") { proveOffScreen(checkNotNull(host.systemDownloads), media.server + "/slow") }
            println("proof: done")
        }
    }
}

internal suspend fun DownloadHost.save(url: String, out: Path) = checkNotNull(manifests) { "no manifests" }.fetch(url, emptyMap(), null, false, out) {}

private suspend fun provePlays(engine: PlayerEngine, out: Path) {
    println("proof: made ${FileSystem.SYSTEM.metadata(out).size} bytes")
    provePlays(engine, out.toString(), StreamKind.PROGRESSIVE)
}

/** Plays the proof's clip at [url], a path or an address, to its end. */
internal suspend fun provePlays(engine: PlayerEngine, url: String, kind: StreamKind) {
    engine.load(MediaSource(url, kind, title = "proof"))
    engine.play()
    val state = withTimeout(1.minutes) { engine.state.first { it.ended || it.error != null } }
    println("proof: played position=${state.positionMillis} duration=${state.durationMillis} audio=${state.audioTracks.size}")
    check(state.error == null) { "the player said ${state.error}" }
    check(state.rendered) { "no picture" }
    check(state.audioTracks.size == 1) { "${state.audioTracks.size} audio tracks" }
    // why: a file cut short opens and ends as well as a whole one
    check(state.durationMillis in WHOLE) { "it lasts ${state.durationMillis} ms" }
}

/** The files the wrong way round have no video and no audio where they should. */
private suspend fun proveRefusal(host: DownloadHost, media: DownloadsProofMedia, out: Path) {
    val refusal = refusalOf { host.mux(media.audio, media.video, out) }
    check(refusal is IOException) { "gave $refusal" }
    check(!FileSystem.SYSTEM.exists(out)) { "it left a file" }
    println("proof: refused with ${refusal.message}")
}

private suspend fun proveCancellation(koin: Koin, media: DownloadsProofMedia, out: Path) = coroutineScope {
    var asked = 0
    lateinit var download: Job
    val cancelling = object : Remuxer by appRemuxer {
        override fun join(video: String, audio: String, out: String, watch: RemuxWatch): String? = appRemuxer.join(
            video,
            audio,
            out,
            Watching { written ->
                // why: it is asked while it opens the files too, with nothing written yet
                if (written > 0 && asked++ == STOP_AFTER) download.cancel()
                watch.mayGoOn(written)
            },
        )
    }
    download = launch(start = CoroutineStart.LAZY) { IosDownloadHost(out, koin.get(), cancelling, koin.get(), koin.get()).mux(media.video, media.audio, out) }
    download.join()
    check(download.isCancelled && asked in STOP_AFTER..2 * STOP_AFTER) { "it went on for $asked packets" }
    check(!FileSystem.SYSTEM.exists(out)) { "it left a file" }
}

private suspend fun proveHole(host: DownloadHost, url: String, out: Path) {
    val refusal = refusalOf { host.save(url, out) }
    check(refusal is IOException && "did not arrive" in refusal.message.orEmpty()) { "gave $refusal" }
    check(!FileSystem.SYSTEM.exists(out)) { "it left a file" }
}

/** A reader that is behind makes the server wait: neither a pause nor the whole of a large body fills the memory. */
private suspend fun proveBounded(network: AppNetwork, url: String) = network.httpClient().use { http ->
    http.prepareGet(url).execute { response ->
        val body = response.bodyAsChannel()
        val piece = ByteArray(PIECE_BYTES)
        val before = residentMebibytes()
        body.readFully(piece)
        repeat(STALL.inWholeSeconds.toInt()) {
            delay(1.seconds)
            println("proof: holds ${residentMebibytes() - before} MiB after ${it + 1} s")
        }
        val stalled = residentMebibytes() - before
        var most = stalled
        var mebibytes = 1
        while (body.awaitContent()) {
            body.readFully(piece)
            // why: a mebibyte that went missing or came twice shows here
            check(piece.first() == mebibytes.toByte() && piece.last() == mebibytes.toByte()) { "mebibyte $mebibytes holds ${piece.first()} to ${piece.last()}" }
            mebibytes++
            most = maxOf(most, residentMebibytes() - before)
        }
        println("proof: read $mebibytes MiB, held $stalled MiB while it waited and $most MiB at most")
        check(mebibytes == WHOLE_MEBIBYTES) { "only $mebibytes MiB came" }
        check(stalled < MOST_STALLED) { "it held $stalled MiB while it waited" }
        check(most < MOST_HELD) { "it held $most MiB" }
    }
}

/** iOS fetches the rest of a file while the script has another app on the screen, and this one suspended. */
private suspend fun proveOffScreen(system: SystemDownloads, url: String) {
    val part = dataDir() / "slow.part"
    val start = ByteArray(PIECE_BYTES)
    // why: what the downloader leaves of a file that it began: its first bytes, and its size beside them
    FileSystem.SYSTEM.write(part) { write(start) }
    FileSystem.SYSTEM.write("$part.total".toPath()) { writeUtf8("${SLOW_MEBIBYTES * PIECE_BYTES}") }
    val left = TimeSource.Monotonic.markNow()
    val whole = coroutineScope {
        val rest = async { system.fetch(RestOfFile(url, emptyMap(), part, unmeteredOnly = false)) { _, _ -> } }
        launch {
            delay(STALL)
            println("proof: leaving")
        }
        withTimeout(3.minutes) { rest.await() }
    }
    val bytes = FileSystem.SYSTEM.read(part) { readByteArray() }
    println("proof: iOS fetched the rest of ${bytes.size} bytes, and the app had it after ${left.elapsedNow()}")
    check(whole) { "iOS did not take it" }
    check(bytes.size == SLOW_MEBIBYTES * PIECE_BYTES) { "it holds ${bytes.size} bytes" }
    check(bytes.indices.all { bytes[it] == (it / PIECE_BYTES).toByte() }) { "its bytes are not those of the file" }
}

private fun residentMebibytes(): Long = checkNotNull(heapProbe().read()["rss"]) / 1024
