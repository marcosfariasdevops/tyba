package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OnScrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_also_new_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_counts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_paused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_see_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_see_all_named
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlights_label
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val NARROW_PANE_WIDTH = 280.dp
private val MAX_SECTION_ENTRIES = 6
private val GRID_CELL_WIDTH = 64.dp
private val PORTRAIT_WIDTH = 56.dp
private val SQUARE_SIZE = 56.dp
private val SERIES_WIDTH = 96.dp
private val VIDEO_AVATAR = 48.dp

/**
 * The Feed's highlights pane (docs/ui.md), the supporting pane beside the grid from the expanded width class: a section per [HighlightGroup], its
 * header (the label and counts, one button) over up to six tiles of its works, or a grid of covers when the pane is narrower than 280 dp.
 * A tap on a header or See all calls [onOpen] with its kind, a tap on a tile with its work too. With [older] groups holding entries older than
 * Recent's window, the last line leads to them ([onOpenInbox]). [list] and [grid] keep the scroll while the filter editor takes the pane.
 */
@Composable
internal fun FeedHighlightsPane(
    groups: List<HighlightGroup>,
    onOpen: (HighlightKind, SubKey?) -> Unit,
    modifier: Modifier = Modifier,
    alsoNew: Boolean = false,
    older: Int = 0,
    onOpenInbox: () -> Unit = {},
    list: LazyListState = rememberLazyListState(),
    grid: LazyGridState = rememberLazyGridState(),
) {
    Surface(
        modifier.fillMaxSize().padding(end = LocalGridMargin.current, bottom = Spacing.lg),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val link: (@Composable () -> Unit)? = if (older > 0) ({ OlderInboxLink(older, onOpenInbox) }) else null
            if (maxWidth < NARROW_PANE_WIDTH) NarrowPane(groups, grid, onOpen, alsoNew, link) else WidePane(groups, list, onOpen, alsoNew, link)
        }
    }
}

