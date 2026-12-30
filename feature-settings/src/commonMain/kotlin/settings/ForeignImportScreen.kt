package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_action
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_and_more
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_card
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_card_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_channels
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_dismiss
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_entries
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_find_extensions
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_groups
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_imported
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_items
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_kind_progress
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_kinds
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_left
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_merged
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_not_imported
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_note
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_open_to_link
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_playlists
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_queued
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_reason_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_reason_kept_here
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_reason_no_source
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_reason_not_recognised
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_report_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_see_report
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_sources
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_sources_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_started
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_to_link
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_to_link_found
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_to_link_waiting
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_unreadable
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_waiting
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_watched
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_works
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.KindCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NeededSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SkipReason
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_section_subscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_series
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.to_link_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val ROWS_SHOWN = 50

private val ForeignKind.title: StringResource get() = when (this) {
    ForeignKind.SUBSCRIPTIONS -> CoreRes.string.data_section_subscriptions
    ForeignKind.PLAYLISTS -> CoreRes.string.playlists_title
    ForeignKind.HISTORY -> CoreRes.string.history_title
    ForeignKind.PROGRESS -> SettingsRes.string.import_kind_progress
    ForeignKind.QUEUE -> CoreRes.string.queue_title
    ForeignKind.SERIES -> CoreRes.string.feed_kind_series
    ForeignKind.COMICS -> CoreRes.string.feed_kind_comics
}

private val ForeignKind.icon: ImageVector get() = when (this) {
    ForeignKind.SUBSCRIPTIONS -> Icons.Outlined.Subscriptions
    ForeignKind.PLAYLISTS -> Icons.AutoMirrored.Filled.PlaylistPlay
    ForeignKind.HISTORY -> Icons.Outlined.History
    ForeignKind.PROGRESS -> Icons.Outlined.PlayCircle
    ForeignKind.QUEUE -> Icons.AutoMirrored.Filled.QueueMusic
    ForeignKind.SERIES -> Icons.Outlined.Tv
    ForeignKind.COMICS -> Icons.Outlined.AutoAwesomeMosaic
}

private val SkipReason.words: StringResource get() = when (this) {
    SkipReason.NO_SOURCE -> SettingsRes.string.import_reason_no_source
    SkipReason.NOT_RECOGNISED -> SettingsRes.string.import_reason_not_recognised
    SkipReason.FAILED -> SettingsRes.string.import_reason_failed
    SkipReason.KEPT_HERE -> SettingsRes.string.import_reason_kept_here
}

/**
 * The import of the file of another app that [imports] opened (docs/backup.md), at the place of the page where what it leaves goes: a dialog (a sheet on
 * a compact window) with what the file holds, the import and its report; on the page a bar while a closed one runs, and a card for what still waits
 * for a source. [onFindExtensions] leads to the extensions to install and [onOpenToLink] to the works that wait in Library, null where the page has no way there.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ForeignImportScreen(
    imports: FileImports,
    modifier: Modifier = Modifier,
    onFindExtensions: (() -> Unit)? = null,
    onOpenToLink: (() -> Unit)? = null,
    viewModel: ForeignImportViewModel = koinViewModel(),
) {
    val opened = imports.foreign
    DisposableEffect(opened) {
        if (opened != null) {
            viewModel.start(opened)
            imports.foreign = null
        }
        onDispose {}
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val preview = state.preview ?: return
    val run = { viewModel.import(imports::foreignDone) }
    val works by viewModel.waitingWorks.collectAsStateWithLifecycle()

    fun leaving(go: (() -> Unit)?): (() -> Unit)? = go?.let {
        {
            viewModel.close()
            it()
        }
    }
    val ways = ReportWays(run, leaving(onFindExtensions), leaving(onOpenToLink))
    if (state.open) {
        // why: the same dialog as the Mihon import's: its own top bar over a long scrolling body
        AdaptiveDialog(viewModel::close, fullSheet = true, tag = "foreign-import-dialog") {
            ImportBar(state, preview, viewModel::close, run, viewModel::cancel)
            if (state.importing) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            HorizontalDivider()
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = Spacing.lg).testTag("foreign-import-list")) {
                state.error?.let { Note(stringResource(CoreRes.string.common_failed, it), error = true) }
                val report = state.report
                if (report == null) PreviewBody(state, preview, viewModel::toggle) else ReportBody(state, report, works, ways)
            }
        }
    } else if (state.importing) {
        LinearWavyProgressIndicator(modifier.fillMaxWidth().testTag("foreign-import-running"))
    } else if (state.canRetry) {
        WaitingCard(state, preview, viewModel::show, viewModel::forget, modifier)
    }
}

/** Close and the one action of the moment (Import, Cancel while it runs, Done under the report), over what the dialog is about. */
@Composable
private fun ImportBar(state: ForeignImportUiState, preview: ForeignPreview, onClose: () -> Unit, onImport: () -> Unit, onCancel: () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.sm),
) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        IconButton(onClose) { Icon(Icons.Default.Close, stringResource(CoreRes.string.common_close)) }
        when {
            state.importing -> TextButton(onCancel, Modifier.testTag("foreign-import-cancel")) { Text(stringResource(CoreRes.string.common_cancel)) }
            state.report != null -> Button(onClose, Modifier.testTag("foreign-import-done")) { Text(stringResource(CoreRes.string.common_done)) }
            else -> Button(onImport, Modifier.testTag("foreign-import-go"), enabled = state.picked.isNotEmpty()) { Text(stringResource(SettingsRes.string.import_action)) }
        }
    }
    // why: a line of its own, since large text on a small phone leaves no room for a word between the two buttons
    Text(
        stringResource(if (state.report == null) SettingsRes.string.import_title else SettingsRes.string.import_report_title, preview.app.label),
        Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        style = MaterialTheme.typography.titleLarge,
    )
}

