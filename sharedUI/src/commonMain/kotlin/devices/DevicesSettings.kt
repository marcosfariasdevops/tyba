package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.NetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PairLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PairingFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PairingState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerOverview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RowKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SYNC_PORT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOverview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.localAddresses
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.localNetwork
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HoldLanding
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalQrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PairRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlaylistNameDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.QrCode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.landsOn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_address_lan
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_address_vpn
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_battery_ask
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_battery_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_battery_ok
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_clock_differs
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_connected
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network_always
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network_automatic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network_no_wifi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network_paused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network_paused_saver
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network_vpn_only
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network_wifi_list
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_no_identity
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_not_paired_there
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_relay_metered
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_relay_proxy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_relays
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_rename
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_this_addresses
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_unreachable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_update_peer
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_update_this
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_action
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_address_or_link
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_again
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_check
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_compare
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_compare_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_connecting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_failed_closed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_failed_declined
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_failed_mismatch
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_failed_protocol
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_failed_timeout
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_failed_unreachable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_failed_version
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_link_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_link_confirm_action
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_link_invalid
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_match
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_no_match
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_qr
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_qr_description
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_searching
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_waiting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_card_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_card_on_no_lan
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_card_paused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_last_seen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_last_sync
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_never_seen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_never_synced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_online
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_pause_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_resume
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_rows
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_starting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_to_receive
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_to_send
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_tunnels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_up_to_date
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchJoinRow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_relay_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_sync_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.pair_scan
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What Settings › Devices, sync & backup asks of its ViewModel; each is one of [DevicesViewModel]'s functions. */
internal class DevicesEvents(
    val onSyncOn: (Boolean) -> Unit,
    val onPaused: (Boolean) -> Unit,
    val onRename: (String) -> Unit,
    val onSyncNow: () -> Unit,
    val onReachable: (Boolean) -> Unit,
    val onPolicy: (SyncNetworkPolicy) -> Unit,
    val onWifiNetworks: (List<String>) -> Unit,
    val onVpn: (Boolean) -> Unit,
    val onRelay: (Boolean) -> Unit,
    val onSyncType: (SyncType, Boolean) -> Unit,
    val onOpen: (String) -> Unit,
    val onClose: () -> Unit,
    val onCheck: (String) -> Unit,
    val onAddress: (String, String) -> Unit,
    val onRemove: (String) -> Unit,
    val onRestore: (List<RowKey>) -> Unit,
    val onDiscard: (List<RowKey>) -> Unit,
    /** Opens Watch together's link entry, from App. */
    val onJoinWatch: () -> Unit,
)

/**
 * Settings › Devices, sync & backup, with [pages], the tiles of its other pages, last: [state] and [events] are [DevicesViewModel]'s, [pairing] and [pairingEvents] [PairingViewModel]'s, for the pairing and connection-check dialogs.
 * why: [pairing] is read only while a dialog is open, so discovery, the pair link and the device list are not collected for a page that shows neither
 */
@Composable
internal fun DevicesSettings(
    state: DevicesUiState,
    events: DevicesEvents,
    pairing: @Composable () -> PairingUiState,
    pairingEvents: PairingEvents,
    shown: SettingsSection?,
    pages: @Composable () -> Unit = {},
) {
    DisposableEffect(requestedDevicePage.value) {
        requestedDevicePage.value?.let {
            events.onOpen(it)
            requestedDevicePage.value = null
        }
        onDispose {}
    }
    // why: a search hit is a row of the category's page, which a device's own page covers
    val hit = LocalSettingFocus.current.target
    DisposableEffect(hit) {
        if (hit != null && state.open != null) events.onClose()
        onDispose {}
    }
    HoldLanding(hit != null && state.open != null)
    val overview = state.overview
    val open = overview?.peers?.firstOrNull { it.device.id == state.open }
    if (open != null) return DevicePage(open, state, events)
    // why: the device was removed while its page was open
    DisposableEffect(overview, state.open) {
        if (overview != null && state.open != null) events.onClose()
        onDispose {}
    }
    Section(SettingsSection.THIS_DEVICE, shown) {
        ThisDeviceCard(state, events, pairing, pairingEvents)
        LocalBackgroundReach.current?.let {
            ReachableRows(state, events, it)
            NetworkPolicyRows(state, events, it)
        }
        NetworkPauseNote(state.net)
        RelaySwitch(state, events)
    }
    Section(SettingsSection.PAIRED_DEVICES, shown) { PairedDeviceRows(overview, events.onOpen) }
    Section(SettingsSection.SYNC_DATA, shown) {
        SyncReviewNotices(state.review, events.onRestore, events.onDiscard)
        SyncDataChips(state, events)
    }
    Section(SettingsSection.CONNECTION, shown) {
        ConnectionRows(state)
        WatchJoinRow(events.onJoinWatch, enabled = state.available)
    }
    pages()
}

