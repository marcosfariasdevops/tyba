package io.gitlab.marcosfariasdev.tyba.ui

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
import io.gitlab.marcosfariasdev.tyba.core.extension.addGrant
import io.gitlab.marcosfariasdev.tyba.core.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.core.extension.removeGrant
import io.gitlab.marcosfariasdev.tyba.core.library.Grant
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** One extension's settings: what it can reach and, if it takes user domains, the instances you added. */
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
        } else SettingNote(stringResource(Res.string.ext_page_no_settings))
    }
}
