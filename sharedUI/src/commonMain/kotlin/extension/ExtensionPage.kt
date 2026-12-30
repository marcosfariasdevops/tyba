package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_CHOICE
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_REGION
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SECRET
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SERVER
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_TEXT
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_TOGGLE
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReachableAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.iconBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.reachableAddresses
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.usesHiddenBrowser
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentSurfaces
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SurfaceOff
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ErrorNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PageBack
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TrailingIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.errorSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.core.regionNames
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_add_instance
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_address_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_address_own
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_addresses_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_comments
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_comments_all_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_comments_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_instance_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_instances_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_no_addresses
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_rate_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_rate_limit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_rate_limit_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_rate_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_rate_per_minute
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_region
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_region_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_region_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_relay
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_relay_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_relay_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_relay_now
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_relay_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_relay_through
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_remove_instance
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_settings_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_uninstall
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_uninstall_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_clear_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_cleared
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_open_button
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_synced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.extension_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.secretNotSavedText
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What an extension page's rows do for the extension it shows: each stores one setting, and the WebView pair runs the sign-in and clears it. */
internal class ExtensionPageEvents(
    val onSearchKey: (sourceKey: String, key: String) -> Unit,
    val onRate: (RateLimit) -> Unit,
    val onTitlesLanguage: (String) -> Unit,
    val onAi: (String) -> Unit,
    val onRelay: (RelayRoute) -> Unit,
    val onComments: (Boolean) -> Unit,
    val onSetting: (key: String, value: String?) -> Unit,
    val onSecret: (key: String, value: String?) -> Unit,
    /** Opens the sign-in WebView; true when its session was kept. */
    val openWebView: suspend () -> Boolean,
    val clearWebView: suspend () -> Unit,
)

