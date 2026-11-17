package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun ExtensionSettings(library: Library) {
    val dao = library.db.extensions()
    val repos by remember { dao.observeRepos() }.collectAsState(emptyList())
    val installed by remember { dao.observeInstalled() }.collectAsState(emptyList())
    val grants by remember { dao.observeGrants() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<Int?>(null) }
    var input by remember { mutableStateOf("") }
    var firstUse by remember { mutableStateOf<RepoPreview?>(null) }
    var removeRepoUrl by remember { mutableStateOf<String?>(null) }
    var uninstallId by remember { mutableStateOf<String?>(null) }
    var approval by remember { mutableStateOf<Triple<String, IndexEntry, Set<String>>?>(null) }
    val mismatch = stringResource(Res.string.ext_key_mismatch)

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

    fun doInstall(repoUrl: String, entry: IndexEntry, approved: Boolean) = run {
        when (val r = library.install(repoUrl, entry, approved)) {
            InstallResult.Installed -> approval = null
            is InstallResult.NeedsApproval -> approval = Triple(repoUrl, entry, r.domains)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.ext_repos_title), style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), label = { Text(stringResource(Res.string.ext_repo_url_label)) }, singleLine = true)
            Button(enabled = !busy && input.isNotBlank(), onClick = {
                message = null
                run {
                    val p = library.previewRepo(input)
                    when (p.key) {
                        is KeyCheck.FirstUse -> firstUse = p
                        KeyCheck.Trusted -> message = 0
                        KeyCheck.Mismatch -> message = 1
                    }
                }
            }) { Text(stringResource(Res.string.ext_add_repo)) }
        }
        when (message) {
            0 -> Text(stringResource(Res.string.ext_already_added))
            1 -> Text(mismatch, color = MaterialTheme.colorScheme.error)
        }
        error?.let { Text(stringResource(Res.string.ext_error, it), color = MaterialTheme.colorScheme.error) }

        repos.forEach { repo ->
            var expanded by remember(repo.url) { mutableStateOf(false) }
            var entries by remember(repo.url) { mutableStateOf<List<IndexEntry>>(emptyList()) }
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(repo.url, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(Res.string.ext_fingerprint, repo.fingerprint()), fontFamily = FontFamily.Monospace)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({
                        expanded = !expanded
                        if (expanded) run { entries = library.previewRepo(repo.url).index.extensions }
                    }) { Text(stringResource(Res.string.ext_extensions)) }
                    OutlinedButton({ removeRepoUrl = repo.url }) { Text(stringResource(Res.string.ext_remove)) }
                }
                if (expanded) entries.forEach { e ->
                    val have = installed.firstOrNull { it.id == e.id }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(Res.string.ext_extension_entry, e.name, e.version))
                            have?.let { Text(stringResource(Res.string.ext_installed_version, it.version)) }
                        }
                        if (have?.version != e.version) {
                            Button(enabled = !busy, onClick = { doInstall(repo.url, e, false) }) {
                                Text(stringResource(if (have == null) Res.string.ext_install else Res.string.ext_update))
                            }
                        }
                    }
                }
            }
        }

        Text(stringResource(Res.string.ext_installed_title), style = MaterialTheme.typography.titleLarge)
        installed.forEach { ext ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.ext_installed_entry, ext.name, ext.version, ext.repoUrl), Modifier.weight(1f))
                OutlinedButton({ uninstallId = ext.id }) { Text(stringResource(Res.string.ext_uninstall)) }
            }
        }

        val federated = installed.filter { runCatching { it.parsedManifest().userDomains }.getOrDefault(false) }
        if (federated.isNotEmpty()) {
            Text(stringResource(Res.string.ext_instances_title), style = MaterialTheme.typography.titleLarge)
            federated.forEach { ext ->
                var host by remember(ext.id) { mutableStateOf("") }
                Text(ext.name, style = MaterialTheme.typography.titleMedium)
                grants.filter { it.extensionId == ext.id }.forEach { g ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(g.domain, Modifier.weight(1f))
                        IconButton({ run { library.removeGrant(ext.id, g.domain) } }) {
                            Icon(Icons.Default.Delete, stringResource(Res.string.ext_remove_instance))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(host, { host = it }, Modifier.weight(1f), label = { Text(stringResource(Res.string.ext_instance_label)) }, singleLine = true)
                    Button(enabled = !busy && host.isNotBlank(), onClick = {
                        run { library.addGrant(ext.id, host); host = "" }
                    }) { Text(stringResource(Res.string.ext_add_instance)) }
                }
            }
        }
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
            confirmButton = { TextButton({ firstUse = null; input = ""; run { library.trustRepo(p) } }) { Text(stringResource(Res.string.ext_trust)) } },
            dismissButton = { TextButton({ firstUse = null }) { Text(stringResource(Res.string.ext_cancel)) } },
        )
    }
    removeRepoUrl?.let { url ->
        AlertDialog(
            onDismissRequest = { removeRepoUrl = null },
            title = { Text(stringResource(Res.string.ext_remove_repo_title)) },
            text = { Text(stringResource(Res.string.ext_remove_repo_warning)) },
            confirmButton = { TextButton({ removeRepoUrl = null; run { library.removeRepo(url) } }) { Text(stringResource(Res.string.ext_remove)) } },
            dismissButton = { TextButton({ removeRepoUrl = null }) { Text(stringResource(Res.string.ext_cancel)) } },
        )
    }
    uninstallId?.let { id ->
        AlertDialog(
            onDismissRequest = { uninstallId = null },
            title = { Text(stringResource(Res.string.ext_uninstall_title)) },
            confirmButton = { TextButton({ uninstallId = null; run { library.uninstall(id) } }) { Text(stringResource(Res.string.ext_uninstall)) } },
            dismissButton = { TextButton({ uninstallId = null }) { Text(stringResource(Res.string.ext_cancel)) } },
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
            dismissButton = { TextButton({ approval = null }) { Text(stringResource(Res.string.ext_cancel)) } },
        )
    }
}
