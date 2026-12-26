package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.AddressSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.LocalAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.Probe
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.Reach
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.localNetwork
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_again
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_discovery_found
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_discovery_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_discovery_none_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_discovery_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_discovery_off_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_fail
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_invalid
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_lan
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_listening
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_local_network_refused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_local_network_refused_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_looking
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_no_address
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_no_address_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_no_lan
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_no_lan_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_no_route
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_not_listening
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_not_listening_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_not_tyba
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_ok
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_other_address
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_other_device
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_qemu_nat
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_qemu_nat_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_reachable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_refused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_source_found
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_source_last
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_source_manual
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_test
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_test_address
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_test_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_this_device
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_timed_out
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_unknown_host
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_vpn
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_vpn_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.check_warn
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_section_this
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal enum class Mark { OK, WARN, FAIL, PENDING }

/** One line of the check: a mark, what was checked and what was found. */
@Composable
// why: most of the 20 calls pass detail positionally after the title, which a modifier before it would break
@Suppress("ModifierParameter")
internal fun CheckLine(mark: Mark, title: String, detail: String? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
        val s = Modifier.size(20.dp)
        when (mark) {
            Mark.OK -> Icon(Icons.Default.CheckCircle, stringResource(Res.string.check_ok), s, tint = MaterialTheme.colorScheme.primary)
            Mark.WARN -> Icon(Icons.Default.Warning, stringResource(Res.string.check_warn), s, tint = MaterialTheme.colorScheme.tertiary)
            Mark.FAIL -> Icon(Icons.Default.Error, stringResource(Res.string.check_fail), s, tint = MaterialTheme.colorScheme.error)
            Mark.PENDING -> CircularProgressIndicator(s, strokeWidth = 2.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Settings › Devices, sync & backup › Check the connection (docs/sync.md): what works between this device and its group, and what does not. [state] and [events] are [PairingViewModel]'s. */
@Composable
internal fun NetworkCheckDialog(state: NetworkCheckUiState, events: PairingEvents, onDismiss: () -> Unit) {
    val port = state.port
    val discovering = state.discovering
    val found = state.found
    val devices = state.devices
    var round by remember { mutableIntStateOf(0) }
    val network = remember(round, port) { localNetwork() }
    val st = state.check
    var typed by remember { mutableStateOf("") }
    // why: each opened dialog runs its own check, from nothing, and stops it once closed
    DisposableEffect(Unit) {
        events.onCheckOpen()
        onDispose { events.onCheckClose() }
    }
    DisposableEffect(round, devices) {
        events.onCheckDevices(devices.map { it.id })
        onDispose {}
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.check_title), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("network-check"), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                CheckHeading(stringResource(CoreRes.string.devices_section_this))
                val p = port
                if (p != null) {
                    CheckLine(Mark.OK, stringResource(Res.string.check_listening, p.toString()))
                } else {
                    CheckLine(Mark.FAIL, stringResource(Res.string.check_not_listening), stringResource(Res.string.check_not_listening_hint))
                }
                NetworkLines(network)
                when {
                    p == null -> {}
                    state.localNetworkRefused -> CheckLine(Mark.FAIL, stringResource(Res.string.check_local_network_refused), stringResource(Res.string.check_local_network_refused_hint), Modifier.testTag("check-refused"))
                    !discovering -> CheckLine(Mark.FAIL, stringResource(Res.string.check_discovery_off), stringResource(Res.string.check_discovery_off_hint))
                    found.isEmpty() -> CheckLine(Mark.WARN, stringResource(Res.string.check_discovery_none), stringResource(Res.string.check_discovery_none_hint))
                    else -> CheckLine(Mark.OK, stringResource(Res.string.check_discovery_found, found.size.toString()), found.joinToString { it.name })
                }
                devices.forEach { d -> DeviceLines(d, st.devices[d.id]) }
                CheckHeading(stringResource(Res.string.check_test_title))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(typed, {
                        typed = it
                        events.onClearTyped()
                    }, Modifier.weight(1f).testTag("check-address"), label = { Text(stringResource(Res.string.check_test_address)) }, singleLine = true)
                    FilledTonalButton(
                        { events.onProbe(typed) },
                        Modifier.testTag("check-test"),
                        enabled = typed.isNotBlank() && port != null && st.typed.let { it == null || it.result != null },
                    ) { Text(stringResource(Res.string.check_test)) }
                }
                st.typed?.let { t ->
                    val result = t.result
                    if (result == null) CheckLine(Mark.PENDING, t.address) else ProbeLine(result, expected = null)
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.pair_close)) } },
        dismissButton = {
            TextButton({
                round++
                events.onClearTyped()
            }, Modifier.testTag("check-again")) { Text(stringResource(Res.string.check_again)) }
        },
    )
}

