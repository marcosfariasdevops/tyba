package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_URL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.adultSourcesShown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.fingerprint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.iconBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isLocal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isNewerVersion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.loadRejection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.widestAudience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.ExtensionHealth
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.HealthState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ErrorNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HoldLanding
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPageScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TrailingIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.errorSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.host
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.origin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.settingHint
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.SourceOrderSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_add_repo
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_already_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_audience_adult
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_audience_mixed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_fingerprint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_from_origin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_install
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_installed_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_key_mismatch
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_meta
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_none_available
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_none_installed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_none_offered
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_rejected
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_remove_repo_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_remove_repo_warning
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repo_unreachable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repo_url_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repos_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repos_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_source_order_entry
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_trust
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_trust_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_trust_warning
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_update
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_updates_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_summary_attention
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_summary_slow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_add_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_add_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_installed_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_no_repos
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_repos_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_order_title
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

internal data class Available(val repoUrl: String, val entry: IndexEntry)

internal fun offersFrom(previews: List<RepoPreview>): Pair<List<Available>, List<String>> = previews.filter { it.key != KeyCheck.Mismatch }.flatMap { p -> p.index.extensions.map { Available(p.url, it) } } to
    previews.filter { it.key == KeyCheck.Mismatch }.map { it.url }

// why: a small cap, so a long list of repos does not open a connection and hold an index for each of them at once
private const val REPOS_AT_ONCE = 4

/**
 * Asks each repo of [urls] for its index, [REPOS_AT_ONCE] at a time, and returns what answered in the order of [urls]. After each answer [onAnswer]
 * gets the previews so far in the order they came, so a list made of them only grows at its end, and the error of the last repo of [urls] that
 * failed. Call it on one thread, as the screen does.
 */
internal suspend fun previewRepos(urls: List<String>, preview: suspend (String) -> RepoPreview, onAnswer: (List<RepoPreview>, String?) -> Unit): List<RepoPreview> {
    val previews = arrayOfNulls<RepoPreview>(urls.size)
    val arrived = mutableListOf<RepoPreview>()
    val errors = arrayOfNulls<String>(urls.size)
    val slots = Semaphore(REPOS_AT_ONCE)
    coroutineScope {
        urls.forEachIndexed { i, url ->
            launch {
                slots.withPermit {
                    runCatchingExceptions { preview(url) }.fold(
                        {
                            previews[i] = it
                            arrived += it
                        },
                        { errors[i] = it.errorText() },
                    )
                }
                onAnswer(arrived.toList(), errors.lastOrNull { it != null })
            }
        }
    }
    return previews.filterNotNull()
}

internal fun visibleOffers(offers: List<Available>, adultShown: Boolean): List<Available> = if (adultShown) offers else offers.filterNot { it.entry.audience == Audience.ADULT }

internal fun updateFor(ext: InstalledExtension, offered: List<Available>?): Available? = if (ext.isLocal) null else offered?.firstOrNull { it.entry.id == ext.id && isNewerVersion(it.entry.version, ext.version) }

// why: an error elsewhere links to an extension's settings, which live on its page, so the link leaves the id here for this screen to open
internal val requestedExtensionPage = mutableStateOf<String?>(null)

private fun pageOf(section: SettingsSection?): ExtPage? = when (section) {
    SettingsSection.HEALTH -> ExtPage.HEALTH
    SettingsSection.INSTALLED -> ExtPage.INSTALLED
    SettingsSection.SOURCE_ORDER -> ExtPage.SOURCE_ORDER
    SettingsSection.REPOS -> ExtPage.REPOS
    SettingsSection.AVAILABLE, SettingsSection.MANUAL_INSTALL -> ExtPage.ADD
    else -> null
}