internal val SyncType.setting: Setting
    get() = when (this) {
        SyncType.SETTINGS -> Setting.syncTypeSettings
        SyncType.SUBSCRIPTIONS -> Setting.syncTypeSubscriptions
        SyncType.PLAYLISTS -> Setting.syncTypePlaylists
        SyncType.HISTORY -> Setting.syncTypeHistory
        SyncType.QUEUE -> Setting.syncTypeQueue
        SyncType.EXTENSIONS -> Setting.syncTypeExtensions
        SyncType.FEED -> Setting.syncTypeFeed
        SyncType.HANDOFF -> Setting.syncTypeHandoff
    }

// why: one card holds what this device is and what it can do now, so turning sync on, pairing and pausing sit together, out of a list of rows
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThisDeviceCard(state: DevicesUiState, events: DevicesEvents, pairing: @Composable () -> PairingUiState, pairingEvents: PairingEvents) {
    // why: the switch may be stored on by a build that could sync
    val on = state.available && state.syncOn
    val paused = state.paused
    val port = state.port
    var renaming by remember { mutableStateOf(false) }
    var pairingOpen by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    val addresses = remember(port) { port?.let { p -> localNetwork().filter { ':' !in it.address }.map { it to if (p == SYNC_PORT) it.address else "${it.address}:$p" } }.orEmpty() }
    val shownName = state.name
    val syncLabel = stringResource(Setting.devicesSync.title)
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
                        IconAction(Icons.Default.Edit, stringResource(Res.string.devices_rename), { renaming = true }, Modifier.landsOn(Setting.devicesName).testTag("rename-device"))
                    }
                    val line = when {
                        !state.available -> stringResource(Res.string.devices_unavailable)
                        on && state.noIdentity -> stringResource(Res.string.devices_no_identity)
                        else -> reachLine(on, port, paused)
                    }
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
                Switch(on, { events.onSyncOn(it) }, Modifier.landsOn(Setting.devicesSync).testTag("sync-on").semantics { contentDescription = syncLabel }, enabled = state.available)
            }
            if (on) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    FilledTonalButton({ pairingOpen = true }, Modifier.landsOn(Setting.devicesPair).testTag("pair-device")) {
                        Icon(Icons.Default.Add, null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(Setting.devicesPair.title))
                    }
                    OutlinedButton({ events.onSyncNow() }, Modifier.landsOn(Setting.syncNow).testTag("sync-now"), enabled = !paused) {
                        Icon(Icons.Default.Sync, null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(Setting.syncNow.title))
                    }
                    TextButton({ events.onPaused(!paused) }, Modifier.landsOn(Setting.syncPause).testTag("sync-pause")) {
                        Icon(if (paused) Icons.Default.PlayArrow else Icons.Default.Pause, null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(if (paused) Res.string.sync_resume else Res.string.sync_pause_short))
                    }
                }
            }
            if (on && addresses.isNotEmpty()) {
                Text(stringResource(Res.string.devices_this_addresses), Modifier.landsOn(Setting.devicesAddresses), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    addresses.forEach { (a, text) -> CopyChip(stringResource(if (a.vpn) Res.string.devices_address_vpn else Res.string.devices_address_lan), text, onContainer = true) }
                }
            }
            if (on) CheckButton(running = false, onContainer = true, modifier = Modifier.landsOn(Setting.devicesCheck).testTag("check-connection")) { checking = true }
        }
    }
    if (checking) NetworkCheckDialog(pairing().check, pairingEvents) { checking = false }
    if (renaming) {
        PlaylistNameDialog(
            stringResource(Setting.devicesName.title),
            shownName,
            stringResource(Res.string.devices_save),
            Icons.Default.Check,
            onConfirm = { n ->
                events.onRename(n)
                renaming = false
            },
            onDismiss = { renaming = false },
        )
    }
    if (pairingOpen) PairDialog(pairing(), pairingEvents) { pairingOpen = false }
}

