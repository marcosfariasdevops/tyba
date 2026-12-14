package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerState
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.peerPresence
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.peerProblem
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tray_device_connected
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tray_device_paused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tray_device_syncing
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** One paired device in the tray menu: [line] reads "name · state"; [id] opens that device's page. */
class TrayDevice(val id: String, val line: String)

/** What the tray asks the window to show: Settings › Devices, on [deviceId]'s page when set, with the pair dialog open for [pair]. */
data class DevicesRequest(val deviceId: String? = null, val pair: Boolean = false)

/** The tray's Devices section: the paired [devices] and whether sync is [paused] on this device. */
class TrayDevices(val devices: List<TrayDevice>, val paused: Boolean)

/** The paired devices for the tray menu, kept current; null until the first answer. */
@Composable
fun trayDevices(library: Library): TrayDevices? {
    val sync = library.deviceSync
    val overview by remember(sync) { sync.overview() }.collectAsState(null)
    // why: read only to recompose each minute, so "Last seen 2 h ago" does not go stale between sync events
    val minute = produceState(0) {
        while (true) {
            delay(60_000)
            value++
        }
    }.value
    val o = overview?.takeIf { minute >= 0 } ?: return null
    return TrayDevices(
        o.peers.map { p ->
            val state = when (o.stateOf(p)) {
                PeerState.PAUSED -> stringResource(Res.string.tray_device_paused)
                PeerState.SYNCING -> stringResource(Res.string.tray_device_syncing)
                PeerState.CONNECTED -> stringResource(Res.string.tray_device_connected)
                PeerState.PROBLEM, PeerState.LAST_SEEN, PeerState.UNREACHABLE, PeerState.NEVER_SEEN -> peerPresence(p) ?: peerProblem(p)
            }
            TrayDevice(p.device.id, "${p.device.name} · $state")
        },
        o.paused,
    )
}
