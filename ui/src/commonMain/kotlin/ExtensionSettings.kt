package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.core.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.core.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.core.extension.RepoPreview
import io.gitlab.marcosfariasdev.tyba.core.extension.addGrant
import io.gitlab.marcosfariasdev.tyba.core.extension.fingerprint
import io.gitlab.marcosfariasdev.tyba.core.extension.install
import io.gitlab.marcosfariasdev.tyba.core.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.core.extension.previewRepo
import io.gitlab.marcosfariasdev.tyba.core.extension.removeGrant
import io.gitlab.marcosfariasdev.tyba.core.extension.removeRepo
import io.gitlab.marcosfariasdev.tyba.core.extension.trustRepo
import io.gitlab.marcosfariasdev.tyba.core.extension.uninstall
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private class ActionRunner(private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    fun run(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            error = null
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: e::class.simpleName
            } finally {
                busy = false
            }
        }
    }
}

@Composable
private fun rememberActionRunner(): ActionRunner {
    val scope = rememberCoroutineScope()
    return remember { ActionRunner(scope) }
}

private data class Available(val repoUrl: String, val entry: IndexEntry)

@Composable
internal fun ExtensionSettings(library: Library, shown: SettingsSection?) {
    val dao = library.db.extensions()
    val repos by remember { dao.observeRepos() }.collectAsState(emptyList())
    val installed by remember { dao.observeInstalled() }.collectAsState(emptyList())
    val grants by remember { dao.observeGrants() }.collectAsState(emptyList())
    val r = rememberActionRunner()
    var offered by remember { mutableStateOf<List<Available>?>(null) }
    var uninstallId by remember { mutableStateOf<String?>(null) }
    var approval by remember { mutableStateOf<Triple<String, IndexEntry, Set<String>>?>(null) }
    var message by remember { mutableStateOf<StringResource?>(null) }
    var input by remember { mutableStateOf("") }
    var firstUse by remember { mutableStateOf<RepoPreview?>(null) }
    var removeRepoUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(repos) {
        offered = null
        r.error = null
        offered = repos.flatMap { repo ->
            try {
                library.previewRepo(repo.url).index.extensions.map { Available(repo.url, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                r.error = e.message ?: e::class.simpleName
                emptyList()
            }
        }
    }

    fun doInstall(repoUrl: String, entry: IndexEntry, approved: Boolean) = r.run {
        when (val res = library.install(repoUrl, entry, approved)) {
            InstallResult.Installed -> approval = null
            is InstallResult.NeedsApproval -> approval = Triple(repoUrl, entry, res.domains)
        }
    }

    val available = offered.orEmpty().filter { a -> installed.none { it.id == a.entry.id } }
    val federated = installed.filter { runCatching { it.parsedManifest().userDomains }.getOrDefault(false) }
    // why: on a phone the empty sections hide; in a wide window each is its own page and says why it is empty
    val alone = shown != null
    val loaded = offered != null || repos.isEmpty()

    Section(SettingsSection.REPOS, shown) {
        InputRow(input, { input = it }, stringResource(Res.string.ext_repo_url_label), stringResource(Res.string.ext_add_repo), enabled = !r.busy) {
            message = null
            r.run {
                val p = library.previewRepo(input)
                when (p.key) {
                    is KeyCheck.FirstUse -> firstUse = p
                    KeyCheck.Trusted -> message = Res.string.ext_already_added
                    KeyCheck.Mismatch -> message = Res.string.ext_key_mismatch
                }
            }
        }
        message?.let { SettingNote(stringResource(it), if (it == Res.string.ext_key_mismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
        if ((offered == null && repos.isNotEmpty()) || r.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter))
        r.error?.let { SettingNote(stringResource(Res.string.common_failed, it), MaterialTheme.colorScheme.error) }
        if (repos.isEmpty()) SettingNote(stringResource(Res.string.ext_no_repos))
        repos.forEach { repo ->
            ActionRow(repo.url, stringResource(Res.string.ext_fingerprint, repo.fingerprint()), stringResource(Res.string.ext_remove)) { removeRepoUrl = repo.url }
        }
    }

    if (alone || installed.isNotEmpty()) Section(SettingsSection.INSTALLED, shown) {
        installed.forEach { ext ->
            val update = offered?.firstOrNull { it.entry.id == ext.id && it.entry.version != ext.version }
            SettingRow(ext.name, stringResource(Res.string.ext_meta, ext.version, host(ext.repoUrl)), leading = { Avatar(ext.name) }) {
                if (update != null) FilledTonalButton(enabled = !r.busy, onClick = { doInstall(update.repoUrl, update.entry, false) }) {
                    Text(stringResource(Res.string.ext_update))
                }
                IconAction(Icons.Default.Delete, stringResource(Res.string.ext_uninstall), { uninstallId = ext.id }, TrailingIcon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (installed.isEmpty()) SettingNote(stringResource(Res.string.ext_none_installed))
    }

    if (alone || available.isNotEmpty()) Section(SettingsSection.AVAILABLE, shown) {
        available.forEach { a ->
            SettingRow(a.entry.name, stringResource(Res.string.ext_meta, a.entry.version, host(a.repoUrl)), leading = { Avatar(a.entry.name) }) {
                FilledTonalButton(enabled = !r.busy, onClick = { doInstall(a.repoUrl, a.entry, false) }) { Text(stringResource(Res.string.ext_install)) }
            }
        }
        if (alone && !loaded) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter))
        if (alone && loaded && available.isEmpty()) SettingNote(stringResource(when {
            repos.isEmpty() -> Res.string.ext_no_repos
            installed.isEmpty() -> Res.string.ext_none_offered
            else -> Res.string.ext_none_available
        }))
    }
    if (!alone && offered != null && repos.isNotEmpty() && installed.isEmpty() && available.isEmpty()) SettingNote(stringResource(Res.string.ext_none_offered))

    if (alone || federated.isNotEmpty()) Section(SettingsSection.INSTANCES, shown) {
        federated.forEach { ext ->
            var host by remember(ext.id) { mutableStateOf("") }
            Text(ext.name, Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs), style = MaterialTheme.typography.titleSmall)
            grants.filter { it.extensionId == ext.id }.forEach { g ->
                SettingRow(g.domain) {
                    IconAction(Icons.Default.Delete, stringResource(Res.string.ext_remove_instance), { r.run { library.removeGrant(ext.id, g.domain) } }, TrailingIcon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            InputRow(host, { host = it }, stringResource(Res.string.ext_instance_label), stringResource(Res.string.ext_add_instance), enabled = !r.busy) {
                r.run { library.addGrant(ext.id, host); host = "" }
            }
        }
        if (federated.isEmpty()) SettingNote(stringResource(Res.string.ext_no_instances))
    }

    uninstallId?.let { id ->
        ConfirmDialog(
            title = stringResource(Res.string.ext_uninstall_title),
            confirmLabel = stringResource(Res.string.ext_uninstall),
            destructive = true,
            onConfirm = { r.run { library.uninstall(id) } },
            onDismiss = { uninstallId = null },
        )
    }
    approval?.let { (url, entry, domains) ->
        AlertDialog(
            onDismissRequest = { approval = null },
            title = { Text(stringResource(Res.string.ext_approve_title)) },
            text = {
                Column {
                    Text(stringResource(Res.string.ext_approve_text))
                    domains.sorted().forEach { Text(it, fontFamily = FontFamily.Monospace) }
                }
            },
            confirmButton = { TextButton({ approval = null; doInstall(url, entry, true) }) { Text(stringResource(Res.string.ext_approve)) } },
            dismissButton = { TextButton({ approval = null }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }

    firstUse?.let { p ->
        AlertDialog(
            onDismissRequest = { firstUse = null },
            title = { Text(stringResource(Res.string.ext_trust_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(p.url)
                    Text((p.key as KeyCheck.FirstUse).fingerprint, fontFamily = FontFamily.Monospace)
                    Text(stringResource(Res.string.ext_trust_warning))
                }
            },
            confirmButton = { TextButton({ firstUse = null; input = ""; r.run { library.trustRepo(p) } }) { Text(stringResource(Res.string.ext_trust)) } },
            dismissButton = { TextButton({ firstUse = null }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }
    removeRepoUrl?.let { url ->
        ConfirmDialog(
            title = stringResource(Res.string.ext_remove_repo_title),
            text = stringResource(Res.string.ext_remove_repo_warning),
            confirmLabel = stringResource(Res.string.ext_remove),
            destructive = true,
            onConfirm = { r.run { library.removeRepo(url) } },
            onDismiss = { removeRepoUrl = null },
        )
    }
}

@Composable
private fun InputRow(value: String, onValue: (String) -> Unit, label: String, action: String, enabled: Boolean, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(value, onValue, Modifier.weight(1f), label = { Text(label) }, singleLine = true)
        // why: the field's label sits on its top border, so the button is centred on the field's box rather than on the row
        FilledTonalButton(onAction, Modifier.padding(top = Spacing.sm), enabled = enabled && value.isNotBlank()) { Text(action) }
    }
}

private fun host(url: String) = url.substringAfter("://").substringBefore('/')
