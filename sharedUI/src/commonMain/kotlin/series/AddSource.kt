package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalVoiceTyping
import io.gitlab.marcosfariasdev.tyba.sharedui.core.QueryField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchHint
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoicePanel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dialogFits
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberQueryState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSpokenField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.searchTrailing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHiddenSourced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_add_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_add_from
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_add_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_add_no_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_add_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_add_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_add_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_add_type_only
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_sources_all
import org.jetbrains.compose.resources.stringResource

/** The work a source is looked for: its [title], what it is ([type]) and the sources it [has]. */
internal class SoughtWork(val title: String, val type: ContentType, val has: Set<WorkKey>)

/** [this] result as a source of a work. */
internal fun SourcedItem.asWorkSource(): WorkSourceInfo = WorkSourceInfo(WorkKey(source, item.id), item.title, item.url, item.thumbnail, item.type)

/** The results that can be a source of [work]: series of its type, those it has already left out. */
internal fun SearchState.sourcesFor(work: SoughtWork): List<SourcedItem> = results.orEmpty()
    .filter { it.item.kind == ItemKind.SERIES && it.item.type == work.type && WorkKey(it.source, it.item.id) !in work.has }
    .distinctBy { WorkKey(it.source, it.item.id) }

/**
 * Looks for [work] in the [installed] sources with [search], starting from its title, and gives the result that is the same one to [onPick]: a dialog in a wide
 * window, a page of its own in a narrow one, where one can ask only the sources that say they have the work's type.
 */
@Composable
internal fun AddSourceDialog(work: SoughtWork, search: SearchSession, installed: InstalledSources, onPick: (SourcedItem) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf(search.state.value.searched.ifEmpty { work.title }) }
    var typed by rememberSaveable { mutableStateOf(false) }
    val wide = dialogFits()
    val searchable = installed.browseSources?.filter { Capability.SEARCH in it.capabilities }
    val asked = searchable.orEmpty().filter { wide || !typed || work.type in it.types }
    val keys = asked.map { it.key }
    SideEffect(search, keys) { search.setScope(keys) }
    // why: the same work most often has the same title elsewhere; a page drawn again after a resize keeps the search it had
    SideEffect(search) { if (search.state.value.searched.isEmpty()) search.submit(query, remember = false) }
    val state by search.state.collectAsStateWithLifecycle()
    val close = {
        search.clear()
        onDismiss()
    }
    val field: @Composable (Modifier, Color) -> Unit = { modifier, color -> SourceSearchField(query, { query = it }, { search.submit(query) }, modifier, color) }
    val results: @Composable ColumnScope.(PaddingValues) -> Unit = { inset ->
        LoadingBar(state.loading)
        SourceResults(work, state, searchable?.isEmpty() == true || (searchable != null && asked.isEmpty()), installed, inset, onPick)
    }
    if (wide) {
        AdaptiveDialog(close, wide = true, tag = "add-source") { padding ->
            Column(padding) {
                Text(stringResource(Res.string.work_add_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(Res.string.work_add_help), Modifier.padding(top = Spacing.sm, bottom = Spacing.lg), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                field(Modifier, MaterialTheme.colorScheme.surfaceContainerHighest)
                results(PaddingValues(top = Spacing.lg))
            }
        }
    } else {
        Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize().testTag("add-source"), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.safeDrawingPadding()) {
                    Row(Modifier.padding(start = Spacing.xs, end = Spacing.lg, top = Spacing.sm), Arrangement.spacedBy(Spacing.xs), Alignment.CenterVertically) {
                        IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.nav_back), close)
                        field(Modifier.weight(1f), MaterialTheme.colorScheme.surfaceContainerHigh)
                    }
                    ScopeChips(work.type, typed) { typed = it }
                    results(PaddingValues(Spacing.lg))
                }
            }
        }
    }
}

