package io.gitlab.marcosfariasdev.tyba.sharedui.mihon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.CategoryTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignApp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NotImportedReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SourceMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SourcePick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.trackTags
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_and_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_categories
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_fetch
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_fetch_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_fetch_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_follow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_follow_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_import_action
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_kotatsu_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_match_domain
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_match_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_match_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_match_picked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_new_tag
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_new_tag_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_no_repos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_not_imported
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_reason_no_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_reason_not_recognised
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_repo_added_already
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_repo_checking
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_repo_fingerprint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_repo_key_changed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_repo_not_tyba
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_repos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_repos_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_result_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_result_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_result_wait
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_skip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_summary
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_target_tag
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_works
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.trackStatusLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val NOT_IMPORTED_SHOWN = 50

/**
 * docs/backup.md: what a backup of Mihon, Aniyomi or Kotatsu becomes, before anything is written, a destination of its own over the dialog: a dialog on a wide window and a
 * sheet on a compact one, with Import in its top bar.
 * [onDone] gets the result and how many of the backup's repositories were added.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MihonImportScreen(
    preview: MihonPreview,
    onDismiss: () -> Unit,
    onDone: (MihonImportResult, reposAdded: Int) -> Unit,
    viewModel: MihonImportViewModel = koinViewModel(),
) {
    DisposableEffect(preview) {
        viewModel.start(preview)
        onDispose {}
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // why: read here, not only inside the dialog's content, so a draft that arrives from the loading thread recomposes the whole dialog
    val loaded = state.draft
    val body: @Composable () -> Unit = {
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onDismiss, enabled = !state.importing) { Icon(Icons.Default.Close, stringResource(CoreRes.string.common_close)) }
                Text(stringResource(Res.string.mihon_title, preview.app.label), Modifier.weight(1f).padding(horizontal = Spacing.sm), style = MaterialTheme.typography.titleLarge)
                Button(
                    { viewModel.import(onDone) },
                    Modifier.testTag("mihon-import"),
                    enabled = !state.importing && loaded != null && preview.works > 0,
                ) {
                    Icon(Icons.Default.FileDownload, null)
                    Spacer(Modifier.width(Spacing.sm))
                    Text(stringResource(Res.string.mihon_import_action))
                }
            }
            if (state.importing) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { Text(stringResource(CoreRes.string.common_failed, it), Modifier.padding(horizontal = Spacing.lg), color = MaterialTheme.colorScheme.error) }
            HorizontalDivider()
            loaded?.let { MihonBody(it, state.fetching, !state.importing, viewModel::fetchHosts, viewModel::toggleRepo, Modifier.weight(1f, fill = false)) }
        }
    }
    // why: the mapping has its own top bar and a long scrolling body, so it takes the custom-content dialog
    AdaptiveDialog({ if (!state.importing) onDismiss() }, fullSheet = true, tag = "mihon-import-dialog") { body() }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MihonBody(
    draft: MihonImportDraft,
    fetching: Boolean,
    enabled: Boolean,
    onFetch: () -> Unit,
    onToggleRepo: (MihonRepo, Boolean) -> Unit,
    modifier: Modifier,
) {
    val preview = draft.preview
    var newTagFor by remember { mutableStateOf<Long?>(null) }
    val notImported = draft.notImported
    LazyColumn(modifier.fillMaxWidth().testTag("mihon-list")) {
        item("summary") {
            Text(
                stringResource(Res.string.mihon_summary, preview.works, preview.categories.size, preview.sources.size),
                Modifier.padding(Spacing.lg),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item("sources-title") { SectionHeader(stringResource(Res.string.mihon_sources)) }
        item("fetch") {
            if (draft.hosts != null) {
                draft.hosts?.failed?.takeIf { it.isNotEmpty() }?.let { failed ->
                    Text(
                        stringResource(Res.string.mihon_fetch_failed, failed.joinToString()),
                        Modifier.padding(horizontal = Spacing.lg),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else if (preview.repos.isEmpty()) {
                Text(stringResource(if (preview.app == ForeignApp.KOTATSU) Res.string.mihon_kotatsu_note else Res.string.mihon_no_repos), Modifier.padding(horizontal = Spacing.lg), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                OutlinedCard(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) {
                    Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text(stringResource(Res.string.mihon_fetch_body))
                        preview.repos.forEach { Text(it.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        if (fetching) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                        Button(
                            onFetch,
                            Modifier.testTag("mihon-fetch"),
                            enabled = enabled && !fetching,
                        ) { Text(stringResource(Res.string.mihon_fetch)) }
                    }
                }
            }
        }
        items(preview.sources.size, key = { "source-${preview.sources[it].id}" }) { i ->
            val s = preview.sources[i]
            val pick = draft.picks[s.id]
            ListItem(
                { Text(s.name) },
                Modifier.testTag("mihon-source-${s.id}").semantics(mergeDescendants = true) {},
                supportingContent = {
                    Text(pluralStringResource(Res.plurals.mihon_works, s.titles.size, s.titles.size) + " · " + matchLabel(pick), color = if (pick == null) MaterialTheme.colorScheme.error else Color.Unspecified)
                },
                trailingContent = {
                    val label = pick?.let { p -> draft.extensions.firstOrNull { it.id == p.extensionId }?.name ?: p.extensionId } ?: stringResource(Res.string.mihon_skip)
                    Menu("mihon-source-${s.id}-menu", label, enabled) { close ->
                        draft.extensions.forEach { e ->
                            DropdownMenuItem({ Text(e.name) }, {
                                close()
                                draft.pick(s.id, e.id)
                            }, Modifier.testTag("mihon-source-${s.id}-ext-${e.id}"))
                        }
                        DropdownMenuItem({ Text(stringResource(Res.string.mihon_skip)) }, {
                            close()
                            draft.pick(s.id, null)
                        }, Modifier.testTag("mihon-source-${s.id}-skip"))
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
        item("categories-title") { SectionHeader(stringResource(Res.string.mihon_categories)) }
        items(preview.categories.size, key = { "category-${preview.categories[it].order}" }) { i ->
            val c = preview.categories[i]
            val target = draft.categories[c.order] ?: CategoryTarget.Skip
            ListItem(
                { Text(c.name) },
                Modifier.testTag("mihon-category-${c.order}").semantics(mergeDescendants = true) {},
                supportingContent = { Text(pluralStringResource(Res.plurals.mihon_works, c.works, c.works)) },
                trailingContent = {
                    Menu("mihon-category-${c.order}-menu", targetLabel(target, c.type), enabled) { close ->
                        DropdownMenuItem({ Text(stringResource(Res.string.mihon_new_tag)) }, {
                            close()
                            newTagFor = c.order
                        }, Modifier.testTag("mihon-category-${c.order}-new"))
                        draft.tags.forEach { t ->
                            DropdownMenuItem({ Text(stringResource(Res.string.mihon_target_tag, t)) }, {
                                close()
                                draft.categories[c.order] = CategoryTarget.Tag(t)
                            })
                        }
                        TrackStatus.entries.forEach { st ->
                            DropdownMenuItem({ Text(trackStatusLabel(st, c.type)) }, {
                                close()
                                draft.categories[c.order] = CategoryTarget.Status(st)
                            }, Modifier.testTag("mihon-category-${c.order}-status-${st.name}"))
                        }
                        DropdownMenuItem({ Text(stringResource(Res.string.mihon_skip)) }, {
                            close()
                            draft.categories[c.order] = CategoryTarget.Skip
                        }, Modifier.testTag("mihon-category-${c.order}-skip"))
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
        item("follow") {
            HorizontalDivider(Modifier.padding(top = Spacing.sm))
            Box(Modifier.testTag("mihon-follow")) {
                SwitchRow(stringResource(Res.string.mihon_follow), stringResource(Res.string.mihon_follow_hint), draft.follow, enabled) { draft.follow = it }
            }
        }
        reposSection(draft, enabled, onToggleRepo)
        if (notImported.isNotEmpty()) {
            item("not-imported-title") { SectionHeader(stringResource(Res.string.mihon_not_imported, notImported.size)) }
            items(notImported.take(NOT_IMPORTED_SHOWN).size, key = { "not-imported-$it" }) { i ->
                val (source, title) = notImported[i]
                Text("$title · ${source.name}", Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs).testTag("mihon-not-imported"), style = MaterialTheme.typography.bodyMedium)
            }
            if (notImported.size > NOT_IMPORTED_SHOWN) {
                item("not-imported-more") {
                    Text(
                        stringResource(Res.string.mihon_and_more, notImported.size - NOT_IMPORTED_SHOWN),
                        Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item("end") { Spacer(Modifier.padding(bottom = Spacing.xl)) }
    }
    newTagFor?.let { order ->
        NewTagDialog(preview.categories.first { it.order == order }.name, { newTagFor = null }) { draft.categories[order] = CategoryTarget.Tag(it) }
    }
}

private fun LazyListScope.reposSection(draft: MihonImportDraft, enabled: Boolean, onToggleRepo: (MihonRepo, Boolean) -> Unit) {
    val repos = draft.preview.repos
    if (repos.isEmpty()) return
    item("repos-title") {
        SectionHeader(stringResource(Res.string.mihon_repos))
        Text(stringResource(Res.string.mihon_repos_hint), Modifier.padding(horizontal = Spacing.lg), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    items(repos.size, key = { "repo-$it" }) { i ->
        val repo = repos[i]
        val check = draft.repos[repo.url]
        val ticked = check is RepoCheck.Checking || check is RepoCheck.Ready
        ListItem(
            { Text(repo.name.ifBlank { repo.url }) },
            Modifier.testTag("mihon-repo-$i").toggleable(ticked, enabled, Role.Checkbox) { on -> onToggleRepo(repo, on) },
            supportingContent = {
                val text = when (check) {
                    null -> repo.url

                    RepoCheck.Checking -> stringResource(Res.string.mihon_repo_checking)

                    is RepoCheck.Ready -> when (val k = check.preview.key) {
                        is KeyCheck.FirstUse -> stringResource(Res.string.mihon_repo_fingerprint, k.fingerprint)
                        else -> stringResource(Res.string.mihon_repo_added_already)
                    }

                    is RepoCheck.Refused -> stringResource(check.reason)
                }
                Text(text, color = if (check is RepoCheck.Refused) MaterialTheme.colorScheme.error else Color.Unspecified)
            },
            leadingContent = { Checkbox(ticked, null, enabled = enabled) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

@Composable
private fun matchLabel(pick: SourcePick?): String = stringResource(
    when (pick?.match) {
        SourceMatch.DOMAIN -> Res.string.mihon_match_domain
        SourceMatch.NAME -> Res.string.mihon_match_name
        SourceMatch.PICKED -> Res.string.mihon_match_picked
        null -> Res.string.mihon_match_none
    },
)

@Composable
private fun targetLabel(target: CategoryTarget, type: ContentType?): String = when (target) {
    is CategoryTarget.Tag -> stringResource(Res.string.mihon_target_tag, target.name)
    is CategoryTarget.Status -> trackStatusLabel(target.status, type)
    CategoryTarget.Skip -> stringResource(Res.string.mihon_skip)
}

/** A text button showing [label] with a drop-down arrow, opening a menu of [items]. */
@Composable
private fun Menu(tag: String, label: String, enabled: Boolean, items: @Composable (close: () -> Unit) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }, Modifier.testTag(tag), enabled = enabled) {
        Text(label, maxLines = 1)
        Icon(Icons.Default.ArrowDropDown, null)
    }
    DropdownMenu(open, { open = false }) { items { open = false } }
}

