package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.player.CommentSurfaces
import io.gitlab.marcosfariasdev.tyba.core.player.SurfaceOff
import io.gitlab.marcosfariasdev.tyba.core.player.commentSurfaces
import io.gitlab.marcosfariasdev.tyba.core.extension.commentsPref
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.core.extension.extensionSettingPref
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import io.gitlab.marcosfariasdev.tyba.core.extension.iconBytes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import io.gitlab.marcosfariasdev.tyba.core.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.core.sync.RelayRoute
import io.gitlab.marcosfariasdev.tyba.core.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.core.extension.addGrant
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_CHOICE
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_REGION
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_TOGGLE
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import kotlinx.coroutines.launch
import io.gitlab.marcosfariasdev.tyba.core.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.core.extension.removeGrant
import io.gitlab.marcosfariasdev.tyba.core.library.Grant
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** One extension's settings: what it can reach, the instances you added if it takes user domains, its request limit and the settings it declares. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ExtensionPage(library: Library, ext: InstalledExtension, grants: List<Grant>, onBack: () -> Unit) {
    BackHandler { onBack() }
    val m = remember(ext.manifest) { runCatching { ext.parsedManifest() }.getOrNull() }
    val r = rememberActionRunner()
    var host by remember(ext.id) { mutableStateOf("") }
    Column {
        Row(Modifier.padding(Spacing.gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.lg)) {
            IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nav_back), onBack)
            ExtensionIcon(ext.name, remember(ext.manifest) { ext.iconBytes() })
            Column {
                Text(ext.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                Text(stringResource(Res.string.ext_meta, ext.version, origin(ext)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (m != null && m.sources.isNotEmpty()) {
            val texts = LocalExtensionTexts.current
            SettingNote(stringResource(Res.string.extension_sources, m.sources.joinToString { texts.of(ext.id, it.name) }))
        }
        SectionHeader(stringResource(Res.string.ext_page_domains_title))
        m?.domains.orEmpty().forEach { SettingRow(it) }
        if (m?.domains.isNullOrEmpty()) SettingNote(stringResource(Res.string.ext_page_no_domains))
        if (m?.userDomains == true) {
            SectionHeader(stringResource(Res.string.ext_instances_title))
            SettingNote(stringResource(Res.string.ext_instances_hint))
            grants.forEach { g ->
                SettingRow(g.domain) {
                    IconAction(Icons.Default.Delete, stringResource(Res.string.ext_remove_instance), { r.run { library.removeGrant(ext.id, g.domain) } }, TrailingIcon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            InputRow(host, { host = it }, stringResource(Res.string.ext_instance_label), stringResource(Res.string.ext_add_instance), enabled = !r.busy) {
                r.run { library.addGrant(ext.id, host); host = "" }
            }
            r.error?.let { SettingNote(stringResource(Res.string.common_failed, it), MaterialTheme.colorScheme.error) }
        }
        SectionHeader(stringResource(Res.string.ext_settings_title))
        RateLimitRow(library, ext.id)
        RelayRouteRow(library, ext.id)
        CommentsRow(library, ext.id)
        m?.settings.orEmpty().forEach { DeclaredSettingRow(library, ext.id, it) }
    }
}

private val RATE_PRESETS = listOf(10, 30, 60, 120)

@Composable
private fun CommentsRow(library: Library, extensionId: String) {
    val s by remember(library, extensionId) { library.commentSurfaces(extensionId, null, false) }.collectAsState(CommentSurfaces())
    if (s.below.off == SurfaceOff.UNSUPPORTED) return
    val scope = rememberCoroutineScope()
    val hint = if (s.belowSwitch) Res.string.ext_comments_hint else Res.string.ext_comments_all_off
    SwitchRow(stringResource(Res.string.ext_comments), stringResource(hint), s.sourceSwitch && s.belowSwitch, enabled = s.belowSwitch) { scope.launch { library.set(commentsPref(extensionId), it) } }
}

@Composable
private fun RateLimitRow(library: Library, extensionId: String) {
    val limit = rememberPref(library, rateLimitPref(extensionId))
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
    val route = rememberPref(library, relayRoutePref(extensionId))
    val moved by library.sourceRelay.moved.collectAsState()
    val options = listOf<Pair<RelayRoute, String>>(RelayRoute.Auto to stringResource(Res.string.ext_relay_auto), RelayRoute.Off to stringResource(Res.string.ext_relay_off)) +
        devices.map { RelayRoute.Through(it.id) to stringResource(Res.string.ext_relay_through, it.name) }
    val now = moved[extensionId]?.let { id -> devices.firstOrNull { it.id == id }?.name }
    val hint = now?.let { stringResource(Res.string.ext_relay_now, it) } ?: stringResource(Res.string.ext_relay_hint)
    ChoiceRow(stringResource(Res.string.ext_relay), hint, options, route.value) { route.set(it) }
}

@Composable
private fun DeclaredSettingRow(library: Library, extensionId: String, spec: SettingSpec) {
    val setting = rememberPref(library, extensionSettingPref(extensionId, spec.key))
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
    }
}
