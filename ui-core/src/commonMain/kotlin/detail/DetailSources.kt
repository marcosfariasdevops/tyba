package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DragGrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ReorderableItems
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowReorder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveKeys
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_actions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_preferred
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_sources
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * One source of the page's work: its [name], a [line] on what it lists, in the error colour when that [failed], its picture ([mark]), and what its menu does, with
 * [remove], which takes it from the work, last.
 */
@Immutable
class DetailSource(
    val key: Any,
    val name: String,
    val line: String?,
    val failed: Boolean = false,
    val actions: List<DetailAction> = emptyList(),
    val remove: DetailAction? = null,
    val mark: @Composable () -> Unit,
)

/**
 * The sources of a work that has several (ADR 0030), the preferred one first. A page in one column opens them with [onOpen] ([SourcesSheet]); [onOrder] gets their
 * keys in a new order, and [add] looks for one more.
 */
@Immutable
class DetailSources(val all: List<DetailSource>, val onOpen: () -> Unit, val onOrder: (List<Any>) -> Unit, val add: DetailAction? = null)

/** "2 sources". */
@Composable
fun DetailSources.label(): String = pluralStringResource(CoreRes.plurals.work_source_count, all.size, all.size)

/** The way to the sources of a page in one column, under what identifies the work. */
@Composable
internal fun DetailSourcesChip(sources: DetailSources, modifier: Modifier = Modifier) = AssistChip(
    sources.onOpen,
    { Text(sources.label()) },
    modifier.testTag("detail-sources-chip"),
    leadingIcon = { Icon(Icons.Default.Link, null, Modifier.size(AssistChipDefaults.IconSize)) },
)

/** The sources of [model]'s work under their heading, for a pane; nothing for a work of one source or on a page the content gate blurs. */
@Composable
fun DetailSourcesSection(model: DetailModel, modifier: Modifier = Modifier) {
    val sources = model.sources ?: return
    if (model.identity.visibility() != ContentVisibility.SHOW) return
    Column(modifier.fillMaxWidth().testTag("detail-sources"), Arrangement.spacedBy(Spacing.xs)) {
        SectionHeader(stringResource(CoreRes.string.work_sources), inset = 0.dp)
        sources.all.forEachIndexed { i, source -> SourceRow(source, preferred = i == 0) }
        sources.add?.let { add -> TextButton(add.onClick, Modifier.fillMaxWidth(), add.enabled) { ButtonContent(add.icon, add.label) } }
    }
}

/** The same sources as a sheet, or a dialog in a wide window, where each is dragged to its place; [help] says what the order does. */
@Composable
fun SourcesSheet(sources: DetailSources, help: String, onDismiss: () -> Unit) = AdaptiveDialog(onDismiss, fullSheet = true, tag = "sources-sheet") { padding ->
    Column(Modifier.verticalScroll(rememberScrollState()).then(padding), Arrangement.spacedBy(Spacing.sm)) {
        Text(stringResource(CoreRes.string.work_sources), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(help, Modifier.padding(bottom = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val byKey = sources.all.associateBy { it.key }
        ReorderableItems(sources.all.map { it.key }, sources.onOrder) { key, reorder -> byKey[key]?.let { SourceRow(it, preferred = reorder.index == 0, reorder) } }
        sources.add?.let { add ->
            FilledTonalButton(
                {
                    onDismiss()
                    add.onClick()
                },
                Modifier.fillMaxWidth().padding(top = Spacing.sm).heightIn(min = 48.dp),
                add.enabled,
            ) { ButtonContent(add.icon, add.label) }
        }
    }
}

@Composable
private fun SourceRow(source: DetailSource, preferred: Boolean, reorder: RowReorder? = null) {
    val scheme = MaterialTheme.colorScheme
    val moves = reorder?.run { moveActions(index > 0, index < last, move) }.orEmpty()
    val order = reorder?.run { Modifier.moveKeys(index > 0, index < last, move) } ?: Modifier
    Surface(
        order.fillMaxWidth().testTag("source-${source.key}").semantics { if (moves.isNotEmpty()) customActions = moves },
        MaterialTheme.shapes.large,
        color = if (reorder?.dragging == true) scheme.surfaceContainerHighest else scheme.surfaceContainer,
    ) {
        Row(Modifier.heightIn(min = 64.dp).padding(start = if (reorder == null) Spacing.md else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            reorder?.let { DragGrip(it) }
            source.mark()
            Column(Modifier.weight(1f).padding(start = Spacing.md, top = Spacing.sm, bottom = Spacing.sm)) {
                Text(if (preferred) stringResource(CoreRes.string.work_source_preferred, source.name) else source.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                source.line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (source.failed) scheme.error else scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            SourceMenu(source)
        }
    }
}

@Composable
private fun SourceMenu(source: DetailSource) = Box {
    var open by remember { mutableStateOf(false) }
    IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.work_source_actions, source.name), { open = true }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    DropdownMenu(open, { open = false }, Modifier.testTag("source-menu")) {
        val error = MaterialTheme.colorScheme.error
        (source.actions + listOfNotNull(source.remove)).forEach { action ->
            DropdownMenuItem(
                { Text(action.label) },
                {
                    open = false
                    action.onClick()
                },
                leadingIcon = { Icon(action.icon, null) },
                enabled = action.enabled,
                colors = if (action === source.remove) MenuDefaults.itemColors(textColor = error, leadingIconColor = error) else MenuDefaults.itemColors(),
            )
        }
    }
}
