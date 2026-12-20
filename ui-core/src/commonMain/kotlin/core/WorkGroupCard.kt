package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import org.jetbrains.compose.resources.stringResource

/**
 * What one work group draws (docs/ui.md): its title and real content type, its cover (custom first, then the series poster,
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
    val cover: ByteArray? = null,
    val progress: Float? = primary.status.progress,
    val badge: String? = null,
    val source: SourceBadge? = null,
)

/**
 * One card for entries of a work (History, Feed and Updates): cover with the work's type badge, title, count line, numbers line,
 * progress bar and an expand button; tapping opens the work and the overflow menu is the primary entry's.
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
) {
    val item = group.primary.item
    val visibility = rememberVisibility(item)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val interaction = remember { MutableInteractionSource() }
    val artShape = cardShape(group.contentType)
    val shape = MaterialTheme.shapes.largeIncreased
    val base = rememberThumbnailCandidates(item, artShape)
    val candidates = remember(group.poster, base) { listOfNotNull(group.poster) + base.filter { it != group.poster } }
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

    val artwork: @Composable (Modifier) -> Unit = { m ->
        Box(m) {
            Thumbnail(
                candidates,
                group.contentType,
                Modifier.fillMaxWidth().testTag("card-thumb"),
                shape = if (layout.list && !layout.cardRows) MaterialTheme.shapes.medium else MaterialTheme.shapes.large,
                badge = group.badge,
                source = group.source,
                aspect = artShape.aspect,
                itemSource = item.source,
                decorative = true,
                pinned = group.cover,
                blurred = blurred,
                typeBadge = false,
            )
            BadgeBox(Modifier.align(Alignment.BottomStart).padding(Spacing.sm), color = Scrim) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(typeIcon(group.contentType), null, Modifier.size(14.dp), tint = OnScrim)
                    Text(stringResource(typeLabel(group.contentType)), style = type.labelSmall, color = OnScrim)
                }
            }
        }
    }

    val text: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text(
                if (blurred) group.title.masked() else group.title,
                Modifier.sfwBlur(blurred),
                style = if (layout.large) type.titleMedium else type.titleSmall,
                minLines = if (artShape == CardShape.LANDSCAPE) 1 else 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(group.countLine, Modifier.padding(top = 2.dp), style = type.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            group.progress?.let { p ->
                LinearProgressIndicator(
                    { p.coerceIn(0f, 1f) },
                    Modifier.fillMaxWidth().padding(top = Spacing.xs).height(Sizes.progressBar),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            }
        }
    }

    val controls: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.Top) {
            IconButton(onToggleExpanded, Modifier.size(40.dp)) {
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (expanded) group.collapseLabel else group.expandLabel)
            }
            Box {
                IconButton({ menuOpen = true }, Modifier.size(40.dp)) {
                    Icon(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ItemMenu(menuOpen, { menuOpen = false }, item, menu, actions, queueActions, creatorLink, copies = copies)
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

/** Measures like [WorkGroupCard] in a grid: the cover with its type-badge area, two title lines, the count and numbers lines, and the controls. */
@Composable
fun WorkGroupCardSkeleton(modifier: Modifier = Modifier, shape: CardShape = CardShape.LANDSCAPE) {
    val type = MaterialTheme.typography
    val container = MaterialTheme.shapes.largeIncreased
    val interaction = remember { MutableInteractionSource() }
    Column(modifier.testTag("work-group-skeleton").clip(container).contrastOutline(container).background(hoverTone(interaction)).clearAndSetSemantics {}.padding(Spacing.sm)) {
        Box {
            ThumbnailSkeleton(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, shape.aspect)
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

private fun typeIcon(type: ContentType): ImageVector = when (type) {
    ContentType.VIDEO -> Icons.Default.PlayArrow
    ContentType.LIVE -> Icons.Default.Sensors
    ContentType.PODCAST -> Icons.Default.Mic
    ContentType.MUSIC -> Icons.Default.MusicNote
    ContentType.COMIC -> Icons.AutoMirrored.Filled.MenuBook
    ContentType.BOOK -> Icons.Default.AutoStories
    ContentType.AUDIOBOOK -> Icons.Default.Headphones
}