// why: only where the platform can keep running in the background (Android, ADR 0007); asking for the battery exemption happens when the switch is turned on, never earlier
@Composable
private fun ReachableRows(state: DevicesUiState, events: DevicesEvents, reach: BackgroundReach) {
    val on = state.net.reachable
    val exempt by reach.batteryExempt.collectAsStateWithLifecycle()
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    Box(Modifier.testTag("reachable")) {
        SwitchRow(Setting.devicesReachable, on) { v ->
            events.onReachable(v)
            if (v && !exempt) reach.requestBatteryExemption()
        }
    }
    if (on) {
        SettingRow(
            Setting.devicesBattery,
            stringResource(if (exempt) Res.string.devices_battery_ok else Res.string.devices_battery_off),
            Modifier.testTag("battery"),
        ) {
            if (!exempt) TextButton({ reach.requestBatteryExemption() }, Modifier.testTag("battery-ask")) { Text(stringResource(Res.string.devices_battery_ask)) }
        }
        SettingRow(Setting.devicesBatteryHelp, modifier = Modifier.testTag("battery-help"), onClick = { uri.openWeb(DONT_KILL_MY_APP) })
    }
}

// why: which networks sync may use is an Android matter (docs/sync.md); the Wi-Fi name needs the location permission, so picking the list or adding a network asks for it first
@Composable
private fun NetworkPolicyRows(state: DevicesUiState, events: DevicesEvents, reach: BackgroundReach) {
    val policy = state.net.policy
    val networks = state.net.wifiNetworks
    val allowed by reach.wifiNameAllowed.collectAsStateWithLifecycle()
    val current = state.net.network
    val options = listOf(
        SyncNetworkPolicy.AUTOMATIC to stringResource(Res.string.devices_network_automatic),
        SyncNetworkPolicy.WIFI_LIST to stringResource(Res.string.devices_network_wifi_list),
        SyncNetworkPolicy.ALWAYS to stringResource(Res.string.devices_network_always),
    )
    Box(Modifier.testTag("sync-network")) {
        ChoiceRow(Setting.devicesNetwork, options, policy) { v ->
            events.onPolicy(v)
            if (v == SyncNetworkPolicy.WIFI_LIST && !allowed) reach.requestWifiName()
        }
    }
    if (policy == SyncNetworkPolicy.WIFI_LIST) {
        networks.forEachIndexed { i, name ->
            SettingRow(name, modifier = Modifier.then(if (i == 0) Modifier.landsOn(Setting.devicesNetworkWifi) else Modifier).testTag("wifi-$name")) {
                IconAction(Icons.Default.Close, stringResource(Res.string.devices_remove), { events.onWifiNetworks(networks - name) }, Modifier.testTag("wifi-remove-$name"))
            }
        }
        val ssid = current.wifi
        Box(Modifier.testTag("wifi-add")) {
            SettingRow(
                Setting.devicesNetworkAdd,
                stringResource(Res.string.devices_network_no_wifi).takeIf { ssid == null && allowed },
                onClick = {
                    when {
                        ssid != null -> if (ssid !in networks) events.onWifiNetworks(networks + ssid)
                        !allowed -> reach.requestWifiName()
                    }
                },
            ) { Icon(Icons.Default.Add, null) }
        }
        SwitchRow(Setting.devicesNetworkVpn, state.net.vpn, onChange = events.onVpn)
    }
}

