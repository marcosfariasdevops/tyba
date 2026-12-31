package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_dismiss
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_follow_order
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_link
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_play_on
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_plays_from
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_plays_from_order
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_prefer
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_shared_chapter
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_shared_episode
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_shared_issue
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_shared_track
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_similar_titles
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_suggested_body
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_suggested_entry
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_suggested_entry_hint
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_suggested_hide
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_suggested_matches
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_suggested_none
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_suggested_show
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_suggested_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.source_order_down
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.source_order_up
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MatchIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SuggestionEvidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DragGrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LeftOutNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MemberIcons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ReorderableItems
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceBadge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.visibility
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_order_hint
import org.jetbrains.compose.resources.stringResource

/** What a list shows for an item's other copies: its source badge with theirs beside it, a Play on action per copy, and the copies themselves. */
class CopyExtras(val source: SourceBadge, val actions: List<ItemAction>, val copies: List<FeedItem> = emptyList())

/** What a list shows for item [itemId] of [source]'s other copies in [index]; a copy's Play on hands it to [onPlay]. */
@Composable
fun copyExtras(source: String, itemId: String, index: MatchIndex, installed: List<InstalledExtension>, icons: Map<String, ByteArray>, onPlay: (PlayItem) -> Unit): CopyExtras {
    val others = remember(index, source, itemId) { index.otherCopies(ItemKey(source, itemId)) }
    val names = others.map { sourceLabel(it.source, installed) }
    val playOn = names.map { stringResource(SubscriptionsRes.string.match_play_on, it) }
    val own = sourceLabel(source, installed)
    // why: a card calls this on every recomposition; the same inputs must give the same objects so the card can skip
    return remember(onPlay, others, names, playOn, own, icons, source) {
        val also = others.mapIndexed { i, copy -> SourceBadge(names[i], icons[copy.source]) }
        val actions = others.mapIndexed { i, copy -> ItemAction(playOn[i], Icons.Default.PlayArrow) { onPlay(copy.toPlayItem()) } }
        CopyExtras(SourceBadge(own, icons[source], also), actions, others)
    }
}

