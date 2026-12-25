@file:OptIn(ExperimentalNativeApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.ios.player.IosPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LibraryTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath
import okio.SYSTEM
import org.koin.core.Koin
import platform.Foundation.NSTemporaryDirectory
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val UP = 30.seconds
private val CUT = 2.minutes
private const val SERVER = "proof"

/**
 * What `scripts/ios/tunnel-proof.sh` brings: the [config] of its WireGuard server as a file, the address of a media server by a name that only
 * that tunnel knows ([inside]), and the same server by a name that leads to this machine without the tunnel ([outside]).
 */
internal class TunnelProofServers(val config: String, val inside: String, val outside: String)

/** Proves that the app's traffic goes through a tunnel and nowhere else, for the simulator job of `ios.yml`, which reads the lines it prints. */
internal fun tunnelProofScreen(koin: Koin, servers: TunnelProofServers): UIViewController {
    check(Platform.isDebugBinary) { "only a debug build proves the tunnel" }
    val player = koin.get<IosPlayerPlatform>()
    return ComposeUIViewController {
        player.VideoSurface(Modifier.fillMaxSize())
        LaunchedEffect(servers) {
            val control = koin.get<TunnelControl>()
            val network = koin.get<AppNetwork>()
            val out = NSTemporaryDirectory().toPath() / "tunnel.part"
            prove("up") {
                // why: a run before this one left its server in the app
                control.removeServer(SERVER)
                control.importServer("$SERVER.conf", FileSystem.SYSTEM.read(servers.config.toPath()) { readUtf8() })
                koin.get<PrefStore>().set(TunnelOnPref, true)
                control.reach { it is TunnelState.Up }
            }
            prove("request") { check(network.sizeOf(servers.inside) > 0) { "an empty file" } }
            prove("playback") { provePlays(player.engine, servers.inside + "/master.m3u8", StreamKind.HLS) }
            prove("download") {
                koin.get<DownloadHost>().save(servers.inside + "/manifest.mpd", out)
                provePlays(player.engine, out.toString(), StreamKind.PROGRESSIVE)
            }
            prove("resume") {
                val tunnel = koin.get<LibraryTunnel>()
                val port = tunnel.localPort
                check(tunnel.resume()) { "the sockets stayed closed" }
                check(network.sizeOf(servers.inside) > 0 && tunnel.localPort == port) { "it moved from port $port to ${tunnel.localPort}" }
            }
            prove("restart") {
                val before = control.route.value
                control.restart()
                // why: each start makes a new login, and the tunnel may be down for less time than a flow shows
                withTimeout(UP) { control.route.first { it?.port != null && it != before } }
                check(network.sizeOf(servers.inside) > 0) { "an empty file" }
            }
            prove("closed") { proveClosed(network, servers) }
            // why: the address that failed a moment ago answers once the tunnel is off, so the tunnel was what stopped it
            prove("off") {
                koin.get<PrefStore>().set(TunnelOnPref, false)
                control.reach { it == TunnelState.Off }
                check(network.sizeOf(servers.outside, "/video.mp4?after") > 0) { "an empty file" }
            }
            println("proof: done")
        }
    }
}

private suspend fun TunnelControl.reach(wanted: (TunnelState) -> Boolean) {
    val state = withTimeout(UP) { state.first { wanted(it) || it is TunnelState.Failed } }
    check(wanted(state)) { "the tunnel is $state" }
}

private suspend fun AppNetwork.sizeOf(server: String, path: String = "/video.mp4"): Int = httpClient().use {
    val response = it.get(server + path)
    check(response.status.value == 200) { "$path gave ${response.status}" }
    response.bodyAsBytes().size
}

/** The script stops the WireGuard server; then no request leaves, also not one that could reach its server directly. */
private suspend fun proveClosed(network: AppNetwork, servers: TunnelProofServers) {
    println("proof: cut")
    withTimeout(CUT) { while (refusalOf { network.sizeOf(servers.inside) } == null) delay(1.seconds) }
    val refusal = refusalOf { network.sizeOf(servers.outside, "/video.mp4?leak") }
    check(refusal is IOException) { "gave $refusal" }
    println("proof: refused with ${refusal.message}")
}