/** Says why sync waits on this network; also on iOS, which follows the automatic policy and offers no choice of it. */
@Composable
private fun NetworkPauseNote(net: NetworkUiState) {
    val state = when (net.verdict) {
        NetworkVerdict.NONE -> if (net.network.powerSave) Res.string.devices_network_paused_saver else Res.string.devices_network_paused
        NetworkVerdict.MANUAL_ONLY -> Res.string.devices_network_vpn_only
        NetworkVerdict.ALL -> null
    }
    if (state != null) Box(Modifier.testTag("sync-network-state")) { SettingNote(stringResource(state)) }
}

private const val DONT_KILL_MY_APP = "https://dontkillmyapp.com"

@Composable
private fun RelaySwitch(state: DevicesUiState, events: DevicesEvents) {
    val hint = stringResource(
        when {
            !state.available -> Res.string.devices_unavailable
            state.proxied -> Res.string.devices_relay_proxy
            state.relayOn && !state.relayAllowed -> Res.string.devices_relay_metered
            else -> CoreRes.string.devices_relay_hint
        },
    )
    SwitchRow(Setting.devicesRelay, state.available && state.relayOn, enabled = state.available && state.syncOn, hint = hint, onChange = events.onRelay)
}

@Composable
private fun reachLine(on: Boolean, port: Int?, paused: Boolean): String {
    val address = remember(port) { port?.let { p -> localAddresses().firstOrNull()?.let { if (p == SYNC_PORT) it else "$it:$p" } } }
    return when {
        !on -> stringResource(CoreRes.string.devices_sync_hint)
        port == null -> stringResource(Res.string.sync_starting)
        paused -> stringResource(Res.string.sync_card_paused)
        address == null -> stringResource(Res.string.sync_card_on_no_lan)
        else -> stringResource(Res.string.sync_card_on, address)
    }
}

@Composable
private fun PairedDeviceRows(overview: SyncOverview?, onOpen: (String) -> Unit) {
    val list = overview?.peers.orEmpty()
    if (overview != null && list.isEmpty()) SettingNote(stringResource(Res.string.devices_none))
    list.forEach { p ->
        Column(Modifier.testTag("device-${p.device.id}")) {
            SettingRow(
                p.device.name,
                peerLine(p),
                onClick = { onOpen(p.device.id) },
                leading = { Icon(deviceIcon(p), null) },
            ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            p.status.progress?.let { f -> LinearProgressIndicator({ f }, Modifier.fillMaxWidth().padding(horizontal = TileInset)) }
        }
    }
}

// why: one line per device says whether it is there, when it last synced and what still waits, so the list needs no separate status section
@Composable
private fun peerLine(p: PeerOverview): String {
    val s = p.status
    val presence = peerPresence(p) ?: return peerProblem(p)
    val synced = p.lastSyncAtMillis?.let { stringResource(Res.string.sync_last_sync, relativeTime(it)) } ?: stringResource(Res.string.sync_never_synced)
    val pending = listOfNotNull(
        p.toSend?.takeIf { it > 0 }?.let { stringResource(Res.string.sync_to_send, it) },
        s.toReceive.takeIf { it > 0 }?.let { stringResource(Res.string.sync_to_receive, it) },
    ).ifEmpty { listOfNotNull(stringResource(Res.string.sync_up_to_date).takeIf { s.connected && s.caughtUp }) }
    val relay = listOfNotNull(
        p.tunnels.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.sync_tunnels, it, it) },
        stringResource(Res.string.devices_relays).takeIf { p.relays },
    )
    return (listOf("$presence · $synced") + pending + relay).joinToString(" · ")
}

