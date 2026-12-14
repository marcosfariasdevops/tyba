package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.AddressSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.KnownAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerOverview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SYNC_PROTOCOL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.connectionCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_not_listening
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_not_listening_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_actions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_address_lan
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_address_last
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_address_vpn
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_addresses_copy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_app
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_app_other_protocol
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_app_protocol
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_app_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_check
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_check_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_checking
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_connected_now
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_copied
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_last_connected
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_last_counts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_last_counts_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_last_sync
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_never
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_paired_at
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_relays_no
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_relays_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_relays_yes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_remove_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_remove_this
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_remove_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_section_paired
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_syncs_nothing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_syncs_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_unknown_yet
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_vpn_address
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_vpn_address_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_never_synced
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource

/** A device the tray or another screen asks Settings › Devices to open the page of; the page takes it and clears it. */
internal val requestedDevicePage = mutableStateOf<String?>(null)

/** The icon of a paired device: a phone for Android, a computer otherwise. */
internal fun deviceIcon(p: PeerOverview): ImageVector = if (p.details.platform?.startsWith("Android") ?: looksLikePhone(p.device.name)) Icons.Default.Smartphone else Icons.Default.Computer

// why: before a peer's hello said its platform, a name guess picks the icon; Android names carry the model, desktops a host name
private fun looksLikePhone(name: String): Boolean = listOf("pixel", "galaxy", "phone", "moto", "xiaomi", "redmi", "oneplus", "tablet", "tab ", "pad", "sm-").any { name.lowercase().contains(it) }

/**
 * Settings › Devices › one paired device (#83): what it is, how it is reached and what it syncs, a check of its addresses,
 * its VPN address and Remove. A "Your devices" trail leads back, as does Back.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun DevicePage(library: Library, peer: PeerOverview, onBack: () -> Unit) {
    BackHandler { onBack() }
    Column(Modifier.testTag("device-page")) {
        // why: a trail, not a second back arrow under the phone's app bar
        Row(Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.devices_section_paired),
                Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onBack).padding(Spacing.xs).testTag("device-trail"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(peer.device.name, Modifier.padding(start = Spacing.xs), style = MaterialTheme.typography.titleSmall)
        }
        SettingsGroup {
            Box(Modifier.groupTile().padding(Spacing.gutter)) { DeviceTitle(peer) }
            Box(Modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.md)) { DeviceFacts(library, peer) }
        }
        SectionHeader(stringResource(Res.string.devices_actions), Spacing.lg + Spacing.gutter)
        SettingsGroup { Box(Modifier.groupTile().padding(Spacing.gutter)) { DeviceActions(library, peer, onBack) } }
    }
}

@Composable
private fun DeviceTitle(p: PeerOverview) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        Icon(deviceIcon(p), null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
    Column(Modifier.padding(start = Spacing.lg).weight(1f)) {
        Text(p.device.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        p.details.platform?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(
            peerPresence(p) ?: peerProblem(p),
            style = MaterialTheme.typography.bodyMedium,
            color = when (p.state) {
                PeerState.PROBLEM -> MaterialTheme.colorScheme.error
                PeerState.SYNCING, PeerState.CONNECTED -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceFacts(library: Library, p: PeerOverview) {
    val sync = library.deviceSync
    val found by sync.found.collectAsState()
    val peers by remember(sync) { sync.peers() }.collectAsState(emptyList())
    val stored = peers.firstOrNull { it.deviceId == p.device.id }
    val addresses by produceState(emptyList<KnownAddress>(), found, stored) { value = sync.knownAddresses(p.device.id) }
    val d = p.details
    val unknown = stringResource(Res.string.devices_unknown_yet)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        FactLabel(stringResource(Res.string.devices_addresses_copy))
        if (addresses.isEmpty()) Text(unknown, style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) { addresses.forEach { CopyChip(stringResource(it.source.short), it.address) } }
        if (p.device.addedAtMillis > 0) Fact(stringResource(Res.string.devices_paired_at), dateText(p.device.addedAtMillis))
        Fact(
            stringResource(Res.string.devices_last_connected),
            when {
                p.status.connected -> stringResource(Res.string.devices_connected_now)
                else -> p.lastSeenAtMillis?.let { relativeTime(it) } ?: stringResource(Res.string.devices_never)
            },
        )
        Fact(stringResource(Res.string.devices_last_sync), p.lastSyncAtMillis?.let { relativeTime(it) } ?: stringResource(Res.string.sync_never_synced))
        if (d.connectedAtMillis != null) Fact(stringResource(Res.string.devices_last_counts_title), stringResource(Res.string.devices_last_counts, d.sent.toString(), d.received.toString()))
        val relays = if (p.status.connected) p.relays else d.relays
        Fact(
            stringResource(Res.string.devices_relays_title),
            when (relays) {
                true -> stringResource(Res.string.devices_relays_yes)
                false -> stringResource(Res.string.devices_relays_no)
                null -> unknown
            },
        )
        Fact(stringResource(Res.string.devices_app_title), appLine(d.app, d.protocol) ?: unknown)
        FactLabel(stringResource(Res.string.devices_syncs_title))
        val syncs = d.syncs
        when {
            syncs == null -> Text(unknown, style = MaterialTheme.typography.bodyMedium)

            syncs.isEmpty() -> Text(stringResource(Res.string.devices_syncs_nothing), style = MaterialTheme.typography.bodyMedium)

            else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SyncType.entries.filter { it in syncs }.forEach { t ->
                    Text(
                        stringResource(t.setting.title),
                        Modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = Spacing.sm, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun appLine(app: String?, protocol: Int?): String? {
    protocol ?: return null
    val line = if (app != null) stringResource(Res.string.devices_app, app, protocol.toString()) else stringResource(Res.string.devices_app_protocol, protocol.toString())
    return if (protocol == SYNC_PROTOCOL) line else stringResource(Res.string.devices_app_other_protocol, line, SYNC_PROTOCOL.toString())
}

private fun dateText(millis: Long): String = localizedDate(localDateOf(millis, TimeZone.currentSystemDefault()), TextLength.MEDIUM)

private val AddressSource.short
    get() = when (this) {
        AddressSource.MANUAL -> Res.string.devices_address_vpn
        AddressSource.FOUND -> Res.string.devices_address_lan
        AddressSource.LAST -> Res.string.devices_address_last
    }

@Composable
private fun FactLabel(text: String) = Text(text, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

@Composable
private fun Fact(title: String, value: String) = Column(Modifier.padding(top = Spacing.xs)) {
    Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.bodyMedium)
}

/** An address as a chip: [kind] then the address; tapping copies the address, and the chip says so for a moment. [onContainer]: drawn on a coloured card. */
@Composable
internal fun CopyChip(kind: String, address: String, onContainer: Boolean = false) {
    val copyText = rememberTextCopier()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }
    val tint = LocalContentColor.current
    AssistChip(
        {
            copyText(address)
            copied = true
        },
        { Text(if (copied) stringResource(Res.string.devices_copied) else "$kind  $address", fontFamily = if (copied) null else FontFamily.Monospace) },
        Modifier.testTag("copy-$address"),
        leadingIcon = { Icon(if (copied) Icons.Default.Check else Icons.Default.ContentCopy, null, Modifier.size(AssistChipDefaults.IconSize)) },
        colors = if (onContainer) AssistChipDefaults.assistChipColors(labelColor = tint, leadingIconContentColor = tint) else AssistChipDefaults.assistChipColors(),
        border = AssistChipDefaults.assistChipBorder(true, borderColor = if (onContainer) tint.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant),
    )
}

