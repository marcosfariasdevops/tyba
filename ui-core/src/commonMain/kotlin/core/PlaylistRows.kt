package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.ChannelListScreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import org.jetbrains.compose.resources.stringResource

// why: docs/ui.md, one row for every playlist's page, the user's own and a source's, where the pictures are one size so the titles line up

private val PLAYLIST_THUMBNAIL = 114.dp
private val PLAYLIST_HEIGHT = 80.dp
private const val LARGE_TEXT = 1.3f

/** Where a row's own box starts: at the margin on a wide page, and on a phone so that the picture in it is on the margin. */
private val GridLayout.rowInset: Dp get() = if (cardRows) inset else (inset - Spacing.sm).coerceAtLeast(0.dp)

/** An item of a playlist: its picture with its length, its title over how far it is watched and [meta], and its menu, to which the page adds [actions]. The [current] one, playing or next to go on with, is lit. */
@Composable
fun PlaylistMediaRow(ui: MediaItemUi, menu: ItemMenuEvents, layout: GridLayout, current: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, meta: String? = creatorLine(ui.item), actions: List<ItemAction> = emptyList()) {
    val item = ui.item
    val visibility = rememberVisibility(item)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val text = rememberCardText(item, rememberBranded(item).title)
    val title = text.title
    val targets = remember(item) { item.channelTargets(emptyList()) }
    var channels by remember(item.source, item.itemId) { mutableStateOf<List<ChannelTarget>?>(null) }
    val openCreator = rememberItemChannelAction(item, targets) { channels = it }
    val e = RowItem(item, ui, menu, if (blurred) title.masked() else title, blurred, onClick, actions = actions, openCreator = openCreator, translated = text.translated)
    val scheme = MaterialTheme.colorScheme
    val fraction = begunFraction(ui.status.progress, ui.status.watched)
    val left = remainingMillis(item.type, item.durationSeconds, fraction)?.let { timeLeftText(it) }
    val line = listOfNotNull(left, meta).joinToString(" · ").ifEmpty { null }
    CompositionLocalProvider(LocalContentColor provides if (current) scheme.onSecondaryContainer else scheme.onSurface) {
        EntrySurface(
            e,
            e.title,
            line,
            MaterialTheme.shapes.medium,
            scheme.secondaryContainer.takeIf { current },
            modifier.padding(horizontal = layout.rowInset, vertical = Spacing.xs).fillMaxWidth().testTag(if (current) "playlist-current" else "playlist-row"),
        ) { itemMenu, openMenu ->
            Row(Modifier.heightIn(min = PLAYLIST_HEIGHT).padding(start = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Thumbnail(
                    rememberThumbnailCandidates(item, CardShape.LANDSCAPE), item.type, Modifier.width(PLAYLIST_THUMBNAIL).testTag("row-thumb"), item.durationSeconds, ui.status.watched, ui.status.downloaded,
                    shape = MaterialTheme.shapes.small, membersOnly = item.membersOnly, aspect = CardShape.LANDSCAPE.aspect, itemSource = item.source, decorative = true, pinned = ui.pinnedThumbnail, blurred = blurred,
                    // why: with large text the badges would cover each other on a picture this small
                    typeBadge = LocalDensity.current.fontScale < LARGE_TEXT,
                )
                Column(Modifier.weight(1f).padding(start = PLAYLIST_GAP, top = Spacing.sm, bottom = Spacing.sm)) {
                    EntryTitle(e, e.title, if (current) litAccent() else LocalContentColor.current, style = if (layout.wide) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall)
                    if (line == null) {
                        ProgressLine(fraction)
                    } else {
                        ProgressLine(fraction) {
                            AiMarked(text.translated) { Text(if (blurred) line.masked() else line, Modifier.channelClick(item, openCreator).sfwBlur(blurred), color = quietTone(), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
                Box {
                    IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), openMenu, tint = quietTone())
                    itemMenu()
                }
            }
        }
    }
    channels?.let { ChannelListScreen(it, blurred, onDismiss = { channels = null }) }
}

private val PLAYLIST_GAP = 14.dp

/** The loading rows or cards of a playlist in [layout], [count] of them; [delayed] for a list of the device, which is mostly there at once. */
fun LazyGridScope.playlistSkeletons(layout: GridLayout, shape: CardShape = CardShape.LANDSCAPE, delayed: Boolean = false, count: Int = 12) {
    if (!layout.list) return loadingSkeletons(layout, count, shape, delayed)
    items(count, key = { "skeleton$it" }, contentType = { "skeleton" }) { if (delayed) DelayedSkeleton { PlaylistRowSkeleton(layout) } else PlaylistRowSkeleton(layout) }
}

/** Measures like a [PlaylistMediaRow]. */
@Composable
private fun PlaylistRowSkeleton(layout: GridLayout) = Row(
    Modifier.padding(horizontal = layout.rowInset, vertical = Spacing.xs).fillMaxWidth().testTag("playlist-skeleton").clearAndSetSemantics {}.heightIn(min = PLAYLIST_HEIGHT).padding(start = Spacing.sm, end = Sizes.touchTarget),
    verticalAlignment = Alignment.CenterVertically,
) {
    ThumbnailSkeleton(Modifier.width(PLAYLIST_THUMBNAIL), MaterialTheme.shapes.small)
    Column(Modifier.weight(1f).padding(start = PLAYLIST_GAP)) {
        SkeletonLines(if (layout.wide) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall, Modifier, 0.8f)
        SkeletonLines(MaterialTheme.typography.bodySmall, Modifier, 0.4f)
    }
}
