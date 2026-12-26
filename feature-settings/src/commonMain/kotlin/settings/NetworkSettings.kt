package io.gitlab.marcosfariasdev.tyba.sharedui.settings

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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_ads
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_ads_adult
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_custom
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_family
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_malware
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_malware_ecs
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_pending
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_pending_keep
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_pending_use
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_phishing
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_phishing_adult
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_strict
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_unfiltered
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_doh_with_proxy
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_proxy_host
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_proxy_login_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_proxy_password
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_proxy_port
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_proxy_user
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_add
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_adding
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_any_city
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_anywhere
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_connecting
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_fail_bad_config
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_fail_bad_number
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_fail_invalid_account
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_fail_network
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_fail_no_psk
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_fail_no_servers
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_fail_too_many_devices
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_help
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_import_qr_image
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_invalid
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_mullvad_number
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_mullvad_number_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_not_saved
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_over_proxy
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_problem_bad_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_problem_more_than_one_peer
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_problem_no_address
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_problem_no_endpoint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_problem_no_interface
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_problem_no_peer
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_problem_no_private_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_problem_too_large
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_provider_mullvad
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_provider_remove
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_provider_remove_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_provider_remove_mullvad_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_provider_remove_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_provider_servers
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_provider_servers_port
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_provider_windscribe
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_qr_none
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_remove
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_rotate_hour
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_rotate_hours
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_rotate_minutes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_rotate_never
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_rotation
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_scan_qr
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_source_files
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_source_provider
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_unavailable
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_up
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_tunnel_windscribe_expired
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_wireguard_server
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_wireguard_server_empty
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_wireguard_tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ConfigProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohUrlPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.MullvadAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProviderAdd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProviderFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ServerFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelCurrentPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelFilterPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelFreeOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRelaysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelSourcePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelWindscribePortPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.WindscribeAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.countries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.firstPort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.looksLikeWireGuardConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.matching
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.normalizeMullvadAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.parseDohUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.parseProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.parseWireGuardConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.qrServerName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.secretStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CountryFlag
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalQrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionScopeLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.host
import io.gitlab.marcosfariasdev.tyba.sharedui.core.landsOn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_doh_url
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_doh_url_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_proxy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_proxy_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_add_mullvad
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_add_mullvad_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_import
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Network: the proxy and DNS-over-HTTPS; the tunnel is [WireGuardRows], a page of its own. */
@Composable
fun NetworkSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.NETWORK, shown) { NetworkRows(model) }