/** The text of a peer's problem, or "" with none. */
@Composable
internal fun peerProblem(p: PeerOverview): String = when (p.status.problem) {
    PeerProblem.UPDATE_THIS -> stringResource(Res.string.devices_update_this)
    PeerProblem.UPDATE_PEER -> stringResource(Res.string.devices_update_peer)
    PeerProblem.NOT_PAIRED_THERE -> stringResource(Res.string.devices_not_paired_there)
    PeerProblem.CLOCK_DIFFERS -> stringResource(Res.string.devices_clock_differs)
    null -> ""
}

/** Whether a peer is there, or when it was last seen; null when it has a problem, which [peerProblem] says instead. Shared by the Devices list and the tray. */
@Composable
internal fun peerPresence(p: PeerOverview): String? = when (p.state) {
    PeerState.PROBLEM, PeerState.PAUSED -> null
    PeerState.SYNCING, PeerState.CONNECTED -> p.status.address?.let { stringResource(Res.string.devices_connected, it) } ?: stringResource(Res.string.sync_online)
    PeerState.LAST_SEEN -> stringResource(Res.string.sync_last_seen, relativeTime(checkNotNull(p.lastSeenAtMillis)))
    PeerState.UNREACHABLE -> stringResource(Res.string.devices_unreachable)
    PeerState.NEVER_SEEN -> stringResource(Res.string.sync_never_seen)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyncDataChips(state: DevicesUiState, events: DevicesEvents) {
    FlowRow(
        Modifier.groupTile().padding(horizontal = TileInset, vertical = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        SyncType.entries.forEach { type ->
            val on = type in state.syncedTypes
            val rows = state.overview?.types?.firstOrNull { it.type == type }?.rows?.takeIf { type != SyncType.HANDOFF }
            val title = stringResource(type.setting.title)
            val label = rows?.let { "$title · " + pluralStringResource(Res.plurals.sync_rows, it.toQuantity(), it) } ?: title
            FilterChip(
                on,
                { events.onSyncType(type, !on) },
                { Text(label) },
                Modifier.landsOn(type.setting).testTag("sync-type-${type.name.lowercase()}"),
                enabled = !state.paused,
                leadingIcon = if (on) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
            )
        }
    }
}

// why: plural rules pick by an Int; counts past it read as "many" all the same
private fun Long.toQuantity(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

@Composable
private fun ConnectionRows(state: DevicesUiState) {
    val port = state.port
    var guide by remember { mutableStateOf(false) }
    SettingRow(
        Setting.firewallTitle,
        stringResource(Res.string.firewall_hint, (port ?: SYNC_PORT).toString(), MDNS_PORT.toString()),
        Modifier.testTag("firewall"),
        onClick = { guide = !guide },
        leading = { Icon(Icons.Default.Security, null) },
    ) { Icon(if (guide) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null) }
    if (guide) FirewallGuide(port, Modifier.groupTile().padding(horizontal = TileInset, vertical = Spacing.md))
}

/**
 * [request]: a link the platform pushed (docs/sync.md); an opened one asks "Pair with ...?" before the server starts and dials, a scanned one pairs at once; a link that cannot be read shows an error and starts nothing.
 * [pairing] and [events] are [PairingViewModel]'s.
 */
@Composable
internal fun PairDialog(pairing: PairingUiState, events: PairingEvents, request: PairRequest? = null, onDismiss: () -> Unit) {
    val scanner = LocalQrScanner.current
    val state = pairing.pair.pairing
    var address by remember { mutableStateOf("") }
    val qr = pairing.pair.link
    var checking by remember { mutableStateOf(false) }
    // why: a link opened from outside (a web page, another app) must not start the server and dial without the user's say
    val link = remember(request) { request?.let { PairLink.parse(it.link) } }
    val invalid = request != null && link == null
    val asked = link.takeIf { request?.scanned == false }
    var confirmed by remember(request) { mutableStateOf(false) }
    val started = !invalid && (asked == null || confirmed)
    DisposableEffect(started) {
        if (started) events.onOpen(request?.link?.takeIf { request.scanned || asked != null })
        onDispose {}
    }
    DisposableEffect(Unit) { onDispose { events.onClose() } }
    if (invalid) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(Res.string.pair_title), Modifier.semantics { heading() }) },
            text = { Text(stringResource(Res.string.pair_link_invalid), Modifier.testTag("pair-invalid")) },
            confirmButton = { TextButton(onDismiss, Modifier.testTag("pair-invalid-close")) { Text(stringResource(Res.string.pair_close)) } },
        )
        return
    }
    if (asked != null && !confirmed) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(Res.string.pair_title), Modifier.semantics { heading() }) },
            text = { Text(stringResource(Res.string.pair_link_confirm, asked.name, asked.addresses.firstOrNull().orEmpty())) },
            confirmButton = { FilledTonalButton({ confirmed = true }, Modifier.testTag("pair-confirm")) { Text(stringResource(Res.string.pair_link_confirm_action)) } },
            dismissButton = { TextButton(onDismiss, Modifier.testTag("pair-cancel")) { Text(stringResource(CoreRes.string.common_cancel)) } },
        )
        return
    }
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
                        val others = pairing.pair.others
                        if (others.isEmpty()) {
                            Text(stringResource(Res.string.pair_searching), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        others.forEach { f ->
                            SettingRow(f.name, f.host, Modifier.testTag("found-${f.deviceId}"), onClick = { events.onPairFound(f) })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(address, { address = it }, Modifier.weight(1f).testTag("pair-address"), label = { Text(stringResource(Res.string.pair_address_or_link)) }, singleLine = true)
                            FilledTonalButton({ events.onPairTo(address) }, enabled = address.isNotBlank()) { Text(stringResource(Res.string.pair_action)) }
                        }
                        // why: docs/sync.md, the scan result reopens this dialog through App's pairLink flow, so this one closes first
                        scanner?.let { s ->
                            TextButton({
                                s.scan()
                                onDismiss()
                            }, Modifier.testTag("pair-scan")) {
                                Icon(Icons.Default.QrCodeScanner, null)
                                Spacer(Modifier.width(Spacing.sm))
                                Text(stringResource(CoreRes.string.pair_scan))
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
                            s.code.chunked(3).joinToString(" "),
                            Modifier.fillMaxWidth().testTag("pair-code"),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Medium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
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
            when (val s = state) {
                is PairingState.Compare -> ConfirmButton(stringResource(Res.string.pair_match), Icons.Default.Check, { events.onAnswer(s.peerId, true) }, Modifier.testTag("pair-match"))
                is PairingState.Failed if s.reason != PairingFailure.UNAVAILABLE -> ConfirmButton(stringResource(Res.string.pair_again), Icons.Default.Refresh, { events.onOpen(null) })
                else -> ConfirmButton(stringResource(Res.string.pair_close), Icons.Default.Close, onDismiss)
            }
        },
        dismissButton = {
            when (val s = state) {
                is PairingState.Compare -> TextButton({ events.onAnswer(s.peerId, false) }) { Text(stringResource(Res.string.pair_no_match)) }
                is PairingState.Failed -> if (s.reason != PairingFailure.UNAVAILABLE) TextButton({ checking = true }, Modifier.testTag("pair-check")) { Text(stringResource(Res.string.pair_check)) }
                is PairingState.Paired, null, PairingState.Open -> {}
                else -> TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) }
            }
        },
    )
    if (checking) NetworkCheckDialog(pairing.check, events) { checking = false }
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
        PairingFailure.UNAVAILABLE -> Res.string.devices_unavailable
        PairingFailure.SECRET_STORE -> Res.string.devices_no_identity
    }
