package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ConfigProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohUrlPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelCurrentPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.importTunnelServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.parseDohUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.parseProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.parseWireGuardConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.pickDohService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.pickDohVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.removeTunnelServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.setCustomDohUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.setProxy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun NetworkRows(library: Library) {
    val scope = rememberCoroutineScope()
    val proxyAddress = rememberPref(library, ProxyPref).value
    val proxyUser = rememberPref(library, ProxyUserPref).value
    val proxyPassword = rememberPref(library, ProxyPasswordPref).value
    val proxy = proxyAddress?.copy(user = proxyUser, password = proxyPassword)
    val doh = rememberPref(library, DohPref).value
    val dohUrl = rememberPref(library, DohUrlPref).value
    var editProxy by remember { mutableStateOf(false) }
    var editUrl by remember { mutableStateOf(false) }
    SettingNote(stringResource(Res.string.net_hint))
    SettingRow(
        Setting.netProxy,
        proxy?.let(::proxyLabel) ?: stringResource(Res.string.net_off),
        Modifier.testTag("proxy-row"),
        onClick = { editProxy = true },
    )
    val services = DohService.entries.map { it to (it.brand ?: stringResource(if (it == DohService.OFF) Res.string.net_doh_off else Res.string.net_doh_custom)) }
    ChoiceRow(Setting.netDoh, services, doh.service) { pick ->
        if (pick == DohService.CUSTOM) {
            editUrl = true
        } else {
            scope.launch { library.pickDohService(pick) }
        }
    }
    val variants = doh.service.variants
    if (variants.size > 1) {
        val labels = variants.map { it to stringResource(variantName(it.variant)) }
        ChoiceRow(Setting.netDohFilter, labels, doh) { pick -> scope.launch { library.pickDohVariant(pick) } }
    }
    if (doh == DohProvider.CUSTOM) SettingRow(Setting.netDohUrl, dohUrl, onClick = { editUrl = true })
    if (NetworkSettings(proxy, doh).proxyOverridesDoh) SettingNote(stringResource(Res.string.net_doh_with_proxy))
    TunnelRows(library, proxy != null)
    if (editProxy) {
        ProxyDialog(proxy, { editProxy = false }) { next ->
            editProxy = false
            scope.launch { library.setProxy(next) }
        }
    }
    if (editUrl) {
        UrlDialog(dohUrl, { editUrl = false }) { url ->
            editUrl = false
            scope.launch { library.setCustomDohUrl(url) }
        }
    }
}

