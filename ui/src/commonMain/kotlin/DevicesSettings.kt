package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Sync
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
import io.gitlab.marcosfariasdev.tyba.core.sync.PeerOverview
import io.gitlab.marcosfariasdev.tyba.core.sync.PeerProblem
import io.gitlab.marcosfariasdev.tyba.core.sync.SYNC_PORT
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncDevice
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncPausedPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncPeer
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.core.sync.onPref
import io.gitlab.marcosfariasdev.tyba.core.sync.localAddresses
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DevicesSettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.THIS_DEVICE, shown) { ThisDeviceCard(library) }
    Section(SettingsSection.PAIRED_DEVICES, shown) { PairedDeviceRows(library) }
    Section(SettingsSection.SYNC_DATA, shown) { SyncDataChips(library) }
    Section(SettingsSection.CONNECTION, shown) { ConnectionRows(library) }
}

internal val SyncType.title
    get() = when (this) {
        SyncType.SETTINGS -> Res.string.sync_type_settings to Res.string.sync_type_settings_hint
        SyncType.SUBSCRIPTIONS -> Res.string.sync_type_subscriptions to Res.string.sync_type_subscriptions_hint
        SyncType.PLAYLISTS -> Res.string.sync_type_playlists to Res.string.sync_type_playlists_hint
        SyncType.HISTORY -> Res.string.sync_type_history to Res.string.sync_type_history_hint
        SyncType.QUEUE -> Res.string.sync_type_queue to Res.string.sync_type_queue_hint
        SyncType.EXTENSIONS -> Res.string.sync_type_extensions to Res.string.sync_type_extensions_hint
        SyncType.FEED -> Res.string.sync_type_feed to Res.string.sync_type_feed_hint
        SyncType.HANDOFF -> Res.string.sync_type_handoff to Res.string.sync_type_handoff_hint
    }

// why: one card holds what this device is and what it can do now, so turning sync on, pairing and pausing sit together, out of a list of rows
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThisDeviceCard(library: Library) {
    val sync = library.deviceSync
    val on = rememberPref(library, SyncOnPref)
    val paused = rememberPref(library, SyncPausedPref)
    val name = rememberPref(library, DeviceNamePref)
    val port by sync.boundPort.collectAsState()
    var renaming by remember { mutableStateOf(false) }
    var pairing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val shownName = name.value ?: library.platformDeviceName
    val syncLabel = stringResource(Res.string.devices_sync)
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(Spacing.lg).testTag("this-device"),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onPrimaryContainer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Devices, null, Modifier.size(32.dp))
                Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(shownName, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleLarge)
                        IconButton({ renaming = true }, Modifier.testTag("rename-device")) { Icon(Icons.Default.Edit, stringResource(Res.string.devices_rename)) }
                    }
                    Text(reachLine(on.value, port, paused.value), style = MaterialTheme.typography.bodyMedium)
                }
                Switch(on.value, { on.set(it) }, Modifier.testTag("sync-on").semantics { contentDescription = syncLabel })
            }
            if (on.value) FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                FilledTonalButton({ pairing = true }, Modifier.testTag("pair-device")) {
                    Icon(Icons.Default.Add, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(Res.string.devices_pair))
                }
                OutlinedButton({ sync.syncNow() }, Modifier.testTag("sync-now"), enabled = !paused.value) {
                    Icon(Icons.Default.Sync, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(Res.string.sync_now))
                }
                TextButton({ paused.set(!paused.value) }, Modifier.testTag("sync-pause")) {
                    Icon(if (paused.value) Icons.Default.PlayArrow else Icons.Default.Pause, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(if (paused.value) Res.string.sync_resume else Res.string.sync_pause_short))
                }
            }
        }
    }
    if (renaming) PlaylistNameDialog(
        stringResource(Res.string.devices_name), shownName, stringResource(Res.string.devices_save), Icons.Default.Check,
        onConfirm = { n -> scope.launch { sync.rename(n) }; renaming = false }, onDismiss = { renaming = false },
    )
    if (pairing) PairDialog(library) { pairing = false }
}

