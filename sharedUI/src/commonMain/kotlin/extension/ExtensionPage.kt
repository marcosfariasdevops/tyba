package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_CHOICE
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_REGION
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SECRET
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SERVER
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_TEXT
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_TOGGLE
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.commentsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.iconBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentSurfaces
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SurfaceOff
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.sharedui.ActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.ErrorNote
import io.gitlab.marcosfariasdev.tyba.sharedui.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.OriginBadge
import io.gitlab.marcosfariasdev.tyba.sharedui.SearchKeyRows
import io.gitlab.marcosfariasdev.tyba.sharedui.SecretSettingField
import io.gitlab.marcosfariasdev.tyba.sharedui.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.ServerSettingField
import io.gitlab.marcosfariasdev.tyba.sharedui.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.TextSettingField
import io.gitlab.marcosfariasdev.tyba.sharedui.TitlesLanguageRow
import io.gitlab.marcosfariasdev.tyba.sharedui.errorSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.available
import io.gitlab.marcosfariasdev.tyba.sharedui.regionNames
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberCleartextServer
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_add_instance
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_comments
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_comments_all_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_comments_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_instance_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_instances_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_instances_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_page_domains_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_page_no_domains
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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.InnerPage
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.LocalInnerPage
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.TrailingIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** One extension: its header, then its settings, instances and domains as grouped tiles like the rest of Settings, and Uninstall. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ExtensionPage(
    ext: InstalledExtension,
    grants: List<Grant>,
    onBack: () -> Unit,
    onAddGrant: suspend (String) -> Unit,
    onRemoveGrant: suspend (String) -> Unit,
    onUninstall: suspend () -> Unit,
) {
    BackHandler { onBack() }
    // why: the setting rows below still read Library (prefs, comments, relay, WebView) until their own features move
    val library = LocalPlayerUi.current.library
    val m = remember(ext.manifest) { runCatching { ext.parsedManifest() }.getOrNull() }
    val r = rememberActionRunner()
    var host by remember(ext.id) { mutableStateOf("") }
    var confirmUninstall by remember { mutableStateOf(false) }
    val inset = Spacing.gutter + GroupInset
    Column {
        PageBack(onBack, ext.name)
        Column(Modifier.fillMaxWidth().padding(horizontal = inset), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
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
        SectionHeader(stringResource(Res.string.ext_settings_title), inset)
        SettingsGroup {
            SearchKeyRows(library, ext.id)
            RateLimitRow(library, ext.id)
            TitlesLanguageRow(library, ext.id, m?.sources.orEmpty().flatMap { it.languages.orEmpty() }.ifEmpty { m?.languages.orEmpty() })
            RelayRouteRow(library, ext.id)
            CommentsRow(library, ext.id)
            val declared = m?.settings.orEmpty()
            declared.forEach { DeclaredSettingRow(library, ext.id, it, declared) }
            if (m != null && Capability.WEBVIEW in m.capabilities) {
                WebViewRows(library, ext.id, r)
            }
        }
        if (m?.userDomains != true) {
            r.error?.let { ErrorNote(it, stringResource(Res.string.common_failed, errorSummary(it)), r.retry, "ext-action-error") }
        }
        if (m?.userDomains == true) {
            SectionHeader(stringResource(Res.string.ext_instances_title), inset)
            SettingsGroup {
                SettingNote(stringResource(Res.string.ext_instances_hint))
                grants.forEach { g ->
                    SettingRow(g.domain) {
                        IconAction(Icons.Default.Delete, stringResource(Res.string.ext_remove_instance), { r.run { onRemoveGrant(g.domain) } }, TrailingIcon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                InputRow(host, { host = it }, stringResource(Res.string.ext_instance_label), stringResource(Res.string.ext_add_instance), enabled = !r.busy) {
                    r.run {
                        onAddGrant(host)
                        host = ""
                    }
                }
                r.error?.let { ErrorNote(it, stringResource(Res.string.common_failed, errorSummary(it)), r.retry, "ext-action-error") }
            }
        }
        SectionHeader(stringResource(Res.string.ext_page_domains_title), inset)
        SettingsGroup {
            m?.domains.orEmpty().forEach { SettingRow(it) }
            if (m?.domains.isNullOrEmpty()) SettingNote(stringResource(Res.string.ext_page_no_domains))
        }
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

/**
 * The back arrow of a page inside the Extensions category, with [title] beside it for a list page. [barTitle] is what the app bar says instead on one pane, where it also takes the arrow ([InnerPage]).
 */
@Composable
internal fun PageBack(onBack: () -> Unit, title: String? = null, barTitle: String? = title) {
    val inner = LocalInnerPage.current
    DisposableEffect(inner, barTitle) {
        inner?.title = barTitle
        inner?.back = onBack
        onDispose {
            inner?.title = null
            inner?.back = null
        }
    }
    if (inner?.inAppBar == true) return
    Row(
        Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nav_back), onBack)
        if (title != null) Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

private val RATE_PRESETS = listOf(10, 30, 60, 120)

@Composable
private fun CommentsRow(library: Library, extensionId: String) {
    val s by remember(library, extensionId) { library.streams.commentSurfaces(extensionId, null, false) }.collectAsState(CommentSurfaces())
    if (s.below.off == SurfaceOff.UNSUPPORTED) return
    val scope = rememberCoroutineScope()
    val hint = if (s.belowSwitch) Res.string.ext_comments_hint else Res.string.ext_comments_all_off
    SwitchRow(stringResource(Res.string.ext_comments), stringResource(hint), s.sourceSwitch && s.belowSwitch, enabled = s.belowSwitch) { scope.launch { library.prefs.set(commentsPref(extensionId), it) } }
}

@Composable
private fun RateLimitRow(library: Library, extensionId: String) {
    val limit = rememberPref(library.prefs, rateLimitPref(extensionId))
    val options = listOf<Pair<RateLimit, String>>(RateLimit.Auto to stringResource(Res.string.ext_rate_auto)) +
        RATE_PRESETS.map { RateLimit.Fixed(it) to stringResource(Res.string.ext_rate_per_minute, it) } +
        (RateLimit.Off to stringResource(Res.string.ext_rate_off))
    ChoiceRow(stringResource(Res.string.ext_rate_limit), stringResource(Res.string.ext_rate_limit_hint), options, limit.value) { limit.set(it) }
}

// why: a route needs a paired device, so the row shows only once this device has one
@Composable
private fun RelayRouteRow(library: Library, extensionId: String) {
    val sync = library.deviceSync
    val overview by remember(sync) { sync.overview() }.collectAsState(null)
    val devices = overview?.peers.orEmpty().map { it.device }
    if (devices.isEmpty()) return
    val route = rememberPref(library.prefs, relayRoutePref(extensionId))
    val moved by library.sourceRelay.moved.collectAsState()
    val options = listOf<Pair<RelayRoute, String>>(RelayRoute.Auto to stringResource(Res.string.ext_relay_auto), RelayRoute.Off to stringResource(Res.string.ext_relay_off)) +
        devices.map { RelayRoute.Through(it.id) to stringResource(Res.string.ext_relay_through, it.name) }
    val now = moved[extensionId]?.let { id -> devices.firstOrNull { it.id == id }?.name }
    val hint = now?.let { stringResource(Res.string.ext_relay_now, it) } ?: stringResource(Res.string.ext_relay_hint)
    ChoiceRow(stringResource(Res.string.ext_relay), hint, options, route.value) { route.set(it) }
}

@Composable
private fun DeclaredSettingRow(library: Library, extensionId: String, spec: SettingSpec, specs: List<SettingSpec>) {
    val setting = rememberPref(library.prefs, extensionSettingPref(extensionId, spec.key))
    val stored = setting.value
    val texts = LocalExtensionTexts.current
    fun save(value: String?) = setting.set(value)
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

        SETTING_SECRET -> SecretSettingField(library, extensionId, spec, title.orEmpty(), hint, rememberCleartextServer(library, extensionId, specs))
    }
}

@Composable
private fun WebViewRows(library: Library, extensionId: String, runner: ActionRunner) {
    val notices = LocalNotices.current
    val session by remember(library, extensionId) { library.extensions.observeWebViewSession(extensionId) }.collectAsState(WebViewSessionSummary())
    val webViewAvailable = library.device.webView?.available == true
    val hint = when {
        !webViewAvailable -> stringResource(Res.string.ext_webview_unavailable)
        session.cookieCount > 0 -> pluralStringResource(Res.plurals.ext_webview_saved, session.cookieCount, session.cookieCount)
        else -> stringResource(Res.string.ext_webview_hint)
    }
    SettingRow(stringResource(Res.string.ext_webview_open), hint, enabled = webViewAvailable) {
        FilledTonalButton(
            onClick = {
                runner.run {
                    val outcome = library.extensions.openInteractiveWebView(extensionId)
                    if (!outcome.cancelled) notices.show(getString(Res.string.ext_webview_synced))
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
                        library.extensions.clearWebViewSession(extensionId)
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
