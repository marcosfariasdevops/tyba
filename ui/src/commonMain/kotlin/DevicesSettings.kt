package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.sync.DeviceNamePref
import io.gitlab.marcosfariasdev.tyba.core.sync.PairLink
import io.gitlab.marcosfariasdev.tyba.core.sync.PairingFailure
import io.gitlab.marcosfariasdev.tyba.core.sync.PairingState
import io.gitlab.marcosfariasdev.tyba.core.sync.PeerProblem
import io.gitlab.marcosfariasdev.tyba.core.sync.PeerStatus
import io.gitlab.marcosfariasdev.tyba.core.sync.SYNC_PORT
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncDevice
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncPeer
import io.gitlab.marcosfariasdev.tyba.core.sync.localAddresses
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DevicesSettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.THIS_DEVICE, shown) { ThisDeviceRows(library) }
    Section(SettingsSection.PAIRED_DEVICES, shown) { PairedDeviceRows(library) }
}

@Composable
private fun ThisDeviceRows(library: Library) {
    val sync = library.deviceSync
    val on = rememberPref(library, SyncOnPref)
    val name = rememberPref(library, DeviceNamePref)
    val port by sync.boundPort.collectAsState()
    var renaming by remember { mutableStateOf(false) }
    var pairing by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.testTag("sync-on")) {
        SwitchRow(stringResource(Res.string.devices_sync), stringResource(Res.string.devices_sync_hint), on.value) { on.set(it) }
    }
    val shownName = name.value ?: library.platformDeviceName
    SettingRow(stringResource(Res.string.devices_name), stringResource(Res.string.devices_name_hint, shownName), onClick = { renaming = true })
    SettingRow(
        stringResource(Res.string.devices_pair), stringResource(Res.string.devices_pair_hint), Modifier.testTag("pair-device"),
        onClick = { pairing = true }, leading = { Icon(Icons.Default.Devices, null) },
    )
    val addresses = remember(port) { port?.let { p -> localAddresses().map { if (p == SYNC_PORT) it else "$it:$p" } }.orEmpty() }
    SettingRow(
        stringResource(Res.string.devices_addresses),
        if (addresses.isEmpty()) stringResource(Res.string.devices_addresses_off) else stringResource(Res.string.devices_addresses_hint),
    ) {}
    if (addresses.isNotEmpty()) SelectionContainer { SettingNote(addresses.joinToString("\n")) }
    SettingRow(
        stringResource(Res.string.devices_check), stringResource(Res.string.devices_check_hint), Modifier.testTag("check-connection"),
        onClick = { checking = true }, leading = { Icon(Icons.Default.NetworkCheck, null) },
    )
    if (renaming) PlaylistNameDialog(
        stringResource(Res.string.devices_name), shownName, stringResource(Res.string.devices_save), Icons.Default.Check,
        onConfirm = { n -> scope.launch { sync.rename(n) }; renaming = false }, onDismiss = { renaming = false },
    )
    if (pairing) PairDialog(library) { pairing = false }
    if (checking) NetworkCheckDialog(library) { checking = false }
}

@Composable
private fun PairedDeviceRows(library: Library) {
    val sync = library.deviceSync
    val devices by remember(sync) { sync.devices() }.collectAsState(emptyList())
    val peers by remember(sync) { sync.peers() }.collectAsState(emptyList())
    val status by sync.status.collectAsState()
    var open by remember { mutableStateOf<SyncDevice?>(null) }
    if (devices.isEmpty()) SettingNote(stringResource(Res.string.devices_none))
    devices.forEach { d ->
        val peer = peers.firstOrNull { it.deviceId == d.id }
        SettingRow(
            d.name, statusLine(status[d.id], peer), Modifier.testTag("device-${d.id}"), onClick = { open = d },
            leading = { Icon(if (looksLikePhone(d.name)) Icons.Default.Smartphone else Icons.Default.Computer, null) },
        )
    }
    open?.let { d -> DeviceDialog(library, d, peers.firstOrNull { it.deviceId == d.id }) { open = null } }
}

// why: the group stores no device kind, and a guess only picks the icon; Android names carry the model, desktops a host name
private fun looksLikePhone(name: String): Boolean =
    listOf("pixel", "galaxy", "phone", "moto", "xiaomi", "redmi", "oneplus", "tablet", "tab ", "pad", "sm-").any { name.lowercase().contains(it) }

@Composable
private fun statusLine(s: PeerStatus?, peer: SyncPeer?): String = when {
    s?.problem == PeerProblem.UPDATE_THIS -> stringResource(Res.string.devices_update_this)
    s?.problem == PeerProblem.UPDATE_PEER -> stringResource(Res.string.devices_update_peer)
    s?.problem == PeerProblem.NOT_PAIRED_THERE -> stringResource(Res.string.devices_not_paired_there)
    s?.connected == true -> s.address?.let { stringResource(Res.string.devices_connected, it) } ?: stringResource(Res.string.devices_connected_plain)
    peer?.lastSeenAtMillis != null -> stringResource(Res.string.devices_seen, relativeTime(peer.lastSeenAtMillis!!))
    s?.unreachable == true -> stringResource(Res.string.devices_unreachable)
    else -> stringResource(Res.string.devices_never)
}