@Composable
private fun NewTagDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.mihon_new_tag_title)) },
        text = { VoiceTextField(name, { name = it }, Modifier.fillMaxWidth(), fieldModifier = Modifier.testTag("mihon-new-tag"), singleLine = true) },
        confirmButton = {
            TextButton({
                onDismiss()
                onConfirm(name.trim())
            }, enabled = name.isNotBlank()) { Text(stringResource(CoreRes.string.common_save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

/** The works the import left out, with why. */
@Composable
internal fun MihonNotImportedDialog(result: MihonImportResult, onDismiss: () -> Unit, onOpenToLink: (() -> Unit)? = null) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.mihon_result_title)) },
        text = {
            LazyColumn(Modifier.testTag("mihon-result-list")) {
                item("wait") { Text(stringResource(Res.string.mihon_result_wait), Modifier.padding(bottom = Spacing.sm)) }
                items(result.notImported.size) { i ->
                    val n = result.notImported[i]
                    ListItem(
                        { Text(n.title) },
                        supportingContent = {
                            Text(
                                n.source + " · " + stringResource(
                                    if (n.reason == NotImportedReason.NO_SOURCE) Res.string.mihon_reason_no_source else Res.string.mihon_reason_not_recognised,
                                ),
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        },
        confirmButton = {
            if (onOpenToLink == null) {
                TextButton(onDismiss) { Text(stringResource(Res.string.mihon_close)) }
            } else {
                TextButton(onOpenToLink, Modifier.testTag("mihon-open-to-link")) { Text(stringResource(Res.string.mihon_result_open)) }
            }
        },
        dismissButton = onOpenToLink?.let { { TextButton(onDismiss) { Text(stringResource(Res.string.mihon_close)) } } },
    )
}
