package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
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
fun ExtensionsPane(library: Library) {
    val dao = library.db.extensions()
    val repos by remember { dao.observeRepos() }.collectAsState(emptyList())
    val installed by remember { dao.observeInstalled() }.collectAsState(emptyList())
    val r = rememberActionRunner()
    var offered by remember { mutableStateOf<List<Available>?>(null) }
    var uninstallId by remember { mutableStateOf<String?>(null) }
    var approval by remember { mutableStateOf<Triple<String, IndexEntry, Set<String>>?>(null) }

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

    if (repos.isEmpty() && installed.isEmpty()) {
        EmptyScreen(Icons.Default.Extension, stringResource(Res.string.ext_no_repos))
        return
    }
    val available = offered.orEmpty().filter { a -> installed.none { it.id == a.entry.id } }
    Column(Modifier.fillMaxSize()) {
        if (offered == null || r.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        r.error?.let { Text(stringResource(Res.string.ext_error, it), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
        LazyColumn(Modifier.weight(1f)) {
            if (installed.isNotEmpty()) item { SectionHeader(stringResource(Res.string.ext_installed_title)) }
            items(installed, key = { "i:" + it.id }) { ext ->
                val update = offered?.firstOrNull { it.entry.id == ext.id && it.entry.version != ext.version }
                ListItem(
                    headlineContent = { Text(ext.name) },
                    supportingContent = { Text(stringResource(Res.string.ext_meta, ext.version, host(ext.repoUrl))) },
                    leadingContent = { LetterAvatar(ext.name) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (update != null) FilledTonalButton(enabled = !r.busy, onClick = { doInstall(update.repoUrl, update.entry, false) }) {
                                Text(stringResource(Res.string.ext_update))
                            }
                            IconButton({ uninstallId = ext.id }) { Icon(Icons.Default.Delete, stringResource(Res.string.ext_uninstall)) }
                        }
                    },
                )
            }
            if (available.isNotEmpty()) item { SectionHeader(stringResource(Res.string.ext_available_title)) }
            items(available, key = { "a:" + it.repoUrl + it.entry.id }) { a ->
                ListItem(
                    headlineContent = { Text(a.entry.name) },
                    supportingContent = { Text(stringResource(Res.string.ext_meta, a.entry.version, host(a.repoUrl))) },
                    leadingContent = { LetterAvatar(a.entry.name) },
                    trailingContent = {
                        Button(enabled = !r.busy, onClick = { doInstall(a.repoUrl, a.entry, false) }) { Text(stringResource(Res.string.ext_install)) }
                    },
                )
            }
            if (offered != null && installed.isEmpty() && available.isEmpty()) item {
                Text(stringResource(Res.string.ext_none_offered), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    uninstallId?.let { id ->
        AlertDialog(
            onDismissRequest = { uninstallId = null },
            title = { Text(stringResource(Res.string.ext_uninstall_title)) },
            confirmButton = { TextButton({ uninstallId = null; r.run { library.uninstall(id) } }) { Text(stringResource(Res.string.ext_uninstall)) } },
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

@Composable
fun ExtensionRepoSettings(library: Library) {
    val dao = library.db.extensions()
    val repos by remember { dao.observeRepos() }.collectAsState(emptyList())
    val installed by remember { dao.observeInstalled() }.collectAsState(emptyList())
    val grants by remember { dao.observeGrants() }.collectAsState(emptyList())
    val r = rememberActionRunner()
    var message by remember { mutableStateOf<Int?>(null) }
    var input by remember { mutableStateOf("") }
    var firstUse by remember { mutableStateOf<RepoPreview?>(null) }
    var removeRepoUrl by remember { mutableStateOf<String?>(null) }
    val mismatch = stringResource(Res.string.ext_key_mismatch)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), label = { Text(stringResource(Res.string.ext_repo_url_label)) }, singleLine = true)
            Button(enabled = !r.busy && input.isNotBlank(), onClick = {
                message = null
                r.run {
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
        r.error?.let { Text(stringResource(Res.string.ext_error, it), color = MaterialTheme.colorScheme.error) }

        repos.forEach { repo ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(repo.url, style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(Res.string.ext_fingerprint, repo.fingerprint()),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton({ removeRepoUrl = repo.url }) { Text(stringResource(Res.string.ext_remove)) }
                }
            }
        }

        val federated = installed.filter { runCatching { it.parsedManifest().userDomains }.getOrDefault(false) }
        if (federated.isNotEmpty()) {
            Text(stringResource(Res.string.ext_instances_title), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
            federated.forEach { ext ->
                var host by remember(ext.id) { mutableStateOf("") }
                Text(ext.name, style = MaterialTheme.typography.titleMedium)
                grants.filter { it.extensionId == ext.id }.forEach { g ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(g.domain, Modifier.weight(1f))
                        IconButton({ r.run { library.removeGrant(ext.id, g.domain) } }) {
                            Icon(Icons.Default.Delete, stringResource(Res.string.ext_remove_instance))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(host, { host = it }, Modifier.weight(1f), label = { Text(stringResource(Res.string.ext_instance_label)) }, singleLine = true)
                    Button(enabled = !r.busy && host.isNotBlank(), onClick = {
                        r.run { library.addGrant(ext.id, host); host = "" }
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
            confirmButton = { TextButton({ firstUse = null; input = ""; r.run { library.trustRepo(p) } }) { Text(stringResource(Res.string.ext_trust)) } },
            dismissButton = { TextButton({ firstUse = null }) { Text(stringResource(Res.string.ext_cancel)) } },
        )
    }
    removeRepoUrl?.let { url ->
        AlertDialog(
            onDismissRequest = { removeRepoUrl = null },
            title = { Text(stringResource(Res.string.ext_remove_repo_title)) },
            text = { Text(stringResource(Res.string.ext_remove_repo_warning)) },
            confirmButton = { TextButton({ removeRepoUrl = null; r.run { library.removeRepo(url) } }) { Text(stringResource(Res.string.ext_remove)) } },
            dismissButton = { TextButton({ removeRepoUrl = null }) { Text(stringResource(Res.string.ext_cancel)) } },
        )
    }
}

private fun host(url: String) = url.substringAfter("://").substringBefore('/')