/** The field that searches the sources for a work, as Material's search bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourceSearchField(query: String, onQuery: (String) -> Unit, onSearch: () -> Unit, modifier: Modifier, color: Color) {
    val focus = LocalFocusManager.current
    val text = rememberQueryState({ query }, onQuery)
    val voice = rememberSpokenField(text)
    Column(modifier) {
        Surface(Modifier.fillMaxWidth(), SearchBarDefaults.inputFieldShape, color) {
            QueryField(
                state = text,
                onSearch = {
                    focus.clearFocus()
                    onSearch()
                },
                expanded = false,
                onExpandedChange = {},
                modifier = Modifier.fillMaxWidth().testTag("add-source-search"),
                placeholder = { SearchHint(stringResource(Res.string.work_add_search)) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                trailingIcon = searchTrailing(voice, LocalVoiceTyping.current != null, query, { onQuery("") }),
            )
        }
        VoicePanel(voice, Modifier.padding(top = Spacing.sm))
    }
}

/** Every source, or only those that say they have [type]. */
@Composable
private fun ScopeChips(type: ContentType, typed: Boolean, onTyped: (Boolean) -> Unit) = Row(
    Modifier.padding(horizontal = Spacing.lg).padding(top = Spacing.sm).selectableGroup(),
    Arrangement.spacedBy(Spacing.sm),
) {
    listOf(false to stringResource(CoreRes.string.work_sources_all), true to stringResource(Res.string.work_add_type_only, stringResource(typeLabel(type)))).forEach { (only, label) ->
        FilterChip(
            typed == only,
            { onTyped(only) },
            { Text(label) },
            Modifier.testTag(if (only) "add-source-typed" else "add-source-all").semantics { role = Role.RadioButton },
            leadingIcon = if (typed == only) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
        )
    }
}

@Composable
private fun SourceResults(work: SoughtWork, state: SearchState, noSources: Boolean, installed: InstalledSources, inset: PaddingValues, onPick: (SourcedItem) -> Unit) {
    val texts = LocalExtensionTexts.current
    val found = state.sourcesFor(work).withoutHiddenSourced()
    val names = installed.browseSources.orEmpty().associate { it.key to texts.of(it.extensionId, it.name) }
    val failed = state.failed.keys.map { names[it] ?: it }
    LazyColumn(Modifier.testTag("add-source-results"), contentPadding = inset, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        items(found, key = { "${it.source}\n${it.item.id}" }) { result ->
            ResultRow(result, names[result.key] ?: sourceLabel(result.source, installed.installed.orEmpty()), first = result === found.first()) { onPick(result) }
        }
        val note = when {
            noSources -> Res.string.work_add_no_sources
            found.isEmpty() && !state.loading && state.searched.isNotEmpty() && state.error == null -> Res.string.work_add_none
            else -> null
        }
        if (note != null) item(key = "none") { Text(stringResource(note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        val error = state.error
        when {
            error != null -> item(key = "failed") { Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            failed.isNotEmpty() -> item(key = "failed") { Text(stringResource(Res.string.work_add_failed, failed.joinToString(", ")), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** One result: its cover, its title over the source it is on ([from]) and its creator, and Add, filled on the [first] as the likeliest. */
@Composable
private fun ResultRow(result: SourcedItem, from: String, first: Boolean, onAdd: () -> Unit) {
    val item = result.item
    val play = item.toPlayItem(result.source, result.sourceId)
    val blurred = rememberVisibility(play) != ContentVisibility.SHOW
    val title = if (blurred) item.title.masked() else item.title
    Surface(Modifier.fillMaxWidth().testTag("add-source-result"), MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.heightIn(min = 96.dp).padding(horizontal = Spacing.md, vertical = Spacing.sm), Arrangement.spacedBy(Spacing.md), Alignment.CenterVertically) {
            Thumbnail(listOfNotNull(item.thumbnail), item.type, Modifier.width(COVER), shape = MaterialTheme.shapes.small, aspect = cardShape(item.type, ItemKind.SERIES).aspect, itemSource = result.source, decorative = true, blurred = blurred, typeBadge = false)
            Column(Modifier.weight(1f), Arrangement.spacedBy(Spacing.xs)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(from, item.creator?.name?.takeUnless { blurred }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val label = stringResource(Res.string.work_add_from, title, from)
            val named = Modifier.testTag("add-source-add").semantics { contentDescription = label }
            if (first) Button(onAdd, named) { Text(stringResource(Res.string.work_add)) } else FilledTonalButton(onAdd, named) { Text(stringResource(Res.string.work_add)) }
        }
    }
}

private val COVER = 54.dp