@Composable
private fun NetworkRows(model: SettingsModel) {
    val scope = rememberCoroutineScope()
    val proxyAddress = rememberPref(model.prefs, ProxyPref).value
    val proxyUser = rememberPref(model.prefs, ProxyUserPref).value
    val proxyPassword = rememberPref(model.prefs, ProxyPasswordPref).value
    val proxy = proxyAddress?.copy(user = proxyUser, password = proxyPassword)
    val unreadable = rememberSecretState(model.prefs).unreadable
    val proxySignInLost = ProxyUserPref.key in unreadable || ProxyPasswordPref.key in unreadable
    val proxyWarning: (@Composable () -> Unit)? = if (proxySignInLost) {
        { SavedSignInWarning() }
    } else {
        null
    }
    val doh = rememberPref(model.prefs, DohPref).value
    val networkPrefs = model.networkPreferences
    val dohUrl = rememberPref(model.prefs, DohUrlPref).value
    var editProxy by remember { mutableStateOf(false) }
    var proxyRefusal by remember { mutableStateOf<SecretFailure?>(null) }
    var editUrl by remember { mutableStateOf(false) }
    SettingNote(stringResource(SettingsRes.string.net_hint))
    SettingRow(
        Setting.netProxy,
        proxy?.let(::proxyLabel) ?: stringResource(SettingsRes.string.net_off),
        Modifier.testTag("proxy-row"),
        onClick = { editProxy = true },
        supporting = proxyWarning,
    ) { OpensIcon() }
    proxyRefusal?.let { SettingNote(secretNotSavedText(model.prefs.secretStore, it), color = MaterialTheme.colorScheme.error) }
    val services = DohService.entries.map { it to (it.brand ?: stringResource(if (it == DohService.OFF) SettingsRes.string.net_doh_off else SettingsRes.string.net_doh_custom)) }
    ChoiceRow(Setting.netDoh, services, doh.service) { pick ->
        if (pick == DohService.CUSTOM) {
            editUrl = true
        } else {
            scope.launch { networkPrefs.pickDohService(pick) }
        }
    }
    val variants = doh.service.variants
    if (variants.size > 1) {
        val labels = variants.map { it to stringResource(variantName(it.variant)) }
        ChoiceRow(Setting.netDohFilter, labels, doh) { pick -> scope.launch { networkPrefs.pickDohVariant(pick) } }
    }
    if (doh == DohProvider.CUSTOM) SettingRow(Setting.netDohUrl, dohUrl, onClick = { editUrl = true }) { OpensIcon() }
    val pendingUrl by networkPrefs.pendingDohUrl().collectAsStateWithLifecycle(null)
    pendingUrl?.let { url ->
        Column(Modifier.testTag("doh-pending")) {
            SettingNote(stringResource(SettingsRes.string.net_doh_pending, url))
            Row(Modifier.fillMaxWidth().padding(horizontal = TileInset), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Button({ scope.launch { networkPrefs.confirmDohUrl() } }, Modifier.testTag("doh-pending-use")) { Text(stringResource(SettingsRes.string.net_doh_pending_use)) }
                OutlinedButton({ scope.launch { networkPrefs.keepCurrentDoh() } }, Modifier.testTag("doh-pending-keep")) { Text(stringResource(SettingsRes.string.net_doh_pending_keep)) }
            }
        }
    }
    if (NetworkSettings(proxy, doh).proxyOverridesDoh) SettingNote(stringResource(SettingsRes.string.net_doh_with_proxy))
    if (editProxy) {
        ProxyDialog(proxy, { editProxy = false }) { next ->
            editProxy = false
            scope.launch { proxyRefusal = networkPrefs.setProxy(next) }
        }
    }
    if (editUrl) {
        UrlDialog(dohUrl, { editUrl = false }) { url ->
            editUrl = false
            scope.launch { networkPrefs.setCustomDohUrl(url) }
        }
    }
}