@Composable
private fun reachLine(on: Boolean, port: Int?, paused: Boolean): String {
    val address = remember(port) { port?.let { p -> localAddresses().firstOrNull()?.let { if (p == SYNC_PORT) it else "$it:$p" } } }
    return when {
        !on -> stringResource(Res.string.devices_sync_hint)
        port == null -> stringResource(Res.string.sync_starting)
        paused -> stringResource(Res.string.sync_card_paused)
        address == null -> stringResource(Res.string.sync_card_on_no_lan)
        else -> stringResource(Res.string.sync_card_on, address)
    }
}

@Composable
private fun PairedDeviceRows(library: Library) {
    val sync = library.deviceSync
    val overview by remember(sync) { sync.overview() }.collectAsState(null)
    val peers by remember(sync) { sync.peers() }.collectAsState(emptyList())
    var open by remember { mutableStateOf<SyncDevice?>(null) }
    val list = overview?.peers.orEmpty()
    if (overview != null && list.isEmpty()) SettingNote(stringResource(Res.string.devices_none))
    list.forEach { p ->
        Column(Modifier.testTag("device-${p.device.id}")) {
            SettingRow(
                p.device.name, peerLine(p), onClick = { open = p.device },
                leading = { Icon(if (looksLikePhone(p.device.name)) Icons.Default.Smartphone else Icons.Default.Computer, null) },
            )
            p.status.progress?.let { f -> LinearProgressIndicator({ f }, Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter)) }
        }
    }
    open?.let { d -> DeviceDialog(library, d, peers.firstOrNull { it.deviceId == d.id }) { open = null } }
}

