package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.network.DohPref
import io.gitlab.marcosfariasdev.tyba.core.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.core.network.DohService
import io.gitlab.marcosfariasdev.tyba.core.network.DohUrlPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.core.network.parseDohUrl
import io.gitlab.marcosfariasdev.tyba.core.network.parseProxy
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun NetworkRows(library: Library) {
    val scope = rememberCoroutineScope()
    val proxy = rememberPref(library, ProxyPref).value
    val doh = rememberPref(library, DohPref).value
    val dohUrl = rememberPref(library, DohUrlPref).value
    var editProxy by remember { mutableStateOf(false) }
    var editUrl by remember { mutableStateOf(false) }
    SettingNote(stringResource(Res.string.net_hint))
    SettingRow(
        stringResource(Res.string.net_proxy), proxy?.let(::proxyLabel) ?: stringResource(Res.string.net_off),
        Modifier.testTag("proxy-row"), onClick = { editProxy = true },
    )
    val off = stringResource(Res.string.net_doh_off)
    val custom = stringResource(Res.string.net_doh_custom)
    val services = DohService.entries.map { it to when (it) { DohService.OFF -> off; DohService.CUSTOM -> custom; else -> serviceName(it) } }
    ChoiceRow(stringResource(Res.string.net_doh), stringResource(Res.string.net_doh_hint), services, doh.service) { pick ->
        if (pick == DohService.CUSTOM) editUrl = true
        else scope.launch { library.set(DohPref, DohProvider.entries.first { it.service == pick }) }
    }
    val variants = DohProvider.entries.filter { it.service == doh.service }
    if (variants.size > 1) {
        val labels = variants.map { it to stringResource(filterName(it)) }
        ChoiceRow(stringResource(Res.string.net_doh_filter), null, labels, doh) { pick -> scope.launch { library.set(DohPref, pick) } }
    }
    if (doh == DohProvider.CUSTOM) SettingRow(stringResource(Res.string.net_doh_url), dohUrl, onClick = { editUrl = true })
    if (proxy != null && doh != DohProvider.OFF) SettingNote(stringResource(Res.string.net_doh_with_proxy))
    if (editProxy) ProxyDialog(proxy, { editProxy = false }) { next ->
        editProxy = false
        scope.launch { library.set(ProxyPref, next) }
    }
    if (editUrl) UrlDialog(dohUrl, { editUrl = false }) { url ->
        editUrl = false
        scope.launch { library.set(DohUrlPref, url); library.set(DohPref, DohProvider.CUSTOM) }
    }
}

private fun serviceName(s: DohService) = when (s) {
    DohService.CLOUDFLARE -> "Cloudflare"
    DohService.GOOGLE -> "Google"
    DohService.QUAD9 -> "Quad9"
    DohService.ADGUARD -> "AdGuard"
    DohService.CLEANBROWSING -> "CleanBrowsing"
    DohService.OPENDNS -> "OpenDNS"
    DohService.OFF, DohService.CUSTOM -> s.name
}

private fun filterName(p: DohProvider) = when (p) {
    DohProvider.CLOUDFLARE, DohProvider.GOOGLE, DohProvider.QUAD9_UNFILTERED, DohProvider.ADGUARD_UNFILTERED,
    DohProvider.OFF, DohProvider.CUSTOM -> Res.string.net_doh_unfiltered
    DohProvider.CLOUDFLARE_MALWARE, DohProvider.QUAD9, DohProvider.CLEANBROWSING_SECURITY -> Res.string.net_doh_malware
    DohProvider.CLOUDFLARE_FAMILY, DohProvider.CLEANBROWSING_ADULT -> Res.string.net_doh_family
    DohProvider.QUAD9_ECS -> Res.string.net_doh_malware_ecs
    DohProvider.ADGUARD -> Res.string.net_doh_ads
    DohProvider.ADGUARD_FAMILY -> Res.string.net_doh_ads_adult
    DohProvider.CLEANBROWSING_FAMILY -> Res.string.net_doh_strict
    DohProvider.OPENDNS -> Res.string.net_doh_phishing
    DohProvider.OPENDNS_FAMILY -> Res.string.net_doh_phishing_adult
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
    val parsed = type?.let { t -> parseProxy(ProxySetting(t, host.trim(), port.trim().toIntOrNull() ?: 0).encode()) }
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
                if (type != null) Row(Modifier.padding(top = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedTextField(host, { host = it }, Modifier.weight(2f).testTag("proxy-host"), label = { Text(stringResource(Res.string.net_proxy_host)) }, singleLine = true)
                    OutlinedTextField(
                        port, { v -> port = v.filter(Char::isDigit).take(5) }, Modifier.weight(1f).testTag("proxy-port"),
                        label = { Text(stringResource(Res.string.net_proxy_port)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            }
        },
        confirmButton = { TextButton({ onSave(parsed) }, enabled = valid) { Text(stringResource(Res.string.common_save)) } },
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
                text, { text = it }, Modifier.fillMaxWidth().testTag("doh-url"), singleLine = true,
                placeholder = { Text("https://dns.example/dns-query") },
                isError = text.isNotBlank() && url == null,
                supportingText = { Text(stringResource(Res.string.net_doh_url_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
        },
        confirmButton = { TextButton({ url?.let(onSave) }, enabled = url != null) { Text(stringResource(Res.string.common_save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