@Composable
private fun CheckHeading(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)

@Composable
private fun NetworkLines(network: List<LocalAddress>) {
    val lan = network.filter { it.lan }
    val vpn = network.filter { it.vpn }
    if (lan.isEmpty()) CheckLine(Mark.FAIL, stringResource(Res.string.check_no_lan), stringResource(Res.string.check_no_lan_hint))
    lan.forEach { CheckLine(Mark.OK, stringResource(Res.string.check_lan, it.address), it.interfaceName) }
    network.filter { !it.lan && !it.vpn }.forEach { CheckLine(Mark.OK, stringResource(Res.string.check_other_address, it.address), it.interfaceName) }
    network.filter { it.qemuNat }.forEach {
        CheckLine(Mark.WARN, stringResource(Res.string.check_qemu_nat, it.address), stringResource(Res.string.check_qemu_nat_hint), Modifier.testTag("check-qemu-nat"))
    }
    if (vpn.isNotEmpty()) {
        CheckLine(
            Mark.WARN,
            stringResource(Res.string.check_vpn, vpn.joinToString { "${it.address} (${it.interfaceName})" }),
            stringResource(Res.string.check_vpn_hint),
            Modifier.testTag("check-vpn"),
        )
    }
}

/** What the check found for [device]: each address of [check] with its probe, under its name when [heading]. */
@Composable
internal fun DeviceLines(device: SyncDevice, check: DeviceCheck?, heading: Boolean = true) {
    if (heading) CheckHeading(device.name)
    val known = check?.addresses
    when {
        known == null -> CheckLine(Mark.PENDING, stringResource(Res.string.check_looking))

        known.isEmpty() -> CheckLine(Mark.FAIL, stringResource(Res.string.check_no_address), stringResource(Res.string.check_no_address_hint))

        else -> known.forEach { a ->
            val p = check.probes[a.address]
            val source = stringResource(a.source.label)
            if (p == null) {
                CheckLine(Mark.PENDING, a.address, source)
            } else {
                ProbeLine(p, expected = device.id, source = source)
            }
        }
    }
}

@Composable
private fun ProbeLine(p: Probe, expected: String?, source: String? = null) {
    val other = p.reach == Reach.REACHABLE && expected != null && p.deviceId != expected
    val mark = when {
        other -> Mark.WARN
        p.reach == Reach.REACHABLE -> Mark.OK
        p.reach == Reach.THIS_DEVICE -> Mark.WARN
        else -> Mark.FAIL
    }
    val result = if (other) {
        stringResource(Res.string.check_other_device)
    } else {
        when (p.reach) {
            Reach.REACHABLE -> stringResource(Res.string.check_reachable, (p.millis ?: 0).toString())
            Reach.THIS_DEVICE -> stringResource(Res.string.check_this_device)
            Reach.REFUSED -> stringResource(Res.string.check_refused)
            Reach.TIMED_OUT -> stringResource(Res.string.check_timed_out)
            Reach.NO_ROUTE -> stringResource(Res.string.check_no_route)
            Reach.UNKNOWN_HOST -> stringResource(Res.string.check_unknown_host)
            Reach.NOT_TYBA -> stringResource(Res.string.check_not_tyba)
            Reach.INVALID -> stringResource(Res.string.check_invalid)
        }
    }
    CheckLine(mark, p.address, listOfNotNull(source, result).joinToString(" · "), Modifier.testTag("probe-${p.address}"))
}

private val AddressSource.label: StringResource
    get() = when (this) {
        AddressSource.MANUAL -> Res.string.check_source_manual
        AddressSource.FOUND -> Res.string.check_source_found
        AddressSource.LAST -> Res.string.check_source_last
    }