/** Network › WireGuard: the tunnel's rows in three groups, Tunnel (on, source, accounts, import), Server (where to connect) and Rotation. */
@Composable
fun WireGuardRows(model: SettingsModel) {
    val scope = rememberCoroutineScope()
    val proxySet = rememberPref(model.prefs, ProxyPref).value != null
    val unreadable = rememberSecretState(model.prefs).unreadable
    val tunnelSignInLost = TunnelServersPref.key in unreadable || TunnelProviderPref.key in unreadable
    val tunnelWarning: (@Composable () -> Unit)? = if (tunnelSignInLost) {
        { SavedSignInWarning() }
    } else {
        null
    }
    val servers = rememberPref(model.prefs, TunnelServersPref).value
    val current = rememberPref(model.prefs, TunnelCurrentPref).value
    val on = rememberPref(model.prefs, TunnelOnPref).value
    val source = rememberPref(model.prefs, TunnelSourcePref).value
    val account = rememberPref(model.prefs, TunnelProviderPref).value
    val relays = rememberPref(model.prefs, TunnelRelaysPref).value
    val filter = rememberPref(model.prefs, TunnelFilterPref).value
    val freeOnly = rememberPref(model.prefs, TunnelFreeOnlyPref).value
    val windscribePort = rememberPref(model.prefs, TunnelWindscribePortPref).value
    val state = model.tunnelState.collectAsStateWithLifecycle().value
    // why: a failed import stays on screen until the next one, so the user can read why the file was refused
    var refused by remember { mutableStateOf<List<Pair<String, TunnelImport>>>(emptyList()) }
    var adding by remember { mutableStateOf(false) }
    var addFailure by remember { mutableStateOf<ProviderAdd.Failed?>(null) }
    var mullvadDialog by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var removeFailed by remember { mutableStateOf(false) }
    // why: Android reports .conf files under assorted MIME types, so the extension filter may hide them there; the parser is the real check
    val picker = rememberFilePickerLauncher(type = FileKitType.File(extensions = setOf("conf")), mode = FileKitMode.Multiple()) { files ->
        if (!files.isNullOrEmpty()) {
            scope.launch {
                refused = files.map { f -> f.name to model.importServer(f.name, f.readBytes().decodeToString()) }.filter { it.second !is TunnelImport.Added }
            }
        }
    }
    val windscribePicker = rememberFilePickerLauncher(type = FileKitType.File(extensions = setOf("conf")), mode = FileKitMode.Single) { file ->
        if (file != null) {
            scope.launch {
                adding = true
                addFailure = null
                addFailure = model.tunnelProviders.addWindscribe(file.readBytes().decodeToString()) as? ProviderAdd.Failed
                adding = false
            }
        }
    }
    val scanner = LocalQrScanner.current
    val importText = { text: String ->
        scope.launch {
            val name = qrServerName(text)
            refused = listOf(name to model.importServer(name, text)).filter { it.second !is TunnelImport.Added }
        }
        Unit
    }
    var noQr by remember { mutableStateOf(false) }
    val qrPicker = rememberFilePickerLauncher(type = FileKitType.Image, mode = FileKitMode.Single) { file ->
        if (file != null) {
            scope.launch {
                val text = decodeQrImage(file.readBytes())?.takeIf(::looksLikeWireGuardConfig)
                noQr = text == null
                if (text != null) importText(text)
            }
        }
    }
    val unavailable = state is TunnelState.Unavailable
    val usable = (source == TunnelSource.FILES && servers.isNotEmpty()) || (source == TunnelSource.PROVIDER && account != null)

    SectionScopeLine(SettingsSection.WIREGUARD)
    SectionHeader(stringResource(SettingsRes.string.net_wireguard_tunnel), GroupInset, help = stringResource(SettingsRes.string.net_tunnel_help), learnMore = LocalShell.current.nav::openTunnelInfo)
    SettingsGroup {
        Box(Modifier.testTag("tunnel-switch")) { SwitchRow(Setting.netTunnel, model.prefs, enabled = !unavailable && usable, supporting = tunnelWarning) }
        if (unavailable) SettingNote(stringResource(SettingsRes.string.net_tunnel_unavailable))
        val status = when (state) {
            is TunnelState.Connecting -> stringResource(SettingsRes.string.net_tunnel_connecting, state.server) to false
            is TunnelState.Up -> stringResource(SettingsRes.string.net_tunnel_up, state.server) to false
            is TunnelState.Failed -> stringResource(SettingsRes.string.net_tunnel_failed, state.server.orEmpty(), state.message) to true
            else -> null
        }
        if (status != null) {
            Box(Modifier.testTag("tunnel-status")) {
                SettingNote(status.first, color = if (status.second) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (on && proxySet) SettingNote(stringResource(SettingsRes.string.net_tunnel_over_proxy))
        if (account != null) {
            val providerName = if (account is MullvadAccount) "Mullvad" else stringResource(SettingsRes.string.net_tunnel_provider_windscribe)
            Box(Modifier.testTag("tunnel-source")) {
                ChoiceRow(
                    Setting.netTunnelSource,
                    model.prefs,
                    listOf(
                        TunnelSource.FILES to stringResource(SettingsRes.string.net_tunnel_source_files),
                        TunnelSource.PROVIDER to stringResource(SettingsRes.string.net_tunnel_source_provider, providerName),
                    ),
                )
            }
        }
        if (state is TunnelState.Failed && account is WindscribeAccount && source == TunnelSource.PROVIDER) {
            SettingNote(stringResource(SettingsRes.string.net_tunnel_windscribe_expired))
        }
        if (account == null) {
            val addLabel = stringResource(if (adding) SettingsRes.string.net_tunnel_adding else SettingsRes.string.net_tunnel_add)
            Box(Modifier.testTag("tunnel-add-mullvad")) {
                ActionRow(Setting.netTunnelAddMullvad, addLabel, enabled = !adding) { mullvadDialog = true }
            }
            Box(Modifier.testTag("tunnel-add-windscribe")) {
                ActionRow(
                    Setting.netTunnelAddWindscribe,
                    stringResource(if (adding) SettingsRes.string.net_tunnel_adding else CoreRes.string.net_tunnel_import),
                    enabled = !adding,
                ) { windscribePicker.launch() }
            }
            addFailure?.let { SettingNote(failureText(it, model.prefs.secretStore), color = MaterialTheme.colorScheme.error) }
        } else {
            val title = when (account) {
                is MullvadAccount -> stringResource(SettingsRes.string.net_tunnel_provider_mullvad, account.deviceName)
                else -> stringResource(SettingsRes.string.net_tunnel_provider_windscribe)
            }
            // why: the port that answered can differ from the generated config's (#1177), so the row says which one the tunnel uses
            val subtitle = when (account) {
                is WindscribeAccount -> stringResource(SettingsRes.string.net_tunnel_provider_servers_port, relays.servers.size, account.firstPort(windscribePort))
                else -> stringResource(SettingsRes.string.net_tunnel_provider_servers, relays.servers.size)
            }
            SettingRow(Setting.netTunnelProvider, subtitle, title = title) {
                IconAction(Icons.Default.Delete, stringResource(SettingsRes.string.net_tunnel_provider_remove), { confirmRemove = true }, Modifier.testTag("tunnel-provider-remove"))
            }
            if (removeFailed) SettingNote(stringResource(SettingsRes.string.net_tunnel_provider_remove_failed), color = MaterialTheme.colorScheme.error)
        }
        ActionRow(Setting.netTunnelImport, stringResource(CoreRes.string.net_tunnel_import), enabled = !unavailable) { picker.launch() }
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (scanner != null) {
                OutlinedButton({ scanner.scanWireGuard(importText) }, Modifier.testTag("tunnel-scan-qr"), enabled = !unavailable) {
                    Text(stringResource(SettingsRes.string.net_tunnel_scan_qr))
                }
            }
            OutlinedButton({ qrPicker.launch() }, Modifier.testTag("tunnel-import-qr-image"), enabled = !unavailable) {
                Text(stringResource(SettingsRes.string.net_tunnel_import_qr_image))
            }
        }
        if (noQr) SettingNote(stringResource(SettingsRes.string.net_tunnel_qr_none), color = MaterialTheme.colorScheme.error)
        refused.forEach { (name, result) ->
            val note = when (result) {
                is TunnelImport.Added -> null
                is TunnelImport.Invalid -> stringResource(SettingsRes.string.net_tunnel_invalid, name, problemText(result.problem))
                is TunnelImport.NotStored -> stringResource(SettingsRes.string.net_tunnel_not_saved, name, storeFailureText(model.prefs.secretStore, result.failure))
            }
            note?.let { SettingNote(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    SectionHeader(stringResource(SettingsRes.string.net_wireguard_server), GroupInset)
    SettingsGroup {
        if (account != null) {
            val anywhere = stringResource(SettingsRes.string.net_tunnel_anywhere)
            val anyCity = stringResource(SettingsRes.string.net_tunnel_any_city)
            val countries = remember(relays, freeOnly, account) { relays.servers.matching(ServerFilter(), freeOnly && account is WindscribeAccount).countries() }
            Box(Modifier.testTag("tunnel-country")) {
                ChoiceRow(Setting.netTunnelCountry, listOf<Pair<String?, String>>(null to anywhere) + countries.map { it.code to it.name }, filter.country, leading = { code -> if (code != null) CountryFlag(code, height = 16.dp) }) {
                    scope.launch { model.prefs.set(TunnelFilterPref, ServerFilter(it)) }
                }
            }
            val cities = countries.firstOrNull { it.code == filter.country }?.cities
            if (filter.country != null && cities != null) {
                Box(Modifier.testTag("tunnel-city")) {
                    ChoiceRow(Setting.netTunnelCity, listOf<Pair<String?, String>>(null to anyCity) + cities.map { it to it }, filter.city) {
                        scope.launch { model.prefs.set(TunnelFilterPref, ServerFilter(filter.country, it)) }
                    }
                }
            }
            if (account is WindscribeAccount) SwitchRow(Setting.netTunnelFreePlan, model.prefs)
        }
        if (servers.isNotEmpty()) {
            Column(Modifier.landsOn(Setting.netTunnelServers).selectableGroup().testTag("tunnel-servers")) {
                servers.forEachIndexed { i, server ->
                    TunnelServerRow(server, source == TunnelSource.FILES && i == current, i, {
                        scope.launch {
                            model.prefs.set(TunnelCurrentPref, i)
                            model.prefs.set(TunnelSourcePref, TunnelSource.FILES)
                        }
                    }) {
                        scope.launch { model.removeServer(server.name) }
                    }
                }
            }
        }
        if (account == null && servers.isEmpty()) SettingNote(stringResource(SettingsRes.string.net_wireguard_server_empty))
    }

    SectionHeader(stringResource(SettingsRes.string.net_tunnel_rotation), GroupInset)
    SettingsGroup {
        Box(Modifier.testTag("tunnel-rotate-video")) { SwitchRow(Setting.netTunnelRotateVideo, model.prefs, enabled = !unavailable) }
        val every = listOf(
            0 to stringResource(SettingsRes.string.net_tunnel_rotate_never),
            15 to stringResource(SettingsRes.string.net_tunnel_rotate_minutes, 15),
            30 to stringResource(SettingsRes.string.net_tunnel_rotate_minutes, 30),
            60 to stringResource(SettingsRes.string.net_tunnel_rotate_hour),
            120 to stringResource(SettingsRes.string.net_tunnel_rotate_hours, 2),
            240 to stringResource(SettingsRes.string.net_tunnel_rotate_hours, 4),
        )
        Box(Modifier.testTag("tunnel-rotate-every")) { ChoiceRow(Setting.netTunnelRotateEvery, model.prefs, every, enabled = !unavailable) }
        Box(Modifier.testTag("tunnel-rotate-start")) { SwitchRow(Setting.netTunnelRotateStart, model.prefs, enabled = !unavailable) }
    }

    if (mullvadDialog) {
        MullvadDialog({ mullvadDialog = false }) { number ->
            mullvadDialog = false
            scope.launch {
                adding = true
                addFailure = null
                addFailure = model.tunnelProviders.addMullvad(number) as? ProviderAdd.Failed
                adding = false
            }
        }
    }
    if (confirmRemove) {
        ConfirmDialog(
            stringResource(SettingsRes.string.net_tunnel_provider_remove),
            stringResource(SettingsRes.string.net_tunnel_provider_remove),
            onConfirm = {
                confirmRemove = false
                removeFailed = false
                scope.launch { if (!model.tunnelProviders.remove()) removeFailed = true }
            },
            onDismiss = { confirmRemove = false },
            text = stringResource(SettingsRes.string.net_tunnel_provider_remove_text) +
                if (account is MullvadAccount) " " + stringResource(SettingsRes.string.net_tunnel_provider_remove_mullvad_text) else "",
            destructive = true,
        )
    }
}

// why: the page's headers sit outside its groups, lined up with the rows' text as a category page's section headers are

@Composable
private fun failureText(f: ProviderAdd.Failed, store: SecretBackend?): String = when (f.reason) {
    ProviderFailure.BAD_ACCOUNT_NUMBER -> stringResource(SettingsRes.string.net_tunnel_fail_bad_number)
    ProviderFailure.INVALID_ACCOUNT -> stringResource(SettingsRes.string.net_tunnel_fail_invalid_account)
    ProviderFailure.TOO_MANY_DEVICES -> stringResource(SettingsRes.string.net_tunnel_fail_too_many_devices)
    ProviderFailure.BAD_CONFIG -> stringResource(SettingsRes.string.net_tunnel_fail_bad_config, f.problem?.let { problemText(it) }.orEmpty())
    ProviderFailure.NO_PRESHARED_KEY -> stringResource(SettingsRes.string.net_tunnel_fail_no_psk)
    ProviderFailure.NO_SERVERS -> stringResource(SettingsRes.string.net_tunnel_fail_no_servers)
    ProviderFailure.NETWORK -> stringResource(SettingsRes.string.net_tunnel_fail_network, f.detail.orEmpty())
    ProviderFailure.SECRET_NOT_STORED -> secretNotSavedText(store, f.secret)
}

@Composable
private fun MullvadDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val number = normalizeMullvadAccount(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreRes.string.net_tunnel_add_mullvad), Modifier.semantics { heading() }) },
        text = {
            Column {
                Text(stringResource(CoreRes.string.net_tunnel_add_mullvad_hint), Modifier.padding(bottom = Spacing.md), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    text,
                    { text = it },
                    Modifier.fillMaxWidth().testTag("mullvad-number"),
                    label = { Text(stringResource(SettingsRes.string.net_tunnel_mullvad_number)) },
                    singleLine = true,
                    isError = text.isNotBlank() && number == null,
                    supportingText = { Text(stringResource(SettingsRes.string.net_tunnel_mullvad_number_hint)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = { ConfirmButton(stringResource(SettingsRes.string.net_tunnel_add), Icons.Default.Check, { number?.let(onAdd) }, enabled = number != null) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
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
        IconAction(Icons.Default.Delete, stringResource(SettingsRes.string.net_tunnel_remove), onRemove)
    }
}

@Composable
private fun problemText(p: ConfigProblem) = stringResource(
    when (p) {
        ConfigProblem.TOO_LARGE -> SettingsRes.string.net_tunnel_problem_too_large
        ConfigProblem.NO_INTERFACE -> SettingsRes.string.net_tunnel_problem_no_interface
        ConfigProblem.NO_PRIVATE_KEY -> SettingsRes.string.net_tunnel_problem_no_private_key
        ConfigProblem.BAD_KEY -> SettingsRes.string.net_tunnel_problem_bad_key
        ConfigProblem.NO_ADDRESS -> SettingsRes.string.net_tunnel_problem_no_address
        ConfigProblem.NO_PEER -> SettingsRes.string.net_tunnel_problem_no_peer
        ConfigProblem.MORE_THAN_ONE_PEER -> SettingsRes.string.net_tunnel_problem_more_than_one_peer
        ConfigProblem.NO_ENDPOINT -> SettingsRes.string.net_tunnel_problem_no_endpoint
    },
)

private fun variantName(v: DohVariant) = when (v) {
    DohVariant.UNFILTERED -> SettingsRes.string.net_doh_unfiltered
    DohVariant.MALWARE -> SettingsRes.string.net_doh_malware
    DohVariant.MALWARE_ECS -> SettingsRes.string.net_doh_malware_ecs
    DohVariant.FAMILY -> SettingsRes.string.net_doh_family
    DohVariant.STRICT -> SettingsRes.string.net_doh_strict
    DohVariant.ADS -> SettingsRes.string.net_doh_ads
    DohVariant.ADS_ADULT -> SettingsRes.string.net_doh_ads_adult
    DohVariant.PHISHING -> SettingsRes.string.net_doh_phishing
    DohVariant.PHISHING_ADULT -> SettingsRes.string.net_doh_phishing_adult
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
        title = { Text(stringResource(CoreRes.string.net_proxy), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(CoreRes.string.net_proxy_hint), Modifier.padding(bottom = Spacing.md), style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.selectableGroup()) {
                    (listOf(null to stringResource(SettingsRes.string.net_off)) + ProxyType.entries.map { it to typeName(it) }).forEach { (value, label) ->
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
                        OutlinedTextField(host, { host = it }, Modifier.weight(2f).testTag("proxy-host"), label = { Text(stringResource(SettingsRes.string.net_proxy_host)) }, singleLine = true)
                        OutlinedTextField(
                            port,
                            { v -> port = v.filter(Char::isDigit).take(5) },
                            Modifier.weight(1f).testTag("proxy-port"),
                            label = { Text(stringResource(SettingsRes.string.net_proxy_port)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                }
                if (type != null) {
                    Text(stringResource(SettingsRes.string.net_proxy_login_hint), Modifier.padding(top = Spacing.md), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        user,
                        { user = it },
                        Modifier.fillMaxWidth().padding(top = Spacing.sm).testTag("proxy-user"),
                        label = { Text(stringResource(SettingsRes.string.net_proxy_user)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        password,
                        { password = it },
                        Modifier.fillMaxWidth().padding(top = Spacing.sm).testTag("proxy-password"),
                        label = { Text(stringResource(SettingsRes.string.net_proxy_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            }
        },
        confirmButton = { ConfirmButton(stringResource(CoreRes.string.common_save), Icons.Default.Check, { onSave(parsed) }, enabled = valid) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

@Composable
private fun UrlDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    val url = parseDohUrl(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreRes.string.net_doh_url), Modifier.semantics { heading() }) },
        text = {
            OutlinedTextField(
                text,
                { text = it },
                Modifier.fillMaxWidth().testTag("doh-url"),
                singleLine = true,
                placeholder = { Text("https://dns.example/dns-query") },
                isError = text.isNotBlank() && url == null,
                supportingText = { Text(stringResource(CoreRes.string.net_doh_url_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
        },
        confirmButton = { ConfirmButton(stringResource(CoreRes.string.common_save), Icons.Default.Check, { url?.let(onSave) }, enabled = url != null) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}