/** The Subscriptions entry that opens the suggested links while there are any. */
@Composable
fun SuggestedLinksEntry(count: Int, onClick: () -> Unit) {
    Row(
        Modifier.testTag("suggested-links").fillMaxWidth().padding(vertical = Spacing.xs).clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Link, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(start = Spacing.md)) {
            Text(stringResource(SubscriptionsRes.string.match_suggested_entry, count), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(SubscriptionsRes.string.match_suggested_entry_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The pairs [suggestions] holds, each with its evidence (the same videos, or similar titles), to link through the picker ([AddToMediaLinkScreen])
 * or dismiss with [onDismissSuggestion] (`MediaLinkRepository.dismissLinkSuggestion`), ADR 0006 and docs/library.md. [sources] names the
 * sources and draws their icons.
 */
@Composable
fun SuggestedLinksDialog(suggestions: List<LinkSuggestion>, sources: InstalledSources, onDismissSuggestion: (LinkSuggestion) -> Unit, onDismiss: () -> Unit) = SuggestedLinks(suggestions, sources, onDismissSuggestion, onDismiss) { a, b, done -> AddToMediaLinkScreen(a, b, onLinked = onDismiss, onDismiss = done) }

@Composable
private fun SuggestedLinks(
    suggestions: List<LinkSuggestion>,
    sources: InstalledSources,
    onDismissSuggestion: (LinkSuggestion) -> Unit,
    onDismiss: () -> Unit,
    picker: @Composable (NewMember, NewMember, done: () -> Unit) -> Unit,
) {
    val extensions = sources.installed.orEmpty()
    val gate = LocalContentGate.current
    val shown = remember(suggestions, gate) { suggestions.filter { gate.visibility(it) != ContentVisibility.HIDE } }
    var accepting by remember { mutableStateOf<LinkSuggestion?>(null) }
    AdaptiveDialog(
        stringResource(SubscriptionsRes.string.match_suggested_title),
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_done)) } },
        tag = "suggested-links-dialog",
        header = { Text(stringResource(SubscriptionsRes.string.match_suggested_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
    ) {
        if (suggestions.isEmpty()) {
            Text(stringResource(SubscriptionsRes.string.match_suggested_none), Modifier.padding(top = Spacing.md))
        } else {
            LazyColumn(Modifier.padding(top = Spacing.sm)) {
                items(shown, key = { it.key }) { s ->
                    SuggestionRow(s, sources, extensions, onLink = { accepting = s }, onDismiss = { onDismissSuggestion(s) })
                    HorizontalDivider()
                }
                if (shown.size < suggestions.size) item(key = "left-out") { LeftOutNote(suggestions.size - shown.size, Modifier.padding(vertical = Spacing.sm)) }
            }
        }
    }
    accepting?.let { s ->
        val (a, b) = s.members()
        picker(a, b) { accepting = null }
    }
}

/** The pair as members to link, each with its content type when the evidence knows it. */
fun LinkSuggestion.members(): Pair<NewMember, NewMember> {
    val titles = evidence as? SuggestionEvidence.SimilarTitles
    return a.asMember(titles?.typeA) to b.asMember(titles?.typeB)
}

/** What makes [s] likely, in words: "Similar titles", "Similar titles · 12 shared chapters"; null for a channel pair, which lists its videos. */
@Composable
fun evidenceText(s: LinkSuggestion): String? {
    val e = s.evidence as? SuggestionEvidence.SimilarTitles ?: return null
    val shared = e.sharedNumbers ?: return stringResource(SubscriptionsRes.string.match_similar_titles)
    val res = when (Terms.of(e.typeA ?: e.typeB ?: ContentType.VIDEO).entry) {
        EntryTerm.EPISODE -> SubscriptionsRes.string.match_shared_episode
        EntryTerm.CHAPTER -> SubscriptionsRes.string.match_shared_chapter
        EntryTerm.ISSUE -> SubscriptionsRes.string.match_shared_issue
        EntryTerm.TRACK -> SubscriptionsRes.string.match_shared_track
    }
    return stringResource(res, shared)
}

@Composable
private fun SuggestionRow(s: LinkSuggestion, sources: InstalledSources, extensions: List<InstalledExtension>, onLink: () -> Unit, onDismiss: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val (ma, mb) = s.members()
    val gate = LocalContentGate.current
    val masked = gate.visibility(s) != ContentVisibility.SHOW
    Column(Modifier.testTag("suggestion").fillMaxWidth().padding(vertical = Spacing.sm)) {
        listOf(s.a to ma, s.b to mb).forEach { (sub, m) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                MemberIcons(listOf(m.key to m.type), sources)
                Text(if (masked) sub.name.masked() else sub.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(sourceLabel(sub.source, extensions), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        val evidence = evidenceText(s)
        if (evidence != null) {
            Text(evidence, Modifier.padding(vertical = Spacing.sm), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            TextButton({ open = !open }) {
                Text(
                    stringResource(SubscriptionsRes.string.match_suggested_matches, s.matches.size) + " · " +
                        stringResource(if (open) SubscriptionsRes.string.match_suggested_hide else SubscriptionsRes.string.match_suggested_show),
                )
            }
        }
        if (open) {
            s.matches.forEach { (a, _) ->
                val title = if (masked || gate.visibility(a) != ContentVisibility.SHOW) a.title.masked() else a.title
                Text(
                    listOfNotNull(title, a.publishedAtMillis?.let { relativeTime(it) }).joinToString(" · "),
                    Modifier.padding(start = Spacing.md, bottom = Spacing.xs),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
            TextButton(onDismiss) { Text(stringResource(SubscriptionsRes.string.match_dismiss)) }
            FilledTonalButton(onLink) { Text(stringResource(SubscriptionsRes.string.match_link)) }
        }
    }
}

/**
 * Settings › Sources & extensions › Source order: the order copies of one video are picked in ([order], `MediaLinkRepository.sourceOrder`, null while it
 * loads), dragged by each row's grip; Move up and Move down are the same change without dragging. [onReorder] stores a new order
 * (`setSourceOrder`); [sources] names the sources and draws their icons.
 */
@Composable
fun SourceOrderSection(shown: SettingsSection?, order: List<String>?, sources: InstalledSources, onReorder: (List<String>) -> Unit) {
    val installed = sources.installed.orEmpty()
    val icons = sources.extensionIcons
    val list = order ?: return
    Section(SettingsSection.SOURCE_ORDER, shown) {
        SettingNote(stringResource(CoreRes.string.source_order_hint))
        ReorderableItems(list, onCommit = onReorder) { s, reorder ->
            val name = sourceLabel(s, installed)
            val up = stringResource(SubscriptionsRes.string.source_order_up, name)
            val down = stringResource(SubscriptionsRes.string.source_order_down, name)
            SettingRow(
                name,
                leading = { ExtensionIcon(name, icons[s]) },
                modifier = Modifier.testTag("source-order-$s").semantics {
                    // why: dragging is not possible with a screen reader or a keyboard, so the same move is an action of the row
                    customActions = listOfNotNull(
                        if (reorder.index > 0) {
                            CustomAccessibilityAction(up) {
                                reorder.move(-1)
                                true
                            }
                        } else {
                            null
                        },
                        if (reorder.index < reorder.last) {
                            CustomAccessibilityAction(down) {
                                reorder.move(1)
                                true
                            }
                        } else {
                            null
                        },
                    )
                },
            ) { DragGrip(reorder) }
        }
    }
}

/** The media link page's choice of where its copies play: the source order, or one of its members' sources. */
@Composable
fun preferenceLabel(preferred: String?, installed: List<InstalledExtension>): String = if (preferred == null) stringResource(SubscriptionsRes.string.match_plays_from_order) else stringResource(SubscriptionsRes.string.match_plays_from, sourceLabel(preferred, installed))

@Composable
fun PreferenceChoices(sources: List<String>, preferred: String?, installed: List<InstalledExtension>, onPick: (String?) -> Unit) {
    androidx.compose.material3.DropdownMenuItem(
        { Text(stringResource(SubscriptionsRes.string.match_follow_order)) },
        { onPick(null) },
        trailingIcon = if (preferred == null) ({ Icon(Icons.Default.Check, null) }) else null,
    )
    sources.forEach { s ->
        androidx.compose.material3.DropdownMenuItem(
            { Text(stringResource(SubscriptionsRes.string.match_prefer, sourceLabel(s, installed))) },
            { onPick(s) },
            trailingIcon = if (preferred == s) ({ Icon(Icons.Default.Check, null) }) else null,
        )
    }
}