@Composable
private fun PaneTitle(alsoNew: Boolean) {
    Text(
        stringResource(if (alsoNew) Res.string.feed_also_new_label else Res.string.feed_highlights_label),
        Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun WidePane(groups: List<HighlightGroup>, list: LazyListState, onOpen: (HighlightKind, SubKey?) -> Unit, alsoNew: Boolean, link: (@Composable () -> Unit)?) {
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(Spacing.sm)) {
            item(key = "title", contentType = "title") { PaneTitle(alsoNew) }
            groups.forEach { group ->
                item(key = "section-${group.kind}", contentType = "section") { SectionHeader(group) { onOpen(group.kind, null) } }
                items(group.entries.take(MAX_SECTION_ENTRIES), key = { "${group.kind}/${it.key.source}/${it.key.creatorId}" }, contentType = { "work" }) { WorkTile(group.kind, it) { onOpen(group.kind, it.key) } }
                if (group.entries.size > MAX_SECTION_ENTRIES) item(key = "see-all-${group.kind}", contentType = "see-all") { SeeAll(group) { onOpen(group.kind, null) } }
            }
            if (link != null) item(key = "older", contentType = "older") { link() }
        }
        ListScrollbar(list, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun NarrowPane(groups: List<HighlightGroup>, grid: LazyGridState, onOpen: (HighlightKind, SubKey?) -> Unit, alsoNew: Boolean, link: (@Composable () -> Unit)?) {
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Adaptive(GRID_CELL_WIDTH),
            Modifier.fillMaxSize(),
            grid,
            contentPadding = PaddingValues(Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item(key = "title", span = { GridItemSpan(maxLineSpan) }, contentType = "title") { PaneTitle(alsoNew) }
            groups.forEach { group ->
                item(key = "section-${group.kind}", span = { GridItemSpan(maxLineSpan) }, contentType = "section") { SectionHeader(group) { onOpen(group.kind, null) } }
                items(group.entries.take(MAX_SECTION_ENTRIES), key = { "${group.kind}/${it.key.source}/${it.key.creatorId}" }, span = { GridItemSpan(1) }, contentType = { "work" }) { NarrowCell(group.kind, it) { onOpen(group.kind, it.key) } }
                if (group.entries.size > MAX_SECTION_ENTRIES) item(key = "see-all-${group.kind}", span = { GridItemSpan(maxLineSpan) }, contentType = "see-all") { SeeAll(group) { onOpen(group.kind, null) } }
            }
            if (link != null) item(key = "older", span = { GridItemSpan(maxLineSpan) }, contentType = "older") { link() }
        }
        ListScrollbar(grid, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

// why: the header is one button whose merged text is the label and the counts, as a row card's is, so a screen reader says both
@Composable
private fun SectionHeader(group: HighlightGroup, onClick: () -> Unit) {
    Surface(
        onClick,
        Modifier.fillMaxWidth().padding(top = Spacing.sm).semantics { role = Role.Button }.testTag("feed-highlight-section-${group.kind}"),
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)) {
            Text(stringResource(group.kind.label), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                highlightCounts(group),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WorkTile(kind: HighlightKind, work: HighlightEntry, onClick: () -> Unit) {
    val terms = tileTerms(work)
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onClick).padding(horizontal = Spacing.md, vertical = Spacing.xs)
            .semantics(mergeDescendants = true) { contentDescription = terms.label }.testTag("feed-highlight-work-${work.key.source}-${work.key.creatorId}"),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HighlightArt(kind, work, Modifier.wideArt(kind).testTag("feed-highlight-art-${work.key.source}-${work.key.creatorId}"))
        Column(Modifier.weight(1f)) {
            // why: the name is masked where the content gate blurs every new item, as the Comics card masks it
            Text(terms.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(Res.string.feed_highlight_counts, terms.newLabel, terms.cadence),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NarrowCell(kind: HighlightKind, work: HighlightEntry, onClick: () -> Unit) {
    val terms = tileTerms(work)
    Tip(terms.name) {
        Box(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = terms.label }
                .testTag("feed-highlight-work-${work.key.source}-${work.key.creatorId}"),
        ) {
            HighlightArt(kind, work, Modifier.fillMaxWidth().testTag("feed-highlight-art-${work.key.source}-${work.key.creatorId}"))
            BadgeBox(Modifier.align(Alignment.TopEnd).padding(4.dp), MaterialTheme.colorScheme.primary) {
                Text(terms.newLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary, maxLines = 1)
            }
        }
    }
}

private class TileTerms(val name: String, val label: String, val newLabel: String, val cadence: String)

@Composable
private fun tileTerms(work: HighlightEntry): TileTerms {
    val name = if (work.blurred) work.name.masked() else work.name
    val newLabel = pluralStringResource(Res.plurals.feed_highlight_new, work.newItems, work.newItems)
    val cadence = if (work.paused) stringResource(Res.string.feed_highlight_paused) else stringResource(work.frequency.label)
    return TileTerms(name, listOf(name, newLabel, cadence).joinToString(", "), newLabel, cadence)
}

@Composable
private fun SeeAll(group: HighlightGroup, onClick: () -> Unit) {
    val section = stringResource(group.kind.label)
    val visible = stringResource(Res.string.feed_highlight_see_all, group.entries.size)
    val name = stringResource(Res.string.feed_highlight_see_all_named, section, group.entries.size)
    TextButton(
        onClick = onClick,
        modifier = Modifier.padding(horizontal = Spacing.md).semantics { contentDescription = name }.testTag("feed-highlight-see-all-${group.kind}"),
    ) { Text(visible) }
}

private fun Modifier.wideArt(kind: HighlightKind): Modifier = when (kind) {
    HighlightKind.COMICS, HighlightKind.BOOKS -> width(PORTRAIT_WIDTH)
    HighlightKind.MUSIC, HighlightKind.PODCASTS -> size(SQUARE_SIZE)
    HighlightKind.SERIES -> width(SERIES_WIDTH)
    HighlightKind.VIDEOS -> size(VIDEO_AVATAR)
}

@Composable
private fun HighlightArt(kind: HighlightKind, work: HighlightEntry, modifier: Modifier = Modifier) {
    when (kind) {
        HighlightKind.COMICS, HighlightKind.BOOKS -> HighlightImage(work.cover, work.key.source, modifier.aspectRatio(CardShape.PORTRAIT.aspect))

        HighlightKind.SERIES -> HighlightImage(work.cover, work.key.source, modifier.aspectRatio(CardShape.LANDSCAPE.aspect))

        HighlightKind.PODCASTS -> HighlightImage(work.cover, work.key.source, modifier.aspectRatio(CardShape.SQUARE.aspect))

        HighlightKind.MUSIC -> Box(modifier.aspectRatio(CardShape.SQUARE.aspect)) {
            HighlightImage(work.cover, work.key.source, Modifier.fillMaxSize())
            if (!work.blurred) {
                BadgeBox(Modifier.align(Alignment.BottomEnd).padding(4.dp)) {
                    Icon(Icons.Default.MusicNote, null, Modifier.size(12.dp), tint = OnScrim)
                }
            }
        }

        HighlightKind.VIDEOS -> Box(modifier, contentAlignment = Alignment.Center) {
            if (work.blurred) {
                Box(Modifier.size(VIDEO_AVATAR).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
            } else {
                Avatar(work.name, work.avatar, VIDEO_AVATAR, source = work.key.source)
            }
        }
    }
}

@Composable
private fun HighlightImage(url: String?, source: String?, modifier: Modifier) {
    val context = LocalPlatformContext.current
    AsyncImage(
        url?.let { sourceImageModel(context, it, source) },
        null,
        modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant).mediaCorrection(),
        contentScale = ContentScale.Crop,
    )
}
