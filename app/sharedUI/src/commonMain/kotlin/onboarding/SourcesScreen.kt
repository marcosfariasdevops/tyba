package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.adultSourcesShown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.iconBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifestOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.widestAudience
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.browseTypeName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ErrorNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPageScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.errorSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.core.host
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.ApproveInstallDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.DeclaredSettings
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.ExtensionPageUi
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.ExtensionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.OfficialRepoOffer
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.ServerSettingField
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.TrustRepoDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.rowsByFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.visibleOffers
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_add_repo
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_already_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_install
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_key_mismatch
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_meta
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repo_unreachable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repo_url_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_add_repo
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_add_repo_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_feeds
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_feeds_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_installed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_installing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_missing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_open_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_reaches
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_reaches_both
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_reaches_yours
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_servers
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_servers_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_set_up
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_set_up_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_unread
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private val SourceGroup.title: StringResource
    get() = when (this) {
        SourceGroup.OPEN -> Res.string.onboarding_sources_open
        SourceGroup.SERVERS -> Res.string.onboarding_sources_servers
        SourceGroup.FEEDS -> Res.string.onboarding_sources_feeds
    }

private val SourceGroup.hint: StringResource
    get() = when (this) {
        SourceGroup.OPEN -> Res.string.onboarding_sources_open_hint
        SourceGroup.SERVERS -> Res.string.onboarding_sources_servers_hint
        SourceGroup.FEEDS -> Res.string.onboarding_sources_feeds_hint
    }

/** The step that gives the app something to show: the official repo's extensions in their groups, those of the repos the person adds, and what each needs once installed. */
@Composable
internal fun SourcesScreen(page: FirstRunPage, modifier: Modifier = Modifier, viewModel: SourcesViewModel = koinViewModel(), settings: ExtensionsViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var setUp by rememberSaveable { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    val events = SourceEvents(viewModel::install, viewModel::setAddress) { setUp = it }
    val official = OfficialEvents(viewModel::installOfficial, viewModel::addOfficialRepo, viewModel::retry)
    Box(modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalPageScroll provides scroll) {
            Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = if (page.wide) Spacing.xxl - GroupInset else Spacing.lg - GroupInset).padding(top = Spacing.sm, bottom = Spacing.lg)) {
                Heading()
                OfficialSources(state, page.wide, events, official)
                OtherSources(state, page.wide, events, viewModel::retry)
                AddRepo(RepoEvents(viewModel::previewRepo, viewModel::hasRepo, viewModel::trustRepo))
            }
        }
        ListScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
    state.installed[setUp]?.let { ext ->
        SideEffect(ext.id) { settings.openExtension(ext.id) }
        val opened by settings.uiState.collectAsStateWithLifecycle()
        SetUpDialog(ext, opened.extension.takeIf { opened.openId == ext.id }, { key, value -> settings.setSetting(ext.id, key, value) }, { key, value -> settings.setSecret(ext.id, key, value) }) { setUp = null }
    }
}

/** The question of the domains and the hidden browser an install waits for (ADR 0004), one at a time; the app draws it over any page, since an install goes on when its step or the introduction is left. */
@Composable
internal fun SourceApprovals(viewModel: SourcesViewModel) {
    val approval by viewModel.approval.collectAsStateWithLifecycle()
    approval?.let { a -> key(a) { ApproveInstallDialog(a.asked, a.repoUrl, { viewModel.install(a.repoUrl, a.entry, a.asked) }, { viewModel.answered(a) }) } }
}

/** What a row does: installs an extension of a repo that is not the official one, stores a server's address, and opens the settings of an installed one. */
private class SourceEvents(val onInstall: (repoUrl: String, entry: IndexEntry) -> Unit, val onAddress: (id: String, key: String, address: String?) -> Unit, val onSetUp: (id: String) -> Unit)

/** What the official repo's list does: installs an extension of it, adds the repo back, and asks it again. */
private class OfficialEvents(val onInstall: (ExtensionOffer) -> Unit, val onAddRepo: suspend () -> Unit, val onRetry: () -> Unit)