/** One extension: its header, then what it used, the addresses it may reach and its settings as grouped tiles like the rest of Settings, and Uninstall. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ExtensionPage(
    ext: InstalledExtension,
    grants: List<Grant>,
    onBack: () -> Unit,
    page: ExtensionPageUi,
    sources: InstalledSources,
    keys: SearchKeys,
    titlesGlobal: String,
    events: ExtensionPageEvents,
    onAddGrant: suspend (String) -> Unit,
    onRemoveGrant: suspend (String) -> Unit,
    onUninstall: suspend () -> Unit,
) {
    BackHandler { onBack() }
    val m = remember(ext.manifest) { runCatching { ext.parsedManifest() }.getOrNull() }
    val r = rememberActionRunner()
    // why: the page is long, so what fails in each part of it shows there
    val clearing = rememberActionRunner()
    val notices = LocalNotices.current
    var confirmUninstall by remember { mutableStateOf(false) }
    var browserOpen by remember(ext.id) { mutableStateOf(false) }
    Column {
        PageBack(onBack, ext.name)
        Column(Modifier.fillMaxWidth().padding(horizontal = GroupInset + TileInset), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            ExtensionIcon(ext.name, remember(ext.manifest) { ext.iconBytes() }, Sizes.avatarLarge)
            Text(
                installedExtensionMeta(ext),
                Modifier.padding(top = Spacing.sm),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            OriginBadge(m?.origin)
            if (m != null && m.sources.isNotEmpty()) {
                val texts = LocalExtensionTexts.current
                Text(
                    stringResource(Res.string.extension_sources, m.sources.joinToString { texts.of(ext.id, it.name) }),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        val hiddenBrowser = m?.usesHiddenBrowser == true
        page.usage?.takeIf { hiddenBrowser }?.let {
            ExtensionUses(it, page.webView.cookieCount, page.nowMillis) { browserOpen = true }
            ActionError(clearing)
        }
        if (m != null) {
            val addresses = remember(m, grants, page.settings) { reachableAddresses(m, grants.map { it.domain }, page.settings) }
            key(ext.id) { AddressesSection(addresses, m.userDomains, onAddGrant, onRemoveGrant) }
            if (hiddenBrowser) SettingNote(stringResource(Res.string.ext_use_note))
        }
        SectionHeader(stringResource(Res.string.ext_settings_title), inset = GroupInset)
        SettingsGroup {
            SearchKeyRows(ext.id, sources.browseSources, keys, events.onSearchKey)
            RateLimitRow(page.rate, events.onRate)
            TitlesLanguageRow(m?.sources.orEmpty().flatMap { it.languages.orEmpty() }.ifEmpty { m?.languages.orEmpty() }, page.titlesOwn, titlesGlobal, events.onTitlesLanguage)
            page.ai?.let { SourceAiRow(it, events.onAi) }
            RelayRouteRow(ext.id, page, events.onRelay)
            CommentsRow(page.comments, events.onComments)
            DeclaredSettings(ext.id, m?.settings.orEmpty(), page, events.onSetting, events.onSecret)
            if (hiddenBrowser) {
                WebViewRows(page, r, events)
            }
        }
        ActionError(r)
        Box(Modifier.fillMaxWidth().padding(top = Spacing.xl), contentAlignment = Alignment.Center) {
            FilledTonalButton(
                { confirmUninstall = true },
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer),
            ) {
                Icon(Icons.Default.Delete, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(Res.string.ext_uninstall))
            }
        }
    }
    page.usage?.takeIf { browserOpen }?.let { usage ->
        HiddenBrowserDialog(usage, page.nowMillis, clearing = clearing.busy, onClear = {
            browserOpen = false
            clearing.run {
                events.clearWebView()
                notices.show(getString(Res.string.ext_webview_cleared))
            }
        }, onDismiss = { browserOpen = false })
    }
    if (confirmUninstall) {
        ConfirmDialog(
            title = stringResource(Res.string.ext_uninstall_title),
            confirmLabel = stringResource(Res.string.ext_uninstall),
            destructive = true,
            onConfirm = { r.run { onUninstall() } },
            onDismiss = { confirmUninstall = false },
        )
    }
}

@Composable
private fun ActionError(r: ActionRunner) {
    r.error?.let { ErrorNote(it, stringResource(CoreRes.string.common_failed, errorSummary(it)), r.retry, "ext-action-error") }
}

/** Every address the extension may reach with who added it; with [open], also the field that adds one, and a button on each the person added there that removes it. */
@Composable
private fun AddressesSection(addresses: List<ReachableAddress>, open: Boolean, onAdd: suspend (String) -> Unit, onRemove: suspend (String) -> Unit) {
    val r = rememberActionRunner()
    var host by remember { mutableStateOf("") }
    SectionHeader(stringResource(Res.string.ext_addresses_title), inset = GroupInset)
    SettingsGroup(Modifier.testTag("ext-addresses")) {
        addresses.forEach { a ->
            SettingRow(a.host) {
                Text(
                    stringResource(if (a.addedByUser) Res.string.ext_address_added else Res.string.ext_address_own),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (a.granted) {
                    IconAction(Icons.Default.Delete, stringResource(Res.string.ext_remove_instance), { r.run { onRemove(a.host) } }, TrailingIcon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (addresses.isEmpty()) SettingNote(stringResource(Res.string.ext_no_addresses))
        if (open) {
            SettingNote(stringResource(Res.string.ext_instances_hint))
            InputRow(host, { host = it }, stringResource(Res.string.ext_instance_label), stringResource(Res.string.ext_add_instance), enabled = !r.busy) {
                r.run {
                    onAdd(host)
                    host = ""
                }
            }
            ActionError(r)
        }
    }
}

private val RATE_PRESETS = listOf(10, 30, 60, 120)

@Composable
private fun CommentsRow(s: CommentSurfaces, onChange: (Boolean) -> Unit) {
    if (s.below.off == SurfaceOff.UNSUPPORTED) return
    val hint = if (s.belowSwitch) Res.string.ext_comments_hint else Res.string.ext_comments_all_off
    SwitchRow(stringResource(Res.string.ext_comments), stringResource(hint), s.sourceSwitch && s.belowSwitch, enabled = s.belowSwitch, onChange = onChange)
}

@Composable
private fun RateLimitRow(limit: RateLimit, onChange: (RateLimit) -> Unit) {
    val options = listOf<Pair<RateLimit, String>>(RateLimit.Auto to stringResource(Res.string.ext_rate_auto)) +
        RATE_PRESETS.map { RateLimit.Fixed(it) to stringResource(Res.string.ext_rate_per_minute, it) } +
        (RateLimit.Off to stringResource(Res.string.ext_rate_off))
    ChoiceRow(stringResource(Res.string.ext_rate_limit), stringResource(Res.string.ext_rate_limit_hint), options, limit, onPick = onChange)
}

// why: a route needs a paired device, so the row shows only once this device has one
@Composable
private fun RelayRouteRow(extensionId: String, page: ExtensionPageUi, onChange: (RelayRoute) -> Unit) {
    val devices = page.devices
    if (devices.isEmpty()) return
    val options = listOf<Pair<RelayRoute, String>>(RelayRoute.Auto to stringResource(Res.string.ext_relay_auto), RelayRoute.Off to stringResource(Res.string.ext_relay_off)) +
        devices.map { RelayRoute.Through(it.id) to stringResource(Res.string.ext_relay_through, it.name) }
    val now = page.movedTo?.let { id -> devices.firstOrNull { it.id == id }?.name }
    val hint = now?.let { stringResource(Res.string.ext_relay_now, it) } ?: stringResource(Res.string.ext_relay_hint)
    ChoiceRow(stringResource(Res.string.ext_relay), hint, options, page.relay, onPick = onChange)
}

/** The settings [specs] an extension declares, each stored by itself with [onSetting] or, for a secret, [onSecret]. */
@Composable
internal fun DeclaredSettings(extensionId: String, specs: List<SettingSpec>, page: ExtensionPageUi, onSetting: (key: String, value: String?) -> Unit, onSecret: (key: String, value: String?) -> Unit) = specs.forEach { DeclaredSettingRow(extensionId, it, specs, page, onSetting, onSecret) }

@Composable
private fun DeclaredSettingRow(extensionId: String, spec: SettingSpec, specs: List<SettingSpec>, page: ExtensionPageUi, onSetting: (key: String, value: String?) -> Unit, onSecret: (key: String, value: String?) -> Unit) {
    val stored = page.settings[spec.key]
    val texts = LocalExtensionTexts.current
    fun save(value: String?) = onSetting(spec.key, value)
    val title = spec.title?.let { texts.of(extensionId, it) }
    val hint = spec.hint?.let { texts.of(extensionId, it) }
    when (spec.type) {
        SETTING_REGION -> {
            val options = listOf<Pair<String?, String>>(null to stringResource(Res.string.ext_region_auto)) + remember { regionNames() }
            ChoiceRow(title ?: stringResource(Res.string.ext_region), hint ?: stringResource(Res.string.ext_region_hint), options, stored, onPick = ::save)
        }

        SETTING_CHOICE -> {
            val options = spec.options.map { it.value to texts.of(extensionId, it.title) }
            ChoiceRow(title.orEmpty(), hint, options, stored ?: spec.default ?: spec.options.first().value) { save(it.takeUnless { v -> v == spec.default }) }
        }

        SETTING_TOGGLE -> SwitchRow(title.orEmpty(), hint, (stored ?: spec.default) == "true") { save(if (it) "true" else "false") }

        SETTING_TEXT -> TextSettingField(title.orEmpty(), hint, stored, "ext-setting-${spec.key}", ::save)

        SETTING_SERVER -> ServerSettingField(title.orEmpty(), hint, stored, "ext-setting-${spec.key}", ::save)

        SETTING_SECRET -> {
            SecretSettingField(
                spec,
                title.orEmpty(),
                hint,
                cleartextServer(specs.filter { it.type == SETTING_SERVER }.map { page.settings[it.key] }),
                spec.key in page.secrets,
            ) { onSecret(spec.key, it) }
            page.refusedSecrets[spec.key]?.let { SettingNote(secretNotSavedText(page.secretStore, it), color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun WebViewRows(page: ExtensionPageUi, runner: ActionRunner, events: ExtensionPageEvents) {
    val notices = LocalNotices.current
    val session = page.webView
    val webViewAvailable = page.webViewAvailable
    val hint = when {
        !webViewAvailable -> stringResource(Res.string.ext_webview_unavailable)
        session.cookieCount > 0 -> pluralStringResource(Res.plurals.ext_webview_saved, session.cookieCount, session.cookieCount)
        else -> stringResource(Res.string.ext_webview_hint)
    }
    SettingRow(stringResource(Res.string.ext_webview_open), hint, enabled = webViewAvailable) {
        FilledTonalButton(
            onClick = {
                runner.run {
                    if (events.openWebView()) notices.show(getString(Res.string.ext_webview_synced))
                }
            },
            modifier = Modifier.testTag("ext-webview-open"),
            enabled = !runner.busy && webViewAvailable,
        ) {
            Text(stringResource(Res.string.ext_webview_open_button))
        }
    }
    if (session.hasData) {
        SettingRow(stringResource(Res.string.ext_webview_clear), stringResource(Res.string.ext_webview_clear_hint)) {
            IconAction(
                Icons.Default.Delete,
                stringResource(Res.string.ext_webview_clear),
                {
                    runner.run {
                        events.clearWebView()
                        notices.show(getString(Res.string.ext_webview_cleared))
                    }
                },
                TrailingIcon.testTag("ext-webview-clear"),
                enabled = !runner.busy,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
