package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.BasicAlertDialog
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.previewRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.trustRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CategoryTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MihonImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MihonPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NotImportedReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcePick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.fetchMihonSourceHosts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.importExtensions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.importMihon
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.matchMihonSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackedWorks
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_and_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_categories
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_fetch
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_fetch_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_fetch_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_follow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_follow_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_import_action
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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_result_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_skip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_summary
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_target_tag
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_works
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val NOT_IMPORTED_SHOWN = 50

/**
 * ADR 0087: what a Mihon backup becomes, before anything is written. A dialog on a wide window and a sheet on a compact one, with Import in its top bar.
 * [onDone] gets the result and how many of the backup's repositories were added.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MihonImportDialog(library: Library, preview: MihonPreview, onDismiss: () -> Unit, onDone: (MihonImportResult, reposAdded: Int) -> Unit) {
    val importing = rememberActionRunner(describe = { getString(Res.string.common_failed, it.errorText()) })
    val draft by produceState<MihonImportDraft?>(null, preview) {
        val extensions = library.importExtensions()
        val tags = trackTags(library.trackedWorks().first())
        val m = library.matchMihonSources(preview, null)
        value = MihonImportDraft(preview, extensions, tags).also { it.matched(m, null) }
    }
    // why: read here, not only inside the dialog's content, so a draft that arrives from the loading thread recomposes the whole dialog
    val loaded = draft
    val body: @Composable () -> Unit = {
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onDismiss, enabled = !importing.busy) { Icon(Icons.Default.Close, stringResource(Res.string.common_close)) }
                Text(stringResource(Res.string.mihon_title), Modifier.weight(1f).padding(horizontal = Spacing.sm), style = MaterialTheme.typography.titleLarge)
                Button(
                    {
                        val d = loaded ?: return@Button
                        importing.runIfIdle {
                            val result = library.importMihon(preview, d.mapping())
                            var added = 0
                            for (check in d.repos.values) {
                                val p = (check as? RepoCheck.Ready)?.preview ?: continue
                                if (p.key is KeyCheck.FirstUse) {
                                    library.trustRepo(p)
                                    added++
                                }
                            }
                            onDone(result, added)
                        }
                    },
                    Modifier.testTag("mihon-import"),
                    enabled = !importing.busy && (loaded?.importable ?: 0) > 0,
                ) {
                    Icon(Icons.Default.FileDownload, null)
                    Spacer(Modifier.width(Spacing.sm))
                    Text(stringResource(Res.string.mihon_import_action))
                }
            }
            if (importing.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            importing.error?.let { Text(it, Modifier.padding(horizontal = Spacing.lg), color = MaterialTheme.colorScheme.error) }
            HorizontalDivider()
            loaded?.let { MihonBody(library, it, !importing.busy, Modifier.weight(1f, fill = false)) }
        }
    }
    if (LocalShell.current.window.atLeastMedium) {
        // why: AlertDialog fixes its title and text slots; the mapping has its own top bar and a long scrolling body, so it takes Material's custom-content dialog
        BasicAlertDialog({ if (!importing.busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.width(640.dp).heightIn(max = 820.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) { body() }
        }
    } else {
        ModalBottomSheet({ if (!importing.busy) onDismiss() }, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) { body() }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MihonBody(library: Library, draft: MihonImportDraft, enabled: Boolean, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val preview = draft.preview
    var fetching by remember { mutableStateOf(false) }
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
                Text(stringResource(Res.string.mihon_no_repos), Modifier.padding(horizontal = Spacing.lg), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                OutlinedCard(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) {
                    Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text(stringResource(Res.string.mihon_fetch_body))
                        preview.repos.forEach { Text(it.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        if (fetching) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                        Button(
                            {
                                fetching = true
                                scope.launch {
                                    try {
                                        val hosts = library.fetchMihonSourceHosts(preview.repos)
                                        draft.matched(library.matchMihonSources(preview, hosts), hosts)
                                    } finally {
                                        fetching = false
                                    }
                                }
                            },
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
                    Menu("mihon-category-${c.order}-menu", targetLabel(target), enabled) { close ->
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
                            DropdownMenuItem({ Text(trackStatusLabel(st, ContentType.COMIC)) }, {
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
        reposSection(library, draft, enabled)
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

private fun LazyListScope.reposSection(library: Library, draft: MihonImportDraft, enabled: Boolean) {
    val repos = draft.preview.repos
    if (repos.isEmpty()) return
    item("repos-title") {
        SectionHeader(stringResource(Res.string.mihon_repos))
        Text(stringResource(Res.string.mihon_repos_hint), Modifier.padding(horizontal = Spacing.lg), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    items(repos.size, key = { "repo-$it" }) { i ->
        val repo = repos[i]
        val scope = rememberCoroutineScope()
        val check = draft.repos[repo.url]
        val ticked = check is RepoCheck.Checking || check is RepoCheck.Ready
        ListItem(
            { Text(repo.name.ifBlank { repo.url }) },
            Modifier.testTag("mihon-repo-$i").toggleable(ticked, enabled, Role.Checkbox) { on ->
                if (!on) {
                    draft.repos.remove(repo.url)
                } else {
                    draft.repos[repo.url] = RepoCheck.Checking
                    scope.launch {
                        val next = try {
                            val p = library.previewRepo(repo.url)
                            if (p.key == KeyCheck.Mismatch) RepoCheck.Refused(getString(Res.string.mihon_repo_key_changed)) else RepoCheck.Ready(p)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (ignored: Exception) {
                            // why: a repo that is not Tyba's has no index of ours, or one that does not parse; the reason is the same to the user
                            RepoCheck.Refused(getString(Res.string.mihon_repo_not_tyba))
                        }
                        if (draft.repos[repo.url] == RepoCheck.Checking) draft.repos[repo.url] = next
                    }
                }
            },
            supportingContent = {
                val text = when (check) {
                    null -> repo.url

                    RepoCheck.Checking -> stringResource(Res.string.mihon_repo_checking)

                    is RepoCheck.Ready -> when (val k = check.preview.key) {
                        is KeyCheck.FirstUse -> stringResource(Res.string.mihon_repo_fingerprint, k.fingerprint)
                        else -> stringResource(Res.string.mihon_repo_added_already)
                    }

                    is RepoCheck.Refused -> check.reason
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
private fun targetLabel(target: CategoryTarget): String = when (target) {
    is CategoryTarget.Tag -> stringResource(Res.string.mihon_target_tag, target.name)
    is CategoryTarget.Status -> trackStatusLabel(target.status, ContentType.COMIC)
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
        text = { OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().testTag("mihon-new-tag"), singleLine = true) },
        confirmButton = {
            TextButton({
                onDismiss()
                onConfirm(name.trim())
            }, enabled = name.isNotBlank()) { Text(stringResource(Res.string.common_save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

/** The works the import left out, with why. */
@Composable
internal fun MihonNotImportedDialog(result: MihonImportResult, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.mihon_result_title)) },
        text = {
            LazyColumn(Modifier.testTag("mihon-result-list")) {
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
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.mihon_close)) } },
    )
}