/** What adding a repo asks for: what the address offers, whether the repo is there already, and trust in its key. */
private class RepoEvents(val preview: suspend (address: String) -> RepoPreview, val has: suspend (url: String) -> Boolean, val trust: suspend (RepoPreview) -> Unit)

@Composable
private fun Heading() = Column(Modifier.padding(horizontal = GroupInset), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    Text(stringResource(Res.string.onboarding_sources_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
    Text(stringResource(Res.string.onboarding_sources_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A group's name and what its sources have in common, side by side while both fit. */
@Composable
private fun GroupHeader(title: String, hint: String?) = FlowRow(
    Modifier.fillMaxWidth().padding(start = GroupInset, end = GroupInset, top = Spacing.lg, bottom = Spacing.xs),
    horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun OfficialSources(state: SourcesUiState, wide: Boolean, events: SourceEvents, repo: OfficialEvents) {
    val official = state.official
    val r = rememberActionRunner()
    val gate = LocalContentGate.current
    val offers = official.offers.orEmpty()
    val shown = remember(offers, gate) { if (adultSourcesShown(gate.max, gate.sfwMode)) offers else offers.filterNot { it.manifest.widestAudience() == Audience.ADULT } }
    when {
        !official.here -> SettingsGroup(Modifier.padding(top = Spacing.lg)) { OfficialRepoOffer(r.busy) { r.run { repo.onAddRepo() } } }
        official.error != null -> SettingsGroup(Modifier.padding(top = Spacing.lg)) { ErrorNote(official.error, stringResource(Res.string.ext_repo_unreachable), repo.onRetry, "sources-error") }
        official.offers == null -> LinearWavyProgressIndicator(Modifier.testTag("sources-loading").fillMaxWidth().padding(horizontal = GroupInset, vertical = Spacing.xl))
    }
    for (group in SourceGroup.entries) {
        val rows = remember(shown) { shown.filter { it.manifest.sourceGroup() == group } }
        if (rows.isEmpty()) continue
        GroupHeader(stringResource(group.title), stringResource(group.hint))
        SettingsGroup { rows.forEach { offer -> key(offer.entry.id) { OfficialRow(offer, state, wide, events) { repo.onInstall(offer) } } } }
    }
    if (official.unread > 0) SettingsGroup(Modifier.padding(top = Spacing.sm)) { SettingNote(stringResource(Res.string.onboarding_sources_unread), Modifier.testTag("sources-unread")) }
}

@Composable
private fun ColumnScope.OfficialRow(offer: ExtensionOffer, state: SourcesUiState, wide: Boolean, events: SourceEvents, onInstall: () -> Unit) {
    val id = offer.entry.id
    val m = state.installed[id]?.manifestOrNull() ?: offer.manifest
    val types = m.offeredTypes().map { browseTypeName(it) }.joinToString()
    SourceRow(SourceLines(offer.entry.name, types, m, remember(m) { m.iconBytes() }), id, state, wide, events, onInstall)
}

/** The extensions of the repos the person added, under each repo's host; what they reach is asked for when they are installed. */
@Composable
private fun OtherSources(state: SourcesUiState, wide: Boolean, events: SourceEvents, onRetry: () -> Unit) {
    val others = state.others
    val gate = LocalContentGate.current
    val shown = remember(others.offers, gate) { visibleOffers(others.offers, adultSourcesShown(gate.max, gate.sfwMode)) }
    shown.take(rowsByFrame(shown.size)).groupBy { it.repoUrl }.forEach { (url, rows) ->
        GroupHeader(host(url), null)
        SettingsGroup {
            rows.forEach { a ->
                key(url, a.entry.id) {
                    val m = state.installed[a.entry.id]?.manifestOrNull()
                    val lines = SourceLines(a.entry.name, stringResource(Res.string.ext_meta, a.entry.version, host(url)), m, remember(m) { m?.iconBytes() })
                    SourceRow(lines, a.entry.id, state, wide, events) { events.onInstall(url, a.entry) }
                }
            }
        }
    }
    if (others.loading) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = GroupInset, vertical = Spacing.md))
    others.error?.let { SettingsGroup(Modifier.padding(top = Spacing.sm)) { ErrorNote(it, stringResource(Res.string.ext_repo_unreachable), onRetry, "other-sources-error") } }
}

/** What a row says of an extension: its [name], [about] it, what it reaches when its [manifest] is known, and its [icon]. */
private class SourceLines(val name: String, val about: String, val manifest: Manifest?, val icon: ByteArray?)

@Composable
private fun ColumnScope.SourceRow(lines: SourceLines, id: String, state: SourcesUiState, wide: Boolean, events: SourceEvents, onInstall: () -> Unit) {
    val m = lines.manifest
    val installed = id in state.installed
    val install = state.installs[id].takeUnless { installed }
    val entered = state.entered[id] ?: Entered()
    val servers = installed && m?.sourceGroup() == SourceGroup.SERVERS
    val missing = servers && entered.address == null && !entered.secret
    SettingRow(
        lines.name,
        modifier = Modifier.testTag("source-$id"),
        leading = { ExtensionIcon(lines.name, lines.icon) },
        supporting = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                // why: never cut short, since pressing Install approves the domains it names (ADR 0004)
                val reaches = m?.let { reachesText(it, entered.address) }
                if (wide) {
                    Text(listOfNotNull(lines.about.ifEmpty { null }, reaches).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                } else {
                    if (lines.about.isNotEmpty()) Text(lines.about, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    if (reaches != null) Text(reaches, style = MaterialTheme.typography.bodySmall)
                }
                if (missing) Text(stringResource(Res.string.onboarding_sources_missing), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                if (install is Install.Failed) Text(stringResource(CoreRes.string.common_failed, errorSummary(install.text)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                if (install == Install.Running) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            }
        },
    ) {
        when {
            servers -> SetUpButton(missing, Modifier.testTag("source-set-up-$id")) { events.onSetUp(id) }

            installed -> InstalledMark(wide)

            else -> FilledTonalButton(onInstall, Modifier.testTag("source-install-$id"), enabled = install != Install.Running) {
                Text(
                    stringResource(
                        when (install) {
                            null -> Res.string.ext_install
                            Install.Running -> Res.string.onboarding_sources_installing
                            is Install.Failed -> CoreRes.string.error_try_again
                        },
                    ),
                )
            }
        }
    }
    val server = m?.serverSetting
    if (installed && server != null && m.sourceGroup() == SourceGroup.FEEDS) {
        val texts = LocalExtensionTexts.current
        ServerSettingField(server.title.orEmpty().let { texts.of(id, it) }, server.hint?.let { texts.of(id, it) }, entered.address, "source-address-$id") { events.onAddress(id, server.key, it) }
    }
}

/** The sites an extension may reach: every domain of its manifest, and the server the person names, by its [address] once entered. */
@Composable
private fun reachesText(m: Manifest, address: String?): String {
    val fixed = m.domains.joinToString()
    return when {
        !m.userDomains -> stringResource(Res.string.onboarding_sources_reaches, fixed)
        address != null -> stringResource(Res.string.onboarding_sources_reaches, (m.domains + host(address)).joinToString())
        m.domains.isEmpty() -> stringResource(Res.string.onboarding_sources_reaches_yours)
        else -> stringResource(Res.string.onboarding_sources_reaches_both, fixed)
    }
}

/** Opens an installed extension's settings: the button to press next while it is [missing] what it needs, a quieter one after. */
@Composable
private fun SetUpButton(missing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val label: @Composable () -> Unit = { Text(stringResource(Res.string.onboarding_sources_set_up)) }
    if (missing) Button(onClick, modifier) { label() } else FilledTonalButton(onClick, modifier) { label() }
}

@Composable
private fun InstalledMark(wide: Boolean) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    val label = stringResource(Res.string.onboarding_sources_installed)
    Icon(Icons.Default.Check, if (wide) null else label, tint = MaterialTheme.colorScheme.primary)
    if (wide) Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

/** The settings [ext] declares, as on its page in Settings, over the step. */
@Composable
private fun SetUpDialog(ext: InstalledExtension, page: ExtensionPageUi?, onSetting: (key: String, value: String?) -> Unit, onSecret: (key: String, value: String?) -> Unit, onDismiss: () -> Unit) {
    AdaptiveDialog(
        stringResource(Res.string.onboarding_sources_set_up_title, ext.name),
        onDismiss,
        confirmButton = { TextButton(onDismiss, Modifier.testTag("source-set-up-done")) { Text(stringResource(CoreRes.string.common_done)) } },
        tag = "source-set-up",
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (page != null) {
                DeclaredSettings(ext.id, ext.manifestOrNull()?.settings.orEmpty(), page, onSetting, onSecret)
            }
        }
    }
}

/** The button that adds a repo by its address, and the two dialogs behind it: the address, then the fingerprint to trust (ADR 0004). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AddRepo(events: RepoEvents) {
    var asking by rememberSaveable { mutableStateOf(false) }
    var firstUse by remember { mutableStateOf<RepoPreview?>(null) }
    val r = rememberActionRunner()
    TextButton({ asking = true }, Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.sm).testTag("sources-add-repo"), enabled = !r.busy, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
        Icon(Icons.Default.Add, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(Res.string.onboarding_sources_add_repo))
    }
    r.error?.let { SettingsGroup { ErrorNote(it, stringResource(CoreRes.string.common_failed, errorSummary(it)), r.retry, "sources-repo-error") } }
    if (asking) {
        AddRepoDialog(events, { asking = false }) {
            asking = false
            firstUse = it
        }
    }
    firstUse?.let { p -> TrustRepoDialog(p, { r.run { events.trust(p) } }, { firstUse = null }) }
}

/** Asks for a repo's address and reads the repo there; a repo with a key not seen before goes to [onFirstUse]. */
@Composable
private fun AddRepoDialog(events: RepoEvents, onDismiss: () -> Unit, onFirstUse: (RepoPreview) -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    var refused by remember { mutableStateOf<StringResource?>(null) }
    val r = rememberActionRunner()
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("add-repo"),
        title = { Text(stringResource(Res.string.ext_add_repo)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                Text(stringResource(Res.string.onboarding_sources_add_repo_hint))
                val problem = refused?.let { stringResource(it) } ?: r.error?.let { stringResource(CoreRes.string.common_failed, errorSummary(it)) }
                OutlinedTextField(
                    address,
                    {
                        address = it
                        refused = null
                        r.error = null
                    },
                    Modifier.fillMaxWidth().focusRequester(focus).testTag("add-repo-address"),
                    label = { Text(stringResource(Res.string.ext_repo_url_label)) },
                    supportingText = problem?.let { { Text(it) } },
                    isError = problem != null,
                    singleLine = true,
                )
                if (r.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            }
            // why: the dialog composes its content after the effects outside it have run, so the field has a node only here
            SideEffect(focus) { focus.requestFocus() }
        },
        confirmButton = {
            ConfirmButton(
                stringResource(Res.string.ext_add_repo),
                Icons.Default.Add,
                {
                    r.run {
                        val preview = events.preview(address)
                        when (preview.key) {
                            is KeyCheck.FirstUse -> onFirstUse(preview)

                            KeyCheck.Mismatch -> refused = Res.string.ext_key_mismatch

                            KeyCheck.Trusted -> if (events.has(preview.url)) {
                                refused = Res.string.ext_already_added
                            } else {
                                events.trust(preview)
                                onDismiss()
                            }
                        }
                    }
                },
                Modifier.testTag("add-repo-confirm"),
                enabled = address.isNotBlank() && !r.busy,
            )
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}
