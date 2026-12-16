package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_also_new_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlights_label
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val WORK_COVER_WIDTH = 32.dp
private val WORK_COVER_HEIGHT = 44.dp

/**
 * The Feed's highlights pane (docs/ui.md), the supporting pane beside the grid from the expanded width class: a section per [HighlightGroup], its
 * header (the label and counts, one selectable node) over the list of its works. A tap on a header calls [onPick] with its kind; [picked] is the selected one.
 */
@Composable
internal fun FeedHighlightsPane(groups: List<HighlightGroup>, picked: HighlightKind?, onPick: (HighlightKind) -> Unit, modifier: Modifier = Modifier, alsoNew: Boolean = false) {
    Surface(
        modifier.fillMaxSize().padding(end = LocalGridMargin.current, bottom = Spacing.lg),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Spacing.sm)) {
            item(key = "title", contentType = "title") {
                Text(
                    stringResource(if (alsoNew) Res.string.feed_also_new_label else Res.string.feed_highlights_label),
                    Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            groups.forEach { group ->
                item(key = "section-${group.kind}", contentType = "section") { SectionHeader(group, group.kind == picked) { onPick(group.kind) } }
                items(group.entries, key = { "${group.kind}/${it.key.source}/${it.key.creatorId}" }, contentType = { "work" }) { WorkRow(it) }
            }
        }
    }
}

// why: the header is one selectable node whose merged text is the label and the counts, as a row card's is, so a screen reader says both and the pick
@Composable
private fun SectionHeader(group: HighlightGroup, selected: Boolean, onClick: () -> Unit) {
    Surface(
        selected,
        onClick,
        Modifier.fillMaxWidth().padding(top = Spacing.sm).testTag("feed-highlight-section-${group.kind}"),
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)) {
            Text(stringResource(group.kind.label), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                highlightCounts(group),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WorkRow(work: HighlightEntry) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs).semantics(mergeDescendants = true) {}.testTag("feed-highlight-work-${work.key.source}-${work.key.creatorId}"),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            work.cover,
            null,
            Modifier.size(WORK_COVER_WIDTH, WORK_COVER_HEIGHT).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant).mediaCorrection(),
            contentScale = ContentScale.Crop,
        )
        // why: the name is masked where the content gate blurs every new item, as the Comics card masks it
        Text(if (work.blurred) work.name.masked() else work.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            pluralStringResource(Res.plurals.feed_highlight_new, work.newItems, work.newItems),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
