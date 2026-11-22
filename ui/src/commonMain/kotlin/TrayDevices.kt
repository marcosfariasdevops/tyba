package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.sync.PeerOverview
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** One paired device in the tray menu: [line] reads "name · state". [id] lets a later per-device page open straight on it. */
class TrayDevice(val id: String, val line: String)

/** What the tray asks the window to show: Settings › Devices, with the pair dialog open for [pair]. [deviceId] is for the per-device page (#83). */
data class DevicesRequest(val deviceId: String? = null, val pair: Boolean = false)

/** Which of the tray's states a peer is in; [PRESENCE] defers to the Devices list's own presence text. */
internal enum class TrayPeerState { PAUSED, SYNCING, CONNECTED, PRESENCE }

internal fun trayPeerState(p: PeerOverview, paused: Boolean): TrayPeerState = when {
    paused -> TrayPeerState.PAUSED
    p.status.problem != null -> TrayPeerState.PRESENCE
    p.status.connected && (p.status.toReceive > 0 || (p.toSend ?: 0) > 0) -> TrayPeerState.SYNCING
    p.status.connected -> TrayPeerState.CONNECTED
    else -> TrayPeerState.PRESENCE
}

/** The tray's Devices section: the paired [devices] and whether sync is [paused] on this device. */
class TrayDevices(val devices: List<TrayDevice>, val paused: Boolean)

/** The paired devices for the tray menu, kept current; null until the first answer. */
@Composable
fun trayDevices(library: Library): TrayDevices? {
    val sync = library.deviceSync
    val overview by remember(sync) { sync.overview() }.collectAsState(null)
    // why: read only to recompose each minute, so "Last seen 2 h ago" does not go stale between sync events
    val minute = produceState(0) { while (true) { delay(60_000); value++ } }.value
    val o = overview?.takeIf { minute >= 0 } ?: return null
    return TrayDevices(o.peers.map { p ->
        val state = when (trayPeerState(p, o.paused)) {
            TrayPeerState.PAUSED -> stringResource(Res.string.tray_device_paused)
            TrayPeerState.SYNCING -> stringResource(Res.string.tray_device_syncing)
            TrayPeerState.CONNECTED -> stringResource(Res.string.tray_device_connected)
            TrayPeerState.PRESENCE -> peerPresence(p) ?: peerProblem(p)
        }
        TrayDevice(p.device.id, "${p.device.name} · $state")
    }, o.paused)
}

