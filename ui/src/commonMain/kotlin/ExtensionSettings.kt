package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material.icons.filled.Check
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.extension.iconBytes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.core.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.core.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.core.extension.RepoPreview
import io.gitlab.marcosfariasdev.tyba.core.extension.fingerprint
import io.gitlab.marcosfariasdev.tyba.core.extension.install
import io.gitlab.marcosfariasdev.tyba.core.extension.isNewerVersion
import io.gitlab.marcosfariasdev.tyba.core.extension.isLocal
import io.gitlab.marcosfariasdev.tyba.core.extension.previewRepo
import io.gitlab.marcosfariasdev.tyba.core.extension.removeRepo
import io.gitlab.marcosfariasdev.tyba.core.extension.trustRepo
import io.gitlab.marcosfariasdev.tyba.core.extension.uninstall
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.grants
import io.gitlab.marcosfariasdev.tyba.core.library.extensionRepos
import io.gitlab.marcosfariasdev.tyba.core.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal class ActionRunner(private val scope: CoroutineScope) {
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
                error = e.errorText()
            } finally {
                busy = false
            }
        }
    }
}

@Composable
internal fun rememberActionRunner(): ActionRunner {
    val scope = rememberCoroutineScope()
    return remember { ActionRunner(scope) }
}

internal data class Available(val repoUrl: String, val entry: IndexEntry)

internal fun offersFrom(previews: List<RepoPreview>): Pair<List<Available>, List<String>> =
    previews.filter { it.key != KeyCheck.Mismatch }.flatMap { p -> p.index.extensions.map { Available(p.url, it) } } to
        previews.filter { it.key == KeyCheck.Mismatch }.map { it.url }

internal fun updateFor(ext: InstalledExtension, offered: List<Available>?): Available? =
    if (ext.isLocal) null else offered?.firstOrNull { it.entry.id == ext.id && isNewerVersion(it.entry.version, ext.version) }

// why: Settings > Updates links to an extension's rate limit, which lives on its page, so the link leaves the id here for this screen to open
internal val requestedExtensionPage = mutableStateOf<String?>(null)