@Composable
private fun TunnelRows(library: Library, proxySet: Boolean) {
    val scope = rememberCoroutineScope()
    val servers = rememberPref(library, TunnelServersPref).value
    val current = rememberPref(library, TunnelCurrentPref).value
    val on = rememberPref(library, TunnelOnPref).value
    val state = library.tunnelControl.state.collectAsState().value
    // why: a failed import stays on screen until the next one, so the user can read why the file was refused
    var invalid by remember { mutableStateOf<List<Pair<String, ConfigProblem>>>(emptyList()) }
    // why: Android reports .conf files under assorted MIME types, so the extension filter may hide them there; the parser is the real check
    val picker = rememberFilePickerLauncher(type = FileKitType.File(extensions = setOf("conf")), mode = FileKitMode.Multiple()) { files ->
        if (!files.isNullOrEmpty()) {
            scope.launch {
                invalid = files.mapNotNull { f ->
                    (library.importTunnelServer(f.name, f.readBytes().decodeToString()) as? TunnelImport.Invalid)?.let { f.name to it.problem }
                }
            }
        }
    }
    SectionHeader(stringResource(Res.string.net_tunnel))
    val unavailable = state is TunnelState.Unavailable
    Box(Modifier.testTag("tunnel-switch")) { SwitchRow(Setting.netTunnel, library, enabled = servers.isNotEmpty() && !unavailable) }
    if (unavailable) SettingNote(stringResource(Res.string.net_tunnel_unavailable))
    val status = when (state) {
        is TunnelState.Connecting -> stringResource(Res.string.net_tunnel_connecting, state.server) to false
        is TunnelState.Up -> stringResource(Res.string.net_tunnel_up, state.server) to false
        is TunnelState.Failed -> stringResource(Res.string.net_tunnel_failed, state.server.orEmpty(), state.message) to true
        else -> null
    }
    if (status != null) {
        Box(Modifier.testTag("tunnel-status")) {
            SettingNote(status.first, if (status.second) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (on && proxySet) SettingNote(stringResource(Res.string.net_tunnel_over_proxy))
    if (servers.isNotEmpty()) {
        SectionHeader(stringResource(Res.string.net_tunnel_servers))
        Column(Modifier.selectableGroup()) {
            servers.forEachIndexed { i, server ->
                TunnelServerRow(server, i == current, i, { scope.launch { library.set(TunnelCurrentPref, i) } }) {
                    scope.launch { library.removeTunnelServer(server.name) }
                }
            }
        }
    }
    ActionRow(Setting.netTunnelImport, stringResource(Res.string.net_tunnel_import), enabled = !unavailable) { picker.launch() }
    invalid.forEach { (name, problem) ->
        SettingNote(stringResource(Res.string.net_tunnel_invalid, name, problemText(problem)), MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun TunnelServerRow(server: TunnelServer, selected: Boolean, index: Int, onPick: () -> Unit, onRemove: () -> Unit) {
    val host = remember(server) { runCatching { parseWireGuardConfig(server.name, server.config).peer.endpointHost }.getOrNull() }
    Row(Modifier.fillMaxWidth().padding(start = Spacing.gutter), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clip(MaterialTheme.shapes.small).testTag("tunnel-server-$index").selectable(selected, role = Role.RadioButton, onClick = onPick).heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected, null)
            Column(Modifier.padding(start = Spacing.lg)) {
                Text(server.name, style = MaterialTheme.typography.bodyLarge)
                if (host != null) Text(host, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        IconButton(onRemove) { Icon(Icons.Default.Delete, stringResource(Res.string.net_tunnel_remove)) }
    }
}

@Composable
private fun problemText(p: ConfigProblem) = stringResource(
    when (p) {
        ConfigProblem.TOO_LARGE -> Res.string.net_tunnel_problem_too_large
        ConfigProblem.NO_INTERFACE -> Res.string.net_tunnel_problem_no_interface
        ConfigProblem.NO_PRIVATE_KEY -> Res.string.net_tunnel_problem_no_private_key
        ConfigProblem.BAD_KEY -> Res.string.net_tunnel_problem_bad_key
        ConfigProblem.NO_ADDRESS -> Res.string.net_tunnel_problem_no_address
        ConfigProblem.NO_PEER -> Res.string.net_tunnel_problem_no_peer
        ConfigProblem.MORE_THAN_ONE_PEER -> Res.string.net_tunnel_problem_more_than_one_peer
        ConfigProblem.NO_ENDPOINT -> Res.string.net_tunnel_problem_no_endpoint
    }
)

private fun variantName(v: DohVariant) = when (v) {
    DohVariant.UNFILTERED -> Res.string.net_doh_unfiltered
    DohVariant.MALWARE -> Res.string.net_doh_malware
    DohVariant.MALWARE_ECS -> Res.string.net_doh_malware_ecs
    DohVariant.FAMILY -> Res.string.net_doh_family
    DohVariant.STRICT -> Res.string.net_doh_strict
    DohVariant.ADS -> Res.string.net_doh_ads
    DohVariant.ADS_ADULT -> Res.string.net_doh_ads_adult
    DohVariant.PHISHING -> Res.string.net_doh_phishing
    DohVariant.PHISHING_ADULT -> Res.string.net_doh_phishing_adult
}

private fun proxyLabel(p: ProxySetting) = "${typeName(p.type)} · ${if (':' in p.host) "[${p.host}]" else p.host}:${p.port}"

private fun typeName(t: ProxyType) = when (t) {
    ProxyType.HTTP -> "HTTP"
    ProxyType.SOCKS -> "SOCKS5"
}

@Composable
private fun ProxyDialog(current: ProxySetting?, onDismiss: () -> Unit, onSave: (ProxySetting?) -> Unit) {
    var type by remember { mutableStateOf(current?.type) }
    var host by remember { mutableStateOf(current?.host.orEmpty()) }
    var port by remember { mutableStateOf(current?.port?.toString().orEmpty()) }
    var user by remember { mutableStateOf(current?.user.orEmpty()) }
    var password by remember { mutableStateOf(current?.password.orEmpty()) }
    val parsed = type?.let { t -> parseProxy(ProxySetting(t, host.trim(), port.trim().toIntOrNull() ?: 0).encode()) }
        ?.copy(user = user.trim(), password = if (user.isBlank()) "" else password)
    val valid = type == null || parsed != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.net_proxy), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(Res.string.net_proxy_hint), Modifier.padding(bottom = Spacing.md), style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.selectableGroup()) {
                    (listOf(null to stringResource(Res.string.net_off)) + ProxyType.entries.map { it to typeName(it) }).forEach { (value, label) ->
                        Row(
                            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).selectable(type == value, role = Role.RadioButton) { type = value }.heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(type == value, null)
                            Text(label, Modifier.padding(start = Spacing.lg), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                if (type != null) {
                    Row(Modifier.padding(top = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        OutlinedTextField(host, { host = it }, Modifier.weight(2f).testTag("proxy-host"), label = { Text(stringResource(Res.string.net_proxy_host)) }, singleLine = true)
                        OutlinedTextField(
                            port,
                            { v -> port = v.filter(Char::isDigit).take(5) },
                            Modifier.weight(1f).testTag("proxy-port"),
                            label = { Text(stringResource(Res.string.net_proxy_port)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                }
                if (type != null) {
                    Text(stringResource(Res.string.net_proxy_login_hint), Modifier.padding(top = Spacing.md), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        user,
                        { user = it },
                        Modifier.fillMaxWidth().padding(top = Spacing.sm).testTag("proxy-user"),
                        label = { Text(stringResource(Res.string.net_proxy_user)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        password,
                        { password = it },
                        Modifier.fillMaxWidth().padding(top = Spacing.sm).testTag("proxy-password"),
                        label = { Text(stringResource(Res.string.net_proxy_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            }
        },
        confirmButton = { ConfirmButton(stringResource(Res.string.common_save), Icons.Default.Check, { onSave(parsed) }, enabled = valid) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

@Composable
private fun UrlDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    val url = parseDohUrl(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.net_doh_url), Modifier.semantics { heading() }) },
        text = {
            OutlinedTextField(
                text,
                { text = it },
                Modifier.fillMaxWidth().testTag("doh-url"),
                singleLine = true,
                placeholder = { Text("https://dns.example/dns-query") },
                isError = text.isNotBlank() && url == null,
                supportingText = { Text(stringResource(Res.string.net_doh_url_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
        },
        confirmButton = { ConfirmButton(stringResource(Res.string.common_save), Icons.Default.Check, { url?.let(onSave) }, enabled = url != null) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
