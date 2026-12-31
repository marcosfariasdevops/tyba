package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.LinkTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.linkTargetOf
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHiddenSourced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_see_all_n
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_all_types
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_choose
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_confirm_as
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_confirm_finished
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_confirm_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_confirm_started
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_find_extensions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_link
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_marks_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_marks_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_no_result
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_no_result_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_card_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_card_episodes
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SourceSearchField
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.formatDate
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.trackStatusLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How wide a cover is on a wide page; a narrow one always shows [NARROW_COVERS] in a row. */
private val WideCover = 128.dp

private const val NARROW_COVERS = 3

/**
 * The search for a source of [row] by hand (docs/library.md): its own title to start from, and the results of each source under its name. The series tapped is
 * given to [onPick] with its source's key and whether SFW mode blurs it.
 */
@Composable
internal fun ToLinkSearchPage(
    row: ToLinkRow,
    state: ToLinkUiState,
    wide: Boolean,
    search: SearchSession,
    onBack: () -> Unit,
    onFindExtensions: () -> Unit,
    onPick: (target: LinkTarget, from: String, blurred: Boolean) -> Unit,
) {
    // why: the field shows its text, so the title of a blurred work is left for the user to type
    var query by rememberSaveable(row.id) { mutableStateOf(if (row.blurred) "" else row.work.title) }
    var typed by rememberSaveable(row.id) { mutableStateOf(true) }
    val keys = state.installed.browseSources?.filter { Capability.SEARCH in it.capabilities }?.map { it.key }
    SideEffect(search, keys) { search.setScope(keys.orEmpty()) }
    // why: a page drawn again after a resize keeps the search it had
    SideEffect(search, row.id) { if (query.isNotBlank() && search.state.value.searched.isEmpty()) search.submit(query, remember = false) }
    val results by search.state.collectAsStateWithLifecycle()
    BackHandler(onBack = onBack)
    val margin = LocalGridMargin.current
    Column(Modifier.fillMaxSize().testTag("to-link-choose")) {
        AppBar(stringResource(Res.string.to_link_choose), onBack)
        Column(Modifier.padding(horizontal = margin), Arrangement.spacedBy(Spacing.md)) {
            Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer) { ImportedWork(row, wide, Modifier.padding(Spacing.md)) }
            SourceSearchField(query, { query = it }, { search.submit(query) }, Modifier, MaterialTheme.colorScheme.surfaceContainerHigh)
            TypeChips(row.work.type, typed) { typed = it }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LoadingBar(results.loading)
            val found = results.series(row.work.type.takeIf { typed }).withoutHiddenSourced()
            val over = !results.loading && (results.searched.isNotEmpty() || keys?.isEmpty() == true)
            if (found.isEmpty() && over && results.failed.isEmpty() && results.error == null) {
                EmptyState(
                    Icons.Default.Search,
                    stringResource(Res.string.to_link_no_result_body),
                    Modifier.testTag("to-link-no-result"),
                    actionLabel = stringResource(Res.string.to_link_find_extensions),
                    onAction = onFindExtensions,
                    actionIcon = Icons.Default.Extension,
                    title = stringResource(Res.string.to_link_no_result),
                )
            } else {
                Results(found, results, state.names, if (wide) null else NARROW_COVERS, margin, onPick)
            }
        }
    }
}

/** The series found, those of [type] alone when it is given, once each. */
private fun SearchState.series(type: ContentType?): List<SourcedItem> = results.orEmpty()
    .filter { it.item.kind == ItemKind.SERIES && (type == null || it.item.type == type) }
    .distinctBy { it.key to it.item.id }

@Composable
private fun TypeChips(type: ContentType, typed: Boolean, onTyped: (Boolean) -> Unit) = Row(Modifier.selectableGroup(), Arrangement.spacedBy(Spacing.sm)) {
    listOf(true to stringOf(type), false to stringResource(Res.string.to_link_all_types)).forEach { (only, label) ->
        FilterChip(
            typed == only,
            { onTyped(only) },
            { Text(label) },
            Modifier.testTag(if (only) "to-link-typed" else "to-link-all-types").semantics { role = Role.RadioButton },
            leadingIcon = if (typed == only) ({ Icon(Icons.Default.Check, null) }) else null,
        )
    }
}

