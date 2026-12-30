package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.seriesInfo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import org.jetbrains.compose.resources.stringResource

/**
 * What one work group draws (docs/ui.md): its title and its entries' content type, its cover (custom first, then the series poster,
 * then the primary entry's thumbnail), the count line that is never cut, the numbers line that may be cut, its progress and
 * how many entries it groups. [primary] is the newest entry: its state, menu and thumbnail fallback.
 */
@Immutable
class WorkGroupUi(
    val key: String,
    val title: String,
    val contentType: ContentType,
    val primary: MediaItemUi,
    val countLine: String,
    val numbersLine: String,
    val expandLabel: String,
    val collapseLabel: String,
    val poster: String? = null,
    val cover: KeptImage? = null,
    val progress: Float? = primary.status.progress,
    val source: SourceBadge? = null,
)

/**
 * One card for entries of a work (History, Feed and Updates): cover in the series' shape with the badge of its media family, title, progress before the count line,
 * numbers line and an expand button; tapping opens the work and the overflow menu is the primary entry's. In a justified row [cell] sizes the artwork, and
 * the count line is the expand button.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WorkGroupCard(
    group: WorkGroupUi,
    menu: ItemMenuEvents,
    layout: GridLayout,
    onClick: () -> Unit,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
    actions: List<ItemAction> = emptyList(),
    queueActions: Boolean = true,
    creatorLink: Boolean = true,
    copies: List<FeedItem> = emptyList(),
    cell: JustifiedCell? = null,
) {
    val item = group.primary.item
    val visibility = rememberVisibility(item)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val name = rememberWorkText(item.source, item.entry?.seriesId, group.title, item.seriesInfo(group.poster), visible = !blurred)
    val interaction = remember { MutableInteractionSource() }
    // why: a group stands for its series, so its cover has the series' shape: a poster for videos too, a square for audio
    val artShape = cardShape(group.contentType, ItemKind.SERIES)
    val family = group.contentType.feedKind(series = true)
    val shape = MaterialTheme.shapes.largeIncreased
    val candidates = rememberThumbnailCandidates(item, artShape, group.poster)
    val type = MaterialTheme.typography
    var menuOpen by remember { mutableStateOf(false) }
    val tap: (() -> Unit) = onClick
    val clickable = modifier
        .clip(shape)
        .contrastOutline(shape)
        .background(hoverTone(interaction))
        .combinedClickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            onClickLabel = stringResource(CoreRes.string.player_play),
            onLongClickLabel = stringResource(CoreRes.string.common_more),
            onLongClick = { menuOpen = true },
            onClick = tap,
        )

    val fraction = begunFraction(group.progress, group.primary.status.watched)

    val artwork: @Composable (Modifier) -> Unit = { m ->
        Thumbnail(
            candidates,
            group.contentType,
            m.testTag("card-thumb"),
            watched = group.primary.status.watched,
            badge = stringResource(family.itemLabel),
            source = group.source,
            aspect = artShape.aspect,
            itemSource = item.source,
            decorative = true,
            pinned = group.cover,
            blurred = blurred,
            height = cell?.height,
        )
    }

    val text: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text(
                if (blurred) name.title.masked() else name.title,
                Modifier.sfwBlur(blurred),
                style = if (layout.large) type.titleMedium else type.titleSmall,
                minLines = if (artShape == CardShape.LANDSCAPE || cell != null) 1 else 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (cell == null) {
                ProgressLine(fraction, Modifier.padding(top = 2.dp)) { AiMarked(name.translated, spoken = true) { Text(group.countLine, style = type.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                if (group.numbersLine.isNotEmpty()) {
                    Text(
                        if (blurred) group.numbersLine.masked() else group.numbersLine,
                        Modifier.padding(top = 2.dp).sfwBlur(blurred),
                        style = type.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    val itemMenu: @Composable () -> Unit = { ItemMenu(menuOpen, { menuOpen = false }, item, menu, actions, queueActions, creatorLink, copies = copies) }
    val controls: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.Top) {
            IconButton(onToggleExpanded, Modifier.size(40.dp)) {
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (expanded) group.collapseLabel else group.expandLabel)
            }
            Box {
                IconButton({ menuOpen = true }, Modifier.size(40.dp)) {
                    Icon(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                itemMenu()
            }
        }
    }

    if (layout.list) {
        Row(clickable.padding(start = layout.inset, end = layout.inset, top = Spacing.xs, bottom = Spacing.xs)) {
            artwork(Modifier.width(rowThumbnailWidth(layout.thumbnail, artShape)))
            Row(Modifier.weight(1f).padding(start = Spacing.md)) {
                text(Modifier.weight(1f))
                controls()
            }
        }
    } else if (cell != null) {
        // why: the count line's target ends the card, in place of the padding under a single card's text
        Column(clickable.padding(start = cell.inset, top = Spacing.sm, end = cell.inset)) {
            artwork(Modifier.fillMaxWidth())
            // why: on a narrow cover the count line runs under the menu button, so a one-line title still clears that button's target
            Row(Modifier.fillMaxWidth().padding(top = Spacing.sm).heightIn(min = CardMenuReach)) {
                text(Modifier.weight(1f))
                CardMenuSlot(stringResource(CoreRes.string.common_more), cell.inset, { menuOpen = true }, itemMenu)
            }
            CountToggle(group, name.translated, fraction, expanded, blurred, cell.roomy, onToggleExpanded)
        }
    } else {
        Column(clickable.padding(Spacing.sm)) {
            artwork(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
                text(Modifier.weight(1f))
                controls()
            }
        }
    }
}

/** The count line of a [group] in a justified row, which shows and hides its entries: a cover there is too narrow for a second button beside the menu. */
@Composable
private fun CountToggle(group: WorkGroupUi, translated: Boolean, fraction: Float?, expanded: Boolean, blurred: Boolean, roomy: Boolean, onToggle: () -> Unit) {
    val style = MaterialTheme.typography.bodySmall
    val line = with(LocalDensity.current) { style.lineHeight.toDp() }
    val numbers = group.numbersLine.takeIf { roomy && it.isNotEmpty() }?.let { if (blurred) it.masked() else it }
    Row(
        Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(MaterialTheme.shapes.small)
            .clickable(onClickLabel = if (expanded) group.collapseLabel else group.expandLabel, role = Role.Button, onClick = onToggle)
            // why: the line stays right under the title, and the rest of the 48dp target is below it, clear of the title and the menu
            .padding(top = 2.dp),
    ) {
        // why: the count is never cut, so the bar takes no width the line needs, and the narrowest cover wraps it
        ProgressLine(fraction, whole = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (translated) AiMark(Modifier.padding(end = Spacing.xs), spoken = true)
                Text(listOfNotNull(group.countLine, numbers).joinToString(" · "), Modifier.weight(1f, fill = false), style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (expanded) group.collapseLabel else group.expandLabel, Modifier.size(line), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Measures like [WorkGroupCard] in a grid: the cover with its type-badge area, two title lines, the count and numbers lines, and the controls. */
@Composable
fun WorkGroupCardSkeleton(modifier: Modifier = Modifier, shape: CardShape = CardShape.LANDSCAPE) {
    val type = MaterialTheme.typography
    val container = MaterialTheme.shapes.largeIncreased
    val interaction = remember { MutableInteractionSource() }
    Column(modifier.testTag("work-group-skeleton").clip(container).contrastOutline(container).background(hoverTone(interaction)).clearAndSetSemantics {}.padding(Spacing.sm)) {
        Box {
            ThumbnailSkeleton(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, shape.aspect)
            SkeletonBlock(Modifier.align(Alignment.BottomStart).padding(Spacing.sm).size(width = 64.dp, height = 20.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
            Column(Modifier.weight(1f)) {
                // why: like the card, only a cover reserves two title lines
                if (shape == CardShape.LANDSCAPE) SkeletonLines(type.titleSmall, Modifier, 0.8f) else SkeletonLines(type.titleSmall, Modifier, 1f, 0.6f)
                SkeletonLines(type.bodySmall, Modifier.padding(top = 2.dp), 0.5f)
                SkeletonLines(type.bodySmall, Modifier.padding(top = 2.dp), 0.35f)
            }
            Row(verticalAlignment = Alignment.Top) {
                SkeletonBlock(Modifier.size(40.dp), CircleShape)
                SkeletonBlock(Modifier.size(40.dp), CircleShape)
            }
        }
    }
}
