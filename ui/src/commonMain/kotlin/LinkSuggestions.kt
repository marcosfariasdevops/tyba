package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.ItemKey
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.core.library.MatchIndex
import io.gitlab.marcosfariasdev.tyba.core.library.dismissLinkSuggestion
import io.gitlab.marcosfariasdev.tyba.core.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.core.library.key
import io.gitlab.marcosfariasdev.tyba.core.library.asMember
import io.gitlab.marcosfariasdev.tyba.core.library.newMediaLink
import io.gitlab.marcosfariasdev.tyba.core.library.matchIndex
import io.gitlab.marcosfariasdev.tyba.core.library.setSourceOrder
import io.gitlab.marcosfariasdev.tyba.core.library.sourceOrder
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Every matched copy (ADR 0040), for the "also on" icons and Play on of a list. */
@Composable
internal fun rememberMatchIndex(library: Library): MatchIndex = remember(library) { library.matchIndex() }.collectAsState(MatchIndex.EMPTY).value

/** What a list shows for [item]'s other copies: its source badge with theirs beside it, and a Play on action per copy. */
internal class CopyExtras(val source: SourceBadge, val actions: List<ItemAction>)

@Composable
internal fun copyExtras(item: FeedItem, index: MatchIndex, installed: List<InstalledExtension>, icons: Map<String, ByteArray>): CopyExtras {
    val player = LocalPlayerUi.current
    val others = index.otherCopies(ItemKey(item.source, item.itemId))
    val also = others.map { SourceBadge(sourceLabel(it.source, installed), icons[it.source]) }
    val actions = others.mapIndexed { i, copy ->
        ItemAction(stringResource(Res.string.match_play_on, also[i].name), Icons.Default.PlayArrow) { player.open(copy.toPlayItem()) }
    }
    return CopyExtras(SourceBadge(sourceLabel(item.source, installed), icons[item.source], also), actions)
}

/** The Subscriptions entry that opens the suggested links while there are any. */
@Composable
internal fun SuggestedLinksEntry(count: Int, onClick: () -> Unit) {
    Row(
        Modifier.testTag("suggested-links").fillMaxWidth().padding(vertical = Spacing.xs).clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Link, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(start = Spacing.md)) {
            Text(stringResource(Res.string.match_suggested_entry, count), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(Res.string.match_suggested_entry_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The pairs [suggestions] holds, each with its matching videos as evidence, to link or dismiss (ADR 0040). */
@Composable
internal fun SuggestedLinksDialog(library: Library, suggestions: List<LinkSuggestion>, onDismiss: () -> Unit) {
    val extensions by remember { library.installedExtensions() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.match_suggested_title), Modifier.semantics { heading() }) },
        text = {
            Column {
                Text(stringResource(Res.string.match_suggested_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                error?.let { Text(stringResource(Res.string.media_link_failed, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error) }
                if (suggestions.isEmpty()) Text(stringResource(Res.string.match_suggested_none), Modifier.padding(top = Spacing.md))
                else LazyColumn(Modifier.padding(top = Spacing.sm).heightIn(max = 420.dp)) {
                    items(suggestions, key = { it.key }) { s ->
                        SuggestionRow(library, s, extensions,
                            onLink = {
                                scope.launch {
                                    try {
                                        library.newMediaLink(s.a.asMember(), s.b.asMember())
                                    } catch (e: IllegalArgumentException) {
                                        error = e.errorText()
                                    }
                                }
                            },
                            onDismiss = { scope.launch { library.dismissLinkSuggestion(s) } },
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_done)) } },
    )
}

@Composable
private fun SuggestionRow(library: Library, s: LinkSuggestion, extensions: List<InstalledExtension>, onLink: () -> Unit, onDismiss: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = Spacing.sm)) {
        listOf(s.a, s.b).forEach { sub ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SourceIcons(library, listOf(sub.source))
                Text(sub.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(sourceLabel(sub.source, extensions), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        TextButton({ open = !open }) {
            Text(stringResource(Res.string.match_suggested_matches, s.matches.size) + " · " +
                stringResource(if (open) Res.string.match_suggested_hide else Res.string.match_suggested_show))
        }
        if (open) s.matches.forEach { (a, _) ->
            Text(
                listOfNotNull(a.title, a.publishedAtMillis?.let { relativeTime(it) }).joinToString(" · "),
                Modifier.padding(start = Spacing.md, bottom = Spacing.xs),
                style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
            TextButton(onDismiss) { Text(stringResource(Res.string.match_dismiss)) }
            FilledTonalButton(onLink) { Text(stringResource(Res.string.match_link)) }
        }
    }
}

/** Settings › Extensions › Source order: the order copies of one video are picked in, dragged by each row's grip; Move up and Move down are the same change without dragging. */
@Composable
internal fun SourceOrderSection(library: Library, shown: SettingsSection?) {
    val order by remember(library) { library.sourceOrder() }.collectAsState(null)
    val installed by remember(library) { library.installedExtensions() }.collectAsState(emptyList())
    val icons = rememberExtensionIcons(library)
    val scope = rememberCoroutineScope()
    val sources = order ?: return
    Section(SettingsSection.SOURCE_ORDER, shown) {
        SettingNote(stringResource(Res.string.source_order_hint))
        ReorderableItems(sources, onCommit = { scope.launch { library.setSourceOrder(it) } }) { s, reorder ->
            val name = sourceLabel(s, installed)
            val up = stringResource(Res.string.source_order_up, name)
            val down = stringResource(Res.string.source_order_down, name)
            SettingRow(
                name, leading = { ExtensionIcon(name, icons[s]) },
                modifier = Modifier.testTag("source-order-$s").semantics {
                    // why: dragging is not possible with a screen reader or a keyboard, so the same move is an action of the row
                    customActions = listOfNotNull(
                        if (reorder.index > 0) CustomAccessibilityAction(up) { reorder.move(-1); true } else null,
                        if (reorder.index < reorder.last) CustomAccessibilityAction(down) { reorder.move(1); true } else null,
                    )
                },
            ) { DragGrip(reorder) }
        }
    }
}

/** The creator page's choice of where its copies play: the source order, or one of its members' sources. */
@Composable
internal fun preferenceLabel(preferred: String?, installed: List<InstalledExtension>): String =
    if (preferred == null) stringResource(Res.string.match_plays_from_order) else stringResource(Res.string.match_plays_from, sourceLabel(preferred, installed))

@Composable
internal fun PreferenceChoices(sources: List<String>, preferred: String?, installed: List<InstalledExtension>, onPick: (String?) -> Unit) {
    androidx.compose.material3.DropdownMenuItem(
        { Text(stringResource(Res.string.match_follow_order)) }, { onPick(null) },
        trailingIcon = if (preferred == null) ({ Icon(Icons.Default.Check, null) }) else null,
    )
    sources.forEach { s ->
        androidx.compose.material3.DropdownMenuItem(
            { Text(stringResource(Res.string.match_prefer, sourceLabel(s, installed))) }, { onPick(s) },
            trailingIcon = if (preferred == s) ({ Icon(Icons.Default.Check, null) }) else null,
        )
    }
}
