package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOverview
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

/**
 * The paired devices for the tray menu from [overview], null until the first answer. The caller collects `SyncService.overview()`: the tray is
 * composed under the desktop `application {}`, outside any window, where there is no lifecycle owner and the list must stay live while the window is hidden.
 */
@Composable
fun trayDevices(overview: SyncOverview?): TrayDevices? {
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