/** Check connection with a spinner while it runs; [onContainer]: drawn on a coloured card. */
@Composable
internal fun CheckButton(running: Boolean, modifier: Modifier = Modifier, onContainer: Boolean = false, onClick: () -> Unit) = OutlinedButton(
    onClick,
    modifier,
    enabled = !running,
    colors = if (onContainer) ButtonDefaults.outlinedButtonColors(contentColor = LocalContentColor.current) else ButtonDefaults.outlinedButtonColors(),
) {
    if (running) {
        CircularProgressIndicator(Modifier.size(ButtonDefaults.IconSize), strokeWidth = 2.dp)
    } else {
        Icon(Icons.Default.NetworkCheck, null, Modifier.size(ButtonDefaults.IconSize))
    }
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(stringResource(if (running) Res.string.devices_checking else Res.string.devices_check))
}

@Composable
private fun DeviceActions(library: Library, p: PeerOverview, onRemoved: () -> Unit) {
    val sync = library.deviceSync
    val scope = rememberCoroutineScope()
    val peers by remember(sync) { sync.peers() }.collectAsState(emptyList())
    val saved = peers.firstOrNull { it.deviceId == p.device.id }?.address.orEmpty()
    var address by remember(p.device.id, saved) { mutableStateOf(saved) }
    var removing by remember { mutableStateOf(false) }
    val check = remember(sync) { sync.connectionCheck(scope) }
    val st by check.state.collectAsState()
    val port by sync.boundPort.collectAsState()
    val dc = st.devices[p.device.id]
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        CheckButton(st.running, modifier = Modifier.testTag("device-check")) { check.start(listOf(p.device.id)) }
        if (st.started) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (port == null) {
                    CheckLine(Mark.FAIL, stringResource(Res.string.check_not_listening), stringResource(Res.string.check_not_listening_hint))
                } else if (dc?.addresses?.isEmpty() == true) {
                    CheckLine(Mark.FAIL, stringResource(Res.string.devices_check_none))
                } else {
                    DeviceLines(p.device, dc, heading = false)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OutlinedTextField(
                address,
                { address = it },
                Modifier.weight(1f).testTag("device-address"),
                singleLine = true,
                label = { Text(stringResource(Res.string.devices_vpn_address)) },
                supportingText = { Text(stringResource(Res.string.devices_vpn_address_hint)) },
            )
            TextButton({ scope.launch { sync.setAddress(p.device.id, address) } }, Modifier.testTag("device-address-save"), enabled = address.trim() != saved) {
                Text(stringResource(Res.string.devices_save))
            }
        }
        TextButton({ removing = true }, Modifier.testTag("device-remove")) { Text(stringResource(Res.string.devices_remove_this), color = MaterialTheme.colorScheme.error) }
    }
    if (removing) {
        ConfirmDialog(
            stringResource(Res.string.devices_remove_title, p.device.name),
            stringResource(Res.string.devices_remove),
            onConfirm = {
                scope.launch {
                    sync.remove(p.device.id)
                    onRemoved()
                }
            },
            onDismiss = { removing = false },
            text = stringResource(Res.string.devices_remove_body),
            destructive = true,
        )
    }
}