/** What each source has under its name, one row of covers until the user asks for all of them. [columns]: how many stand in a row, null for as many as fit. */
@Composable
private fun Results(found: List<SourcedItem>, state: SearchState, names: Map<String, String>, columns: Int?, margin: Dp, onPick: (LinkTarget, String, Boolean) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val room = maxWidth - margin * 2
    val fit = columns ?: ((room + Spacing.lg) / (WideCover + Spacing.lg)).toInt().coerceAtLeast(1)
    val cover = if (columns == null) WideCover else (room - Spacing.lg * (fit - 1)) / fit
    var whole by rememberSaveable(state.searched) { mutableStateOf(emptyList<String>()) }
    val groups = found.groupBy { it.key }
    val list = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().testTag("to-link-results"), list, PaddingValues(horizontal = margin, vertical = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        state.groups.filter { it in groups }.forEach { key ->
            val items = groups.getValue(key)
            val open = key in whole
            item("name $key") { GroupHeader(names[key] ?: key, items.size.takeIf { !open && it > fit }) { whole = whole + key } }
            covers(key, (if (open) items else items.take(fit)).chunked(fit), cover) { result, blurred ->
                onPick(linkTargetOf(result.source, result.item), key, blurred)
            }
        }
        val failed = state.failed.keys.map { names[it] ?: it }
        if (failed.isNotEmpty()) item("failed") { Text(stringResource(Res.string.to_link_failed, failed.joinToString()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        state.error?.let { item("error") { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) } }
    }
    ListScrollbar(list, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
}

/** A source's [name], with See all where more than a row of its [count] results is left out. */
@Composable
private fun GroupHeader(name: String, count: Int?, onSeeAll: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Text(name, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (count != null) TextButton(onSeeAll, Modifier.testTag("to-link-see-all")) { Text(stringResource(Res.string.browse_see_all_n, count)) }
}

private fun LazyListScope.covers(key: String, rows: List<List<SourcedItem>>, width: Dp, onPick: (SourcedItem, Boolean) -> Unit) = itemsIndexed(rows, key = { i, _ -> "covers $key $i" }) { _, row ->
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) { row.forEach { ResultCard(it, Modifier.width(width), onPick) } }
}

@Composable
private fun ResultCard(result: SourcedItem, modifier: Modifier, onPick: (SourcedItem, Boolean) -> Unit) {
    val item = result.item
    val blurred = rememberVisibility(item.toPlayItem(result.source, result.sourceId)) != ContentVisibility.SHOW
    Column(modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { onPick(result, blurred) }.padding(bottom = Spacing.sm).testTag("to-link-result")) {
        Thumbnail(item.thumbnail, item.type, Modifier.fillMaxWidth().sfwBlur(blurred), aspect = 2f / 3f, blurred = blurred, itemSource = result.source)
        Text(if (blurred) item.title.masked() else item.title, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val by = item.creator?.name?.takeUnless { blurred }
        Text(listOfNotNull(stringOf(item.type), by).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Asks whether the work of [row] is the series of [pick], from the source called [from], and says what the link does. */
@Composable
internal fun LinkDialog(row: ToLinkRow, pick: LinkPick, from: String, onDismiss: () -> Unit, onLink: () -> Unit) {
    val target = pick.target
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("to-link-confirm"),
        title = { Text(stringResource(Res.string.to_link_confirm)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                    Thumbnail(target.poster, target.type, Modifier.width(64.dp).sfwBlur(pick.blurred), shape = MaterialTheme.shapes.small, aspect = 2f / 3f, blurred = pick.blurred, itemSource = target.source)
                    Column(Modifier.weight(1f)) {
                        Text(if (pick.blurred) target.title.masked() else target.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        val entries = target.entries?.let { pluralStringResource(if (target.type.readable) Res.plurals.tracking_card_chapters else Res.plurals.tracking_card_episodes, it, it) }
                        Text(listOfNotNull(stringOf(target.type), pick.year?.toString(), entries).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                        Text(from, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Text(outcome(row, pick), Modifier.testTag("to-link-outcome"), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onLink, Modifier.testTag("to-link-confirm-yes")) { Text(stringResource(Res.string.to_link_link)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

/** What the link does: how the work goes to Library, or that it stays there as it is, and the entries it marks. */
@Composable
private fun outcome(row: ToLinkRow, pick: LinkPick): String {
    if (pick.saved) return stringResource(Res.string.to_link_confirm_saved)
    val work = row.work
    val status = listOfNotNull(
        trackStatusLabel(work.status, null),
        work.score?.let { starred(it, row.scale) },
        work.startedOn?.let { stringResource(Res.string.to_link_confirm_started, formatDate(it)) },
        work.finishedOn?.let { stringResource(Res.string.to_link_confirm_finished, formatDate(it)) },
    ).joinToString()
    // why: chapters read say nothing of the episodes of a series, so a link to the other kind marks none
    val marks = work.progress.takeIf { it > 0 && work.type.readable == pick.target.type.readable }
        ?.let { pluralStringResource(if (work.type.readable) Res.plurals.to_link_marks_read else Res.plurals.to_link_marks_watched, it, it) }
    return listOfNotNull(stringResource(Res.string.to_link_confirm_as, status), marks).joinToString(" ")
}