/** What the file holds, a checkbox a kind, and the sites that need an extension first. */
@Composable
private fun PreviewBody(state: ForeignImportUiState, preview: ForeignPreview, onToggle: (ForeignKind, Boolean) -> Unit) {
    Note(stringResource(SettingsRes.string.import_note))
    SectionHeader(stringResource(SettingsRes.string.import_kinds))
    Tiles {
        preview.counts.forEach { (kind, count) ->
            val on = kind in state.picked
            Tile(
                stringResource(kind.title),
                Modifier.toggleable(on, !state.importing, Role.Checkbox) { onToggle(kind, it) }.testTag("foreign-kind-${kind.name}"),
                holds(kind, count, preview),
                leading = { Checkbox(on, null, enabled = !state.importing) },
            )
        }
    }
    if (state.needs.isNotEmpty()) {
        SectionHeader(stringResource(SettingsRes.string.import_sources))
        Note(stringResource(SettingsRes.string.import_sources_hint))
        Sites(state.needs)
    }
    Unreadable(preview.unreadable)
}

/** Where a report leads: another try, the extensions to install and Library › To link; the last two are null where the page has no way there. */
private class ReportWays(val retry: () -> Unit, val findExtensions: (() -> Unit)?, val openToLink: (() -> Unit)?)

/** What the import did for each kind, what still waits with the ways to bring it in, and what stayed out and why. */
@Composable
private fun ReportBody(state: ForeignImportUiState, report: ForeignReport, works: ToLinkCount, ways: ReportWays) {
    Tiles {
        report.counts.forEach { (kind, count) ->
            Tile(stringResource(kind.title), below = became(kind, count, report), leading = { Icon(kind.icon, null, tint = MaterialTheme.colorScheme.primary) })
        }
    }
    if (state.canRetry) {
        if (state.waiting > 0) {
            SectionHeader(stringResource(SettingsRes.string.import_sources))
            Note(pluralStringResource(SettingsRes.plurals.import_waiting, state.waiting, state.waiting))
            Sites(state.needs)
        }
        if (state.failed > 0) Note(pluralStringResource(SettingsRes.plurals.import_failed, state.failed, state.failed), Modifier.padding(top = Spacing.md))
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
            if (ways.findExtensions != null && state.waiting > 0) {
                OutlinedButton(ways.findExtensions, Modifier.testTag("foreign-import-find")) { Text(stringResource(SettingsRes.string.import_find_extensions)) }
            }
            FilledTonalButton(ways.retry, Modifier.testTag("foreign-import-retry"), enabled = !state.importing) { Text(stringResource(CoreRes.string.error_try_again)) }
        }
    }
    if (report.toLink > 0 && works.total > 0) ToLink(works, ways)
    if (report.skipped.isNotEmpty()) {
        SectionHeader(stringResource(SettingsRes.string.import_not_imported, report.skipped.size))
        Tiles {
            report.skipped.take(ROWS_SHOWN).forEach { s ->
                Tile(s.title.ifBlank { s.url }, below = stringResource(s.kind.title) + " · " + stringResource(s.reason.words))
            }
        }
        More(report.skipped.size)
    }
    Unreadable(report.unreadable)
}

/** The works that wait for a source, with the ways to give them one. */
@Composable
private fun ToLink(works: ToLinkCount, ways: ReportWays) {
    SectionHeader(stringResource(CoreRes.string.to_link_title))
    val found = pluralStringResource(SettingsRes.plurals.import_to_link_found, works.found, works.found).takeIf { works.found > 0 }
    Note(listOfNotNull(pluralStringResource(SettingsRes.plurals.import_to_link_waiting, works.total, works.total), found).joinToString(" "))
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
        if (ways.findExtensions != null) OutlinedButton(ways.findExtensions, Modifier.testTag("to-link-find")) { Text(stringResource(SettingsRes.string.import_find_extensions)) }
        if (ways.openToLink != null) FilledTonalButton(ways.openToLink, Modifier.testTag("to-link-open")) { Text(stringResource(SettingsRes.string.import_open_to_link)) }
    }
}