@Composable
internal fun ExtensionSettings(library: Library, shown: SettingsSection?) {
    val allRepos by remember { library.extensionRepos() }.collectAsState(emptyList())
    val repos = allRepos.filter { !it.isLocal }
    val installed by remember { library.installedExtensions() }.collectAsState(emptyList())
    val grants by remember { library.grants() }.collectAsState(emptyList())
    val r = rememberActionRunner()
    var offered by remember { mutableStateOf<List<Available>?>(null) }
    var mismatched by remember { mutableStateOf<List<String>>(emptyList()) }
    var uninstallId by remember { mutableStateOf<String?>(null) }
    var approval by remember { mutableStateOf<Triple<String, IndexEntry, Set<String>>?>(null) }
    var message by remember { mutableStateOf<StringResource?>(null) }
    var input by remember { mutableStateOf("") }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var firstUse by remember { mutableStateOf<RepoPreview?>(null) }
    var removeRepoUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(repos) {
        offered = null
        mismatched = emptyList()
        r.error = null
        val previews = repos.mapNotNull { repo ->
            try {
                library.previewRepo(repo.url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                r.error = e.errorText()
                null
            }
        }
        val (offers, bad) = offersFrom(previews)
        offered = offers
        mismatched = bad
    }

    LaunchedEffect(requestedExtensionPage.value) { requestedExtensionPage.value?.let { openId = it; requestedExtensionPage.value = null } }
    val open = installed.firstOrNull { it.id == openId }
    if (open != null) {
        ExtensionPage(library, open, grants.filter { it.extensionId == open.id }, onBack = { openId = null })
        return
    }
    // why: the extension was uninstalled while its page was open
    LaunchedEffect(open) { if (open == null) openId = null }

    fun doInstall(repoUrl: String, entry: IndexEntry, approved: Boolean) = r.run {
        when (val res = library.install(repoUrl, entry, approved)) {
            InstallResult.Installed -> approval = null
            is InstallResult.NeedsApproval -> approval = Triple(repoUrl, entry, res.domains)
        }
    }

    val available = offered.orEmpty().filter { a -> installed.none { it.id == a.entry.id } }
    // why: a category page hides its empty sections; a section shown alone says why it is empty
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
        mismatched.forEach { SettingNote("${host(it)}: ${stringResource(Res.string.ext_key_mismatch)}", MaterialTheme.colorScheme.error) }
        if (repos.isEmpty()) SettingNote(stringResource(Res.string.ext_no_repos))
        repos.forEach { repo ->
            ActionRow(repo.url, stringResource(Res.string.ext_fingerprint, repo.fingerprint()), stringResource(Res.string.ext_remove)) { removeRepoUrl = repo.url }
        }
    }

    if (alone || installed.isNotEmpty()) Section(SettingsSection.INSTALLED, shown) {
        installed.forEach { ext ->
            val update = if (ext.isLocal) null else updateFor(ext, offered)
            SettingRow(ext.name, stringResource(Res.string.ext_meta, ext.version, origin(ext)), leading = { ExtensionIcon(ext.name, remember(ext.manifest) { ext.iconBytes() }) }, onClick = { openId = ext.id }) {
                if (update != null) FilledTonalButton(enabled = !r.busy, onClick = { doInstall(update.repoUrl, update.entry, false) }) {
                    Text(stringResource(Res.string.ext_update))
                }
                IconAction(Icons.Default.Settings, stringResource(Res.string.ext_settings), { openId = ext.id }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                IconAction(Icons.Default.Delete, stringResource(Res.string.ext_uninstall), { uninstallId = ext.id }, TrailingIcon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (installed.isEmpty()) SettingNote(stringResource(Res.string.ext_none_installed))
    }

    SearchKeysSection(library, shown)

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
    ManualInstallSection(library, shown)
    if (!alone && offered != null && repos.isNotEmpty() && installed.isEmpty() && available.isEmpty()) SettingNote(stringResource(Res.string.ext_none_offered))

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
            confirmButton = { ConfirmButton(stringResource(Res.string.ext_approve), Icons.Default.Check, { approval = null; doInstall(url, entry, true) }) },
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
            confirmButton = { ConfirmButton(stringResource(Res.string.ext_trust), Icons.Default.Check, { firstUse = null; input = ""; r.run { library.trustRepo(p) } }) },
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
internal fun InputRow(value: String, onValue: (String) -> Unit, label: String, action: String, enabled: Boolean, onAction: () -> Unit) {
    Row(
        Modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(value, onValue, Modifier.weight(1f), label = { Text(label) }, singleLine = true)
        // why: the field's label sits on its top border, so the button is centred on the field's box rather than on the row
        FilledTonalButton(onAction, Modifier.padding(top = Spacing.sm), enabled = enabled && value.isNotBlank()) { Text(action) }
    }
}

internal fun host(url: String) = url.substringAfter("://").substringBefore('/')

@Composable
internal fun origin(ext: InstalledExtension): String = if (ext.isLocal) stringResource(Res.string.ext_manual_origin) else host(ext.repoUrl)

/** Extensions settings, searched from Settings. */
internal val ExtensionsSearch = listOf(
    SettingEntry(SettingsSection.REPOS, Res.string.ext_repos_title, Res.string.ext_no_repos),
    SettingEntry(SettingsSection.INSTALLED, Res.string.ext_installed_title),
    SettingEntry(SettingsSection.SEARCH_KEYS, Res.string.search_keys_title, Res.string.search_keys_hint),
    SettingEntry(SettingsSection.SEARCH_KEYS, Res.string.search_keys_trigger),
    SettingEntry(SettingsSection.AVAILABLE, Res.string.ext_available_title),
    SettingEntry(SettingsSection.MANUAL_INSTALL, Res.string.ext_manual_title),
)