/** Settings › Sources & extensions: a short entry page, one tile for each of its pages, so it does not grow with the sources installed. [section] is the page a search result or a deep link opens. */
@Composable
internal fun ExtensionSettingsScreen(section: SettingsSection? = null, viewModel: ExtensionsViewModel = koinViewModel(), healthModel: ExtensionHealthViewModel = koinViewModel()) {
    val health by healthModel.health.collectAsStateWithLifecycle()
    val healthOpen by healthModel.open.collectAsStateWithLifecycle()
    val healthActions: HealthActions = healthModel
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val repos = state.repos.filter { !it.isLocal }
    val installedList = state.installed
    val installed = installedList.orEmpty()
    val grants = state.grants
    val r = rememberActionRunner()
    // why: [offered] waits for every repo, since an update is picked by the repos' order; Add extension lists [arrived], which only grows at its end
    var offered by remember { mutableStateOf<List<Available>?>(null) }
    var arrived by remember { mutableStateOf<List<Available>>(emptyList()) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var mismatched by remember { mutableStateOf<List<String>>(emptyList()) }
    var approval by remember { mutableStateOf<Triple<String, IndexEntry, Set<String>>?>(null) }
    var message by remember { mutableStateOf<StringResource?>(null) }
    var input by remember { mutableStateOf("") }
    val page = state.page
    val openId = state.openId
    // why: a search result or a deep link opens its page; a page the user has moved to since stays
    DisposableEffect(section) {
        pageOf(section)?.let(viewModel::openPage)
        onDispose {}
    }
    // why: a search hit in the section that already shows leaves [section] as it was, so the hit itself opens its page over the one the user moved to
    val focus = LocalSettingFocus.current
    val hit = focus.target?.section?.takeIf { it.category == SettingsCategory.SOURCES }
    DisposableEffect(hit) {
        if (hit != null) {
            viewModel.openExtension(null)
            viewModel.openPage(pageOf(hit))
        }
        onDispose {}
    }
    var firstUse by remember { mutableStateOf<RepoPreview?>(null) }
    var removeRepoUrl by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(repos, reload) {
        offered = null
        arrived = emptyList()
        mismatched = emptyList()
        r.error = null
        loadError = null
        val inOrder = previewRepos(repos.map { it.url }, viewModel::previewRepo) { previews, error ->
            val (offers, bad) = offersFrom(previews)
            arrived = offers
            mismatched = bad
            loadError = error
        }
        offered = offersFrom(inOrder).first
    }

    // why: the hit's page is there only once the stored page follows it and the installed extensions are read
    HoldLanding(hit != null && (installedList == null || openId != null || page != pageOf(hit)))
    // why: Back from the page a search hit opened returns to its results; one opened from the entry page since then returns there
    val leave = {
        viewModel.openPage(null)
        if (page != null && page == pageOf(section)) focus.toResults()
    }

    // why: an error elsewhere links to an extension's settings, which lives on its page, so the link leaves the id here; Back from that page returns to the Installed list
    DisposableEffect(requestedExtensionPage.value) {
        requestedExtensionPage.value?.let {
            viewModel.openPage(ExtPage.INSTALLED)
            viewModel.openExtension(it)
            requestedExtensionPage.value = null
        }
        onDispose {}
    }
    val open = installed.firstOrNull { it.id == openId }
    // why: the extension was uninstalled while its page was open; wait until the installed list has loaded before clearing
    DisposableEffect(installedList, open) {
        if (installedList != null && openId != null && open == null) viewModel.openExtension(null)
        onDispose {}
    }

    fun doInstall(repoUrl: String, entry: IndexEntry, approved: Set<String>) = r.run {
        when (val res = viewModel.install(repoUrl, entry, approved)) {
            InstallResult.Installed -> approval = null
            is InstallResult.NeedsApproval -> approval = Triple(repoUrl, entry, res.domains)
        }
    }

    val loaded = offered != null || repos.isEmpty()
    val updates = installed.count { updateFor(it, offered) != null }
    val actionError: @Composable () -> Unit = {
        r.error?.let { ErrorNote(it, stringResource(CoreRes.string.common_failed, errorSummary(it)), r.retry, "ext-action-error") }
    }
    val loadNotes: @Composable () -> Unit = {
        // why: the whole text of a failed fetch runs to many lines, so the row names the failure and keeps the text for Details
        if (r.error == null) loadError?.let { ErrorNote(it, stringResource(Res.string.ext_repo_unreachable), { reload++ }, "ext-repo-error") }
        mismatched.forEach { SettingNote("${host(it)}: ${stringResource(Res.string.ext_key_mismatch)}", color = MaterialTheme.colorScheme.error) }
    }
    val status: @Composable () -> Unit = {
        if ((offered == null && repos.isNotEmpty()) || r.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter))
        actionError()
        loadNotes()
    }

    if (open != null) {
        ExtensionPage(
            open,
            grants.filter { it.extensionId == open.id },
            onBack = { viewModel.openExtension(null) },
            page = state.extension ?: ExtensionPageUi(),
            sources = state.sources,
            keys = state.keys,
            titlesGlobal = state.titlesGlobal,
            events = ExtensionPageEvents(
                onSearchKey = viewModel::setSearchKey,
                onRate = { viewModel.setRateLimit(open.id, it) },
                onTitlesLanguage = { viewModel.setTitlesLanguage(open.id, it) },
                onAi = { viewModel.setAi(open.id, it) },
                onRelay = { viewModel.setRelayRoute(open.id, it) },
                onComments = { viewModel.setComments(open.id, it) },
                onSetting = { key, value -> viewModel.setSetting(open.id, key, value) },
                onSecret = { key, value -> viewModel.setSecret(open.id, key, value) },
                openWebView = { viewModel.openWebView(open.id) },
                clearWebView = { viewModel.clearWebView(open.id) },
            ),
            onAddGrant = { viewModel.addGrant(open.id, it) }, onRemoveGrant = { viewModel.removeGrant(open.id, it) }, onUninstall = { viewModel.uninstall(open.id) },
        )
    } else {
        when (page) {
            null -> {
                SettingsGroup(Modifier.padding(vertical = Spacing.sm)) {
                    val count = pluralStringResource(Res.plurals.ext_installed_count, installed.size, installed.size)
                    NavRow(Setting.extHealthTitle, healthSummary(health)) { viewModel.openPage(ExtPage.HEALTH) }
                    NavRow(
                        stringResource(CoreRes.string.ext_installed_title),
                        if (updates > 0) count + " · " + pluralStringResource(Res.plurals.ext_updates_count, updates, updates) else count,
                        { viewModel.openPage(ExtPage.INSTALLED) },
                    )
                    NavRow(stringResource(CoreRes.string.source_order_title), stringResource(Res.string.ext_source_order_entry), { viewModel.openPage(ExtPage.SOURCE_ORDER) })
                    NavRow(
                        stringResource(CoreRes.string.ext_repos_title),
                        if (repos.isEmpty()) stringResource(Res.string.ext_repos_none) else pluralStringResource(Res.plurals.ext_repos_count, repos.size, repos.size),
                        { viewModel.openPage(ExtPage.REPOS) },
                    )
                    NavRow(stringResource(CoreRes.string.ext_add_title), stringResource(CoreRes.string.ext_add_hint), { viewModel.openPage(ExtPage.ADD) })
                }
                SearchKeysSection(null, state.sources.browseSources, state.keys, viewModel::setSearchTrigger)
            }

            ExtPage.HEALTH -> ExtensionHealthPage(health, healthOpen, healthActions, installed, { id, url -> viewModel.openWebView(id, url) }, viewModel::openExtension, leave)

            ExtPage.INSTALLED -> SubPage(stringResource(CoreRes.string.ext_installed_title), leave) {
                SettingsGroup(Modifier.padding(vertical = Spacing.sm)) {
                    if (r.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter))
                    r.error?.let { ErrorNote(it, stringResource(CoreRes.string.common_failed, errorSummary(it)), r.retry, "ext-action-error") }
                    installed.take(rowsByFrame(installed.size)).forEach { ext ->
                        val update = if (ext.isLocal) null else updateFor(ext, offered)
                        val rejected = remember(ext.manifest) { ext.loadRejection() }
                        val meta = installedExtensionMeta(ext)
                        NavRow(
                            ext.name,
                            rejected?.let { meta + " · " + stringResource(Res.string.ext_rejected, it) } ?: meta,
                            { ExtensionIcon(ext.name, remember(ext.manifest) { ext.iconBytes() }) },
                            { viewModel.openExtension(ext.id) },
                        ) {
                            if (update != null) {
                                FilledTonalButton(enabled = !r.busy, onClick = { doInstall(update.repoUrl, update.entry, emptySet()) }) {
                                    Text(stringResource(Res.string.ext_update))
                                }
                            }
                        }
                    }
                    if (installed.isEmpty()) SettingNote(stringResource(Res.string.ext_none_installed))
                }
            }

            ExtPage.SOURCE_ORDER -> SubPage(stringResource(CoreRes.string.source_order_title), leave) { SourceOrderSection(SettingsSection.SOURCE_ORDER, state.sourceOrder, state.sources, viewModel::setSourceOrder) }

            ExtPage.REPOS -> SubPage(stringResource(CoreRes.string.ext_repos_title), leave) {
                SettingsGroup(Modifier.padding(vertical = Spacing.sm)) {
                    InputRow(input, { input = it }, stringResource(Res.string.ext_repo_url_label), stringResource(Res.string.ext_add_repo), enabled = !r.busy) {
                        message = null
                        r.run {
                            val p = viewModel.previewRepo(input)
                            when (p.key) {
                                is KeyCheck.FirstUse -> firstUse = p
                                KeyCheck.Trusted -> if (repos.none { it.url == p.url }) viewModel.trustRepo(p) else message = Res.string.ext_already_added
                                KeyCheck.Mismatch -> message = Res.string.ext_key_mismatch
                            }
                        }
                    }
                    message?.let { SettingNote(stringResource(it), color = if (it == Res.string.ext_key_mismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
                    status()
                    if (repos.none { it.url == OFFICIAL_REPO_URL }) OfficialRepoOffer(r.busy) { r.run { viewModel.addOfficialRepo() } }
                    if (repos.isEmpty()) SettingNote(stringResource(CoreRes.string.ext_no_repos))
                    repos.forEach { repo ->
                        SettingRow(repoTitle(repo.url), stringResource(Res.string.ext_fingerprint, repo.fingerprint())) {
                            IconAction(Icons.Default.Delete, stringResource(Res.string.ext_remove), { removeRepoUrl = repo.url }, TrailingIcon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            ExtPage.ADD -> SubPage(stringResource(CoreRes.string.ext_add_title), leave) {
                Section(SettingsSection.AVAILABLE, null) {
                    val gate = LocalContentGate.current
                    val available = remember(arrived, installed, gate) {
                        visibleOffers(arrived, adultSourcesShown(gate.max, gate.sfwMode)).filter { a -> installed.none { it.id == a.entry.id } }
                    }
                    // why: what a late answer brings goes below the rows, so none of them moves under the finger
                    if (r.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter))
                    actionError()
                    available.forEach { a -> key(a.repoUrl, a.entry.id) { AvailableRow(a, r.busy) { doInstall(a.repoUrl, a.entry, emptySet()) } } }
                    if (!loaded) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter))
                    loadNotes()
                    if (loaded && available.isEmpty()) {
                        SettingNote(
                            stringResource(
                                when {
                                    repos.isEmpty() -> CoreRes.string.ext_no_repos
                                    installed.isEmpty() -> Res.string.ext_none_offered
                                    else -> Res.string.ext_none_available
                                },
                            ),
                        )
                    }
                }
                ManualInstallSection(null) { ext, approved -> viewModel.installUnsigned(ext, approved) }
            }
        }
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
            confirmButton = {
                ConfirmButton(stringResource(Res.string.ext_approve), Icons.Default.Check, {
                    approval = null
                    doInstall(url, entry, domains)
                })
            },
            dismissButton = { TextButton({ approval = null }) { Text(stringResource(CoreRes.string.common_cancel)) } },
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
            confirmButton = {
                ConfirmButton(stringResource(Res.string.ext_trust), Icons.Default.Check, {
                    firstUse = null
                    input = ""
                    r.run { viewModel.trustRepo(p) }
                })
            },
            dismissButton = { TextButton({ firstUse = null }) { Text(stringResource(CoreRes.string.common_cancel)) } },
        )
    }
    removeRepoUrl?.let { url ->
        ConfirmDialog(
            title = stringResource(Res.string.ext_remove_repo_title),
            text = stringResource(Res.string.ext_remove_repo_warning),
            confirmLabel = stringResource(Res.string.ext_remove),
            destructive = true,
            onConfirm = { r.run { viewModel.removeRepo(url) } },
            onDismiss = { removeRepoUrl = null },
        )
    }
}

@Composable
internal fun InputRow(value: String, onValue: (String) -> Unit, label: String, action: String, enabled: Boolean, onAction: () -> Unit) {
    Row(
        Modifier.groupTile().padding(horizontal = TileInset, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(value, onValue, Modifier.weight(1f), label = { Text(label) }, singleLine = true)
        // why: the field's label sits on its top border, so the button is centred on the field's box rather than on the row
        FilledTonalButton(onAction, Modifier.padding(top = Spacing.sm), enabled = enabled && value.isNotBlank()) { Text(action) }
    }
}

@Composable
internal fun installedExtensionMeta(ext: InstalledExtension): String {
    val meta = stringResource(Res.string.ext_meta, ext.version, origin(ext))
    val audience = remember(ext.manifest) { runCatching { ext.parsedManifest().widestAudience() }.getOrNull() }
    return audienceMeta(meta, audience)
}

@Composable
private fun audienceMeta(meta: String, audience: Audience?): String {
    val label = when (audience) {
        Audience.ADULT -> Res.string.ext_audience_adult
        Audience.MIXED -> Res.string.ext_audience_mixed
        Audience.GENERAL, null -> return meta
    }
    return "$meta · ${stringResource(label)}"
}

/** One extension a repo offers with its version, host, optional origin and audience, and Install. */
@Composable
internal fun AvailableRow(a: Available, busy: Boolean, onInstall: () -> Unit) {
    val uri = LocalUriHandler.current
    val name = a.entry.origin.shownName()
    val from = name?.let { stringResource(Res.string.ext_from_origin, it) }
    val url = a.entry.origin.webUrl()
    val meta = stringResource(Res.string.ext_meta, a.entry.version, host(a.repoUrl))
    SettingRow(a.entry.name, audienceMeta(availableHint(meta, from), a.entry.audience), leading = { Avatar(a.entry.name) }) {
        if (from != null && url != null) IconAction(Icons.AutoMirrored.Filled.OpenInNew, from, { uri.openWeb(url) }, TrailingIcon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        FilledTonalButton(enabled = !busy, onClick = onInstall) { Text(stringResource(Res.string.ext_install)) }
    }
}

// why: composing every row in one frame freezes the window for a moment with many extensions, so a screenful comes first (#2251)
@Composable
internal fun rowsByFrame(total: Int): Int {
    val scroll = LocalPageScroll.current
    val row = with(LocalDensity.current) { MIN_ROW.roundToPx() }
    // why: a page left scrolled down gets the rows that fill it down to its place at once; with fewer, the scroll would jump up and stay there
    var shown by remember { mutableIntStateOf(Snapshot.withoutReadObservation { firstRows(scroll, row) }) }
    LaunchedEffect(total) {
        while (shown < total) {
            withFrameNanos {}
            shown += ROWS_PER_FRAME
        }
    }
    return minOf(shown, total)
}

private fun firstRows(scroll: ScrollState?, row: Int): Int {
    if (scroll == null || scroll.value == 0) return ROWS_PER_FRAME
    // why: a restored scroll has no viewport until the first measure, so only every row is sure to hold it
    if (scroll.viewportSize == 0) return Int.MAX_VALUE
    return maxOf(ROWS_PER_FRAME, (scroll.value + scroll.viewportSize) / row + 1)
}

internal const val ROWS_PER_FRAME = 8

// why: no row is shorter than a list item with one line
private val MIN_ROW = 56.dp

/** How many extensions need a look, for the row that opens their health; its hint while none does. */
@Composable
private fun healthSummary(health: List<ExtensionHealth>?): String? {
    val attention = health.orEmpty().count { it.state.needsAttention }
    val slow = health.orEmpty().count { it.state == HealthState.SLOW }
    val parts = listOfNotNull(
        if (attention > 0) pluralStringResource(Res.plurals.health_summary_attention, attention, attention) else null,
        if (slow > 0) pluralStringResource(Res.plurals.health_summary_slow, slow, slow) else null,
    )
    return if (parts.isEmpty()) settingHint(Setting.extHealthTitle) else parts.joinToString(" · ")
}