/** On the page, once the report is closed: how much of the file still waits, with the way back to its report. */
@Composable
private fun WaitingCard(state: ForeignImportUiState, preview: ForeignPreview, onShow: () -> Unit, onDismiss: () -> Unit, modifier: Modifier) = Card(
    modifier.fillMaxWidth().testTag("foreign-import-waiting"),
    colors = CardDefaults.cardColors(MaterialTheme.colorScheme.secondaryContainer),
) {
    Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Icon(Icons.Default.Extension, null)
            Column(Modifier.weight(1f)) {
                val left = state.waiting + state.failed
                Text(pluralStringResource(SettingsRes.plurals.import_card, left, left, preview.app.label), style = MaterialTheme.typography.titleMedium)
                if (state.waiting > 0) Text(stringResource(SettingsRes.string.import_card_hint), style = MaterialTheme.typography.bodyMedium)
            }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
            TextButton(onDismiss) { Text(stringResource(SettingsRes.string.import_dismiss), color = MaterialTheme.colorScheme.onSecondaryContainer) }
            Button(onShow, Modifier.testTag("foreign-import-report")) { Text(stringResource(SettingsRes.string.import_see_report)) }
        }
    }
}

@Composable
private fun Sites(needs: List<NeededSource>) {
    Tiles {
        needs.take(ROWS_SHOWN).forEach { site ->
            Tile(site.host, below = pluralStringResource(SettingsRes.plurals.import_entries, site.entries, site.entries), leading = { Icon(Icons.Default.Extension, null) })
        }
    }
    More(needs.size)
}

/** Says that a list cut at [ROWS_SHOWN] goes on. */
@Composable
private fun More(size: Int) {
    if (size > ROWS_SHOWN) Note(stringResource(SettingsRes.string.import_and_more, size - ROWS_SHOWN), Modifier.padding(top = Spacing.sm))
}

@Composable
private fun Unreadable(rows: Int) {
    if (rows > 0) Note(pluralStringResource(SettingsRes.plurals.import_unreadable, rows, rows), Modifier.padding(top = Spacing.md))
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier, error: Boolean = false) = Text(
    text,
    modifier.fillMaxWidth().padding(horizontal = Spacing.lg).padding(bottom = Spacing.sm),
    color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.bodyMedium,
)

/** Material's segmented list: the group's outer corners large, a small gap between its tiles. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Tiles(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.lg).clip(MaterialTheme.shapes.largeIncreased),
    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    content = content,
)

// why: SettingsGroup's tiles have the colour of a page, which a dialog's own surface hides
@Composable
private fun Tile(title: String, modifier: Modifier = Modifier, below: String? = null, leading: (@Composable () -> Unit)? = null) = ListItem(
    { Text(title) },
    Modifier.clip(MaterialTheme.shapes.extraSmall).then(modifier),
    supportingContent = below?.let { { Text(it) } },
    leadingContent = leading,
    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
)

/** How many entries of [kind] the file has, with the groups or the playlists they are in. */
@Composable
private fun holds(kind: ForeignKind, count: Int, preview: ForeignPreview): String {
    val entries = when (kind) {
        ForeignKind.SUBSCRIPTIONS -> SettingsRes.plurals.import_channels
        ForeignKind.PLAYLISTS -> SettingsRes.plurals.import_items
        ForeignKind.HISTORY -> SettingsRes.plurals.import_watched
        ForeignKind.PROGRESS -> SettingsRes.plurals.import_started
        ForeignKind.QUEUE -> SettingsRes.plurals.import_queued
        ForeignKind.SERIES, ForeignKind.COMICS -> SettingsRes.plurals.import_works
    }
    return listOfNotNull(pluralStringResource(entries, count, count), parents(kind, preview.groups, preview.playlists)).joinToString(" · ")
}

/** What became of the entries of [kind]; a count of none is left out unless all are. */
@Composable
private fun became(kind: ForeignKind, count: KindCount, report: ForeignReport): String = listOfNotNull(
    pluralStringResource(SettingsRes.plurals.import_imported, count.imported, count.imported).takeIf { count.imported > 0 || count.merged + count.skipped + count.toLink == 0 },
    pluralStringResource(SettingsRes.plurals.import_merged, count.merged, count.merged).takeIf { count.merged > 0 },
    pluralStringResource(SettingsRes.plurals.import_left, count.skipped, count.skipped).takeIf { count.skipped > 0 },
    pluralStringResource(SettingsRes.plurals.import_to_link, count.toLink, count.toLink).takeIf { count.toLink > 0 },
    parents(kind, report.groups, report.playlists),
).joinToString(" · ")

@Composable
private fun parents(kind: ForeignKind, groups: Int, playlists: Int): String? = when {
    kind == ForeignKind.SUBSCRIPTIONS && groups > 0 -> pluralStringResource(SettingsRes.plurals.import_groups, groups, groups)
    kind == ForeignKind.PLAYLISTS && playlists > 0 -> pluralStringResource(SettingsRes.plurals.import_playlists, playlists, playlists)
    else -> null
}