// why: one line per device says whether it is there, when it last synced and what still waits, so the list needs no separate status section
@Composable
private fun peerLine(p: PeerOverview): String {
    val s = p.status
    val presence = when {
        s.problem == PeerProblem.UPDATE_THIS -> return stringResource(Res.string.devices_update_this)
        s.problem == PeerProblem.UPDATE_PEER -> return stringResource(Res.string.devices_update_peer)
        s.problem == PeerProblem.NOT_PAIRED_THERE -> return stringResource(Res.string.devices_not_paired_there)
        s.connected -> s.address?.let { stringResource(Res.string.devices_connected, it) } ?: stringResource(Res.string.sync_online)
        p.lastSeenAtMillis != null -> stringResource(Res.string.sync_last_seen, relativeTime(p.lastSeenAtMillis!!))
        s.unreachable -> stringResource(Res.string.devices_unreachable)
        else -> stringResource(Res.string.sync_never_seen)
    }
    val synced = p.lastSyncAtMillis?.let { stringResource(Res.string.sync_last_sync, relativeTime(it)) } ?: stringResource(Res.string.sync_never_synced)
    val pending = listOfNotNull(
        p.toSend?.takeIf { it > 0 }?.let { stringResource(Res.string.sync_to_send, it) },
        s.toReceive.takeIf { it > 0 }?.let { stringResource(Res.string.sync_to_receive, it) },
    ).ifEmpty { listOfNotNull(stringResource(Res.string.sync_up_to_date).takeIf { s.connected && s.caughtUp }) }
    return (listOf("$presence · $synced") + pending).joinToString(" · ")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyncDataChips(library: Library) {
    val sync = library.deviceSync
    val paused = rememberPref(library, SyncPausedPref)
    val overview by remember(sync) { sync.overview() }.collectAsState(null)
    val scope = rememberCoroutineScope()
    FlowRow(
        Modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        SyncType.entries.forEach { type ->
            val on = rememberPref(library, type.onPref)
            val rows = overview?.types?.firstOrNull { it.type == type }?.rows?.takeIf { type != SyncType.HANDOFF }
            val title = stringResource(type.title.first)
            val label = rows?.let { "$title · " + pluralStringResource(Res.plurals.sync_rows, it.toQuantity(), it) } ?: title
            FilterChip(
                on.value, { scope.launch { sync.selection.setSyncs(type, !on.value) } }, { Text(label) },
                Modifier.testTag("sync-type-${type.name.lowercase()}"), enabled = !paused.value,
                leadingIcon = if (on.value) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
            )
        }
    }
    SettingNote(stringResource(Res.string.sync_types_note))
}

// why: plural rules pick by an Int; counts past it read as "many" all the same
private fun Long.toQuantity(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

@Composable
private fun ConnectionRows(library: Library) {
    val port by library.deviceSync.boundPort.collectAsState()
    var guide by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    SettingRow(
        stringResource(Res.string.firewall_title), stringResource(Res.string.firewall_hint, (port ?: SYNC_PORT).toString(), MDNS_PORT.toString()),
        Modifier.testTag("firewall"), onClick = { guide = !guide }, leading = { Icon(Icons.Default.Security, null) },
    ) { Icon(if (guide) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null) }
    if (guide) FirewallGuide(port, Modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.md))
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
    if (checking) NetworkCheckDialog(library) { checking = false }
}

// why: the group stores no device kind, and a guess only picks the icon; Android names carry the model, desktops a host name
private fun looksLikePhone(name: String): Boolean =
    listOf("pixel", "galaxy", "phone", "moto", "xiaomi", "redmi", "oneplus", "tablet", "tab ", "pad", "sm-").any { name.lowercase().contains(it) }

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
    val scanner = LocalQrScanner.current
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
                            SettingRow(f.name, f.host, Modifier.testTag("found-${f.deviceId}"), onClick = { scope.launch { sync.pair(*f.addresses.toTypedArray(), expect = f.deviceId) } })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(address, { address = it }, Modifier.weight(1f).testTag("pair-address"), label = { Text(stringResource(Res.string.pair_address_or_link)) }, singleLine = true)
                            FilledTonalButton({ scope.launch { sync.pairTo(address) } }, enabled = address.isNotBlank()) { Text(stringResource(Res.string.pair_action)) }
                        }
                        // why: ADR 0034, the scan result reopens this dialog through App's pairLink flow, so this one closes first
                        scanner?.let { s ->
                            TextButton({ s.scan(); onDismiss() }, Modifier.testTag("pair-scan")) {
                                Icon(Icons.Default.QrCodeScanner, null)
                                Spacer(Modifier.width(Spacing.sm))
                                Text(stringResource(Res.string.pair_scan))
                            }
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

/** Devices settings, searched from Settings. */
internal val DevicesSearch = listOf(
    SettingEntry(SettingsSection.THIS_DEVICE, Res.string.devices_sync, Res.string.devices_sync_hint),
    SettingEntry(SettingsSection.THIS_DEVICE, Res.string.devices_name),
    SettingEntry(SettingsSection.THIS_DEVICE, Res.string.devices_pair, Res.string.devices_pair_hint),
    SettingEntry(SettingsSection.THIS_DEVICE, Res.string.sync_now, Res.string.sync_now_hint),
    SettingEntry(SettingsSection.THIS_DEVICE, Res.string.sync_pause, Res.string.sync_pause_hint),
    SettingEntry(SettingsSection.PAIRED_DEVICES, Res.string.devices_section_paired),
    SettingEntry(SettingsSection.SYNC_DATA, Res.string.sync_type_settings, Res.string.sync_type_settings_hint),
    SettingEntry(SettingsSection.SYNC_DATA, Res.string.sync_type_subscriptions, Res.string.sync_type_subscriptions_hint),
    SettingEntry(SettingsSection.SYNC_DATA, Res.string.sync_type_playlists, Res.string.sync_type_playlists_hint),
    SettingEntry(SettingsSection.SYNC_DATA, Res.string.sync_type_history, Res.string.sync_type_history_hint),
    SettingEntry(SettingsSection.SYNC_DATA, Res.string.sync_type_queue, Res.string.sync_type_queue_hint),
    SettingEntry(SettingsSection.SYNC_DATA, Res.string.sync_type_extensions, Res.string.sync_type_extensions_hint),
    SettingEntry(SettingsSection.SYNC_DATA, Res.string.sync_type_feed, Res.string.sync_type_feed_hint),
    SettingEntry(SettingsSection.SYNC_DATA, Res.string.sync_type_handoff, Res.string.sync_type_handoff_hint),
    SettingEntry(SettingsSection.CONNECTION, Res.string.firewall_title, Res.string.firewall_search_hint),
    SettingEntry(SettingsSection.CONNECTION, Res.string.devices_addresses, Res.string.devices_addresses_hint),
    SettingEntry(SettingsSection.CONNECTION, Res.string.devices_check, Res.string.devices_check_hint),
)