@Composable
private fun DeviceDialog(library: Library, device: SyncDevice, peer: SyncPeer?, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var address by remember(device.id) { mutableStateOf(peer?.address.orEmpty()) }
    var confirmRemove by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(device.name, Modifier.semantics { heading() }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth().testTag("device-address"), label = { Text(stringResource(Res.string.devices_vpn_address)) }, singleLine = true)
                Text(stringResource(Res.string.devices_vpn_address_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { ConfirmButton(stringResource(Res.string.devices_save), Icons.Default.Check, { scope.launch { library.deviceSync.setAddress(device.id, address) }; onDismiss() }) },
        dismissButton = {
            TextButton({ confirmRemove = true }) { Text(stringResource(Res.string.devices_remove), color = MaterialTheme.colorScheme.error) }
        },
    )
    if (confirmRemove) ConfirmDialog(
        stringResource(Res.string.devices_remove_title, device.name), stringResource(Res.string.devices_remove),
        onConfirm = { scope.launch { library.deviceSync.remove(device.id) }; onDismiss() },
        onDismiss = { confirmRemove = false }, text = stringResource(Res.string.devices_remove_body), destructive = true,
    )
}

/** [link]: a scanned [PairLink] to pair with at once (Android opens tyba with it, ADR 0030). */
@Composable
internal fun PairDialog(library: Library, link: String? = null, onDismiss: () -> Unit) {
    val sync = library.deviceSync
    val scope = rememberCoroutineScope()
    val state by sync.pairing.collectAsState()
    val found by sync.found.collectAsState()
    val members by remember(sync) { sync.devices() }.collectAsState(emptyList())
    var address by remember { mutableStateOf("") }
    val me by produceState<String?>(null) { value = sync.identity().id }
    val port by sync.boundPort.collectAsState()
    val qr by produceState<PairLink?>(null, port) { value = sync.pairLink() }
    var checking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        sync.openPairing()
        if (link != null) sync.pairTo(link)
    }
    DisposableEffect(Unit) { onDispose { sync.closePairing() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.pair_title), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.testTag("pair-dialog"), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                when (val s = state) {
                    null, PairingState.Open -> {
                        Text(stringResource(Res.string.pair_open))
                        qr?.let { l ->
                            val text = l.encode()
                            Text(stringResource(Res.string.pair_qr), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            QrCode(text, stringResource(Res.string.pair_qr_description), Modifier.widthIn(max = 240.dp).fillMaxWidth().align(Alignment.CenterHorizontally).testTag("pair-qr"))
                            SelectionContainer { Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        val others = found.filter { f -> f.deviceId != me && members.none { it.id == f.deviceId } }
                        if (others.isEmpty()) {
                            Text(stringResource(Res.string.pair_searching), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        others.forEach { f ->
                            SettingRow(f.name, f.host, Modifier.testTag("found-${f.deviceId}"), onClick = { scope.launch { sync.pair(*f.addresses.toTypedArray()) } })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(address, { address = it }, Modifier.weight(1f).testTag("pair-address"), label = { Text(stringResource(Res.string.pair_address_or_link)) }, singleLine = true)
                            FilledTonalButton({ scope.launch { sync.pairTo(address) } }, enabled = address.isNotBlank()) { Text(stringResource(Res.string.pair_action)) }
                        }
                    }
                    is PairingState.Connecting -> {
                        Text(stringResource(Res.string.pair_connecting, s.address))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    is PairingState.Compare -> {
                        Text(stringResource(Res.string.pair_compare, s.peerName))
                        Text(
                            s.code.chunked(3).joinToString(" "), Modifier.fillMaxWidth().testTag("pair-code"),
                            style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Text(stringResource(Res.string.pair_compare_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    is PairingState.Waiting -> {
                        Text(stringResource(Res.string.pair_waiting, s.peerName))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    is PairingState.Paired -> Text(stringResource(Res.string.pair_done, s.peerName))
                    is PairingState.Failed -> Text(stringResource(s.reason.text), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            when (state) {
                is PairingState.Compare -> ConfirmButton(stringResource(Res.string.pair_match), Icons.Default.Check, { sync.answer(true) }, Modifier.testTag("pair-match"))
                is PairingState.Failed -> ConfirmButton(stringResource(Res.string.pair_again), Icons.Default.Refresh, { scope.launch { sync.openPairing() } })
                else -> ConfirmButton(stringResource(Res.string.pair_close), Icons.Default.Close, onDismiss)
            }
        },
        dismissButton = {
            when (state) {
                is PairingState.Compare -> TextButton({ sync.answer(false) }) { Text(stringResource(Res.string.pair_no_match)) }
                is PairingState.Failed -> TextButton({ checking = true }, Modifier.testTag("pair-check")) { Text(stringResource(Res.string.pair_check)) }
                is PairingState.Paired, null, PairingState.Open -> {}
                else -> TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) }
            }
        },
    )
    if (checking) NetworkCheckDialog(library) { checking = false }
}

private val PairingFailure.text
    get() = when (this) {
        PairingFailure.UNREACHABLE -> Res.string.pair_failed_unreachable
        PairingFailure.CLOSED -> Res.string.pair_failed_closed
        PairingFailure.MISMATCH -> Res.string.pair_failed_mismatch
        PairingFailure.DECLINED -> Res.string.pair_failed_declined
        PairingFailure.TIMEOUT -> Res.string.pair_failed_timeout
        PairingFailure.PROTOCOL -> Res.string.pair_failed_protocol
        PairingFailure.VERSION -> Res.string.pair_failed_version
    }
