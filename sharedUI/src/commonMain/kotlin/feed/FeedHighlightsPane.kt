package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_also_new_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_also_new_open_inbox
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_also_new_subtitle
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_older
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_also_new
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val ROW_CARD_WIDTH = 250.dp

/**
 * Also new beside the list (docs/ui.md), the Feed's supporting pane from the expanded width class: a card per work of [groups], up to [MAX_GROUP_WORKS] of
 * a kind. A card calls [onOpen] with its kind and work. The end leads to a whole kind (See all, [onOpen] with the kind alone) and to the whole
 * Inbox ([onOpenInbox]), and says how many groups there hold entries [older] than Recent's window; [onHide] closes the pane for good. [list] keeps the
 * scroll while the filter editor takes the pane.
 */
@Composable
internal fun FeedHighlightsPane(
    groups: List<HighlightGroup>,
    onOpen: (HighlightKind, SubKey?) -> Unit,
    onOpenInbox: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
    older: Int = 0,
    list: LazyListState = rememberLazyListState(),
) = Column(modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(start = Spacing.lg, top = Spacing.md, end = Spacing.xs, bottom = Spacing.sm)) {
        Column(Modifier.weight(1f).padding(top = Spacing.sm)) {
            Text(stringResource(CoreRes.string.feed_also_new), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(Res.string.feed_also_new_subtitle), Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconAction(Icons.Default.Close, stringResource(Res.string.feed_also_new_hide), onHide, Modifier.testTag("feed-highlights-close"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Box(Modifier.weight(1f)) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(start = Spacing.lg, top = Spacing.xs, end = Spacing.lg, bottom = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            groups.forEach { group ->
                items(group.shown, key = { group.keyOf(it) }, contentType = { "work" }) { work -> HighlightCard(group.kind, work, { onOpen(group.kind, work.key) }, Modifier.fillMaxWidth()) }
            }
            item(key = "inbox", contentType = "inbox") {
                Column(Modifier.padding(top = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    HighlightSeeAll(groups) { onOpen(it, null) }
                    if (older > 0) Text(pluralStringResource(Res.plurals.feed_inbox_older, older, older), Modifier.testTag("feed-highlights-older"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilledTonalButton(onOpenInbox, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("feed-highlights-inbox")) { Text(stringResource(Res.string.feed_also_new_open_inbox)) }
                }
            }
        }
        ListScrollbar(list, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

/** Also new above the list, below the expanded width class (docs/ui.md): the pane's cards in a row, under its name. */
@Composable
internal fun FeedHighlightsRow(groups: List<HighlightGroup>, onOpen: (HighlightKind, SubKey?) -> Unit, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().testTag("feed-highlights")) {
    val margin = LocalGridMargin.current
    Text(
        stringResource(CoreRes.string.feed_also_new),
        Modifier.padding(start = margin, top = Spacing.sm, end = margin, bottom = Spacing.sm).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
    LazyRow(contentPadding = PaddingValues(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        groups.forEach { group ->
            items(group.shown, key = { group.keyOf(it) }, contentType = { "work" }) { work -> HighlightCard(group.kind, work, { onOpen(group.kind, work.key) }, Modifier.width(ROW_CARD_WIDTH)) }
        }
        item(key = "see-all", contentType = "see-all") { HighlightSeeAll(groups) { onOpen(it, null) } }
    }
}

private val HighlightGroup.shown: List<HighlightEntry> get() = entries.take(MAX_GROUP_WORKS)

private fun HighlightGroup.keyOf(work: HighlightEntry): String = "$kind/${work.key.source}/${work.key.creatorId}"
