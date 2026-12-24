package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_liked
import org.jetbrains.compose.resources.stringResource
// why: docs/ui.md, one closer row for a list of songs, which is long and read by title, so its cover is small and nothing is drawn on it

private val SONG_COVER = 48.dp
private val SONG_HEIGHT = 64.dp

/** The width of a song's length in a [SongRow] with room for a column of them. */
private val SONG_LENGTH = 56.dp

/**
 * A song in a list: its square cover, its title over who made it, and its menu. With the room for it ([wide]) the length has a column of its own, else it follows the artist. The [current]
 * one, which the player has, is lit, and a [liked] one says so.
 */
@Composable
fun SongRow(ui: MediaItemUi, menu: ItemMenuEvents, inset: Dp, wide: Boolean, liked: Boolean, current: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val item = ui.item
    val visibility = rememberVisibility(item)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val title = rememberCardTitle(item, rememberBranded(item).title)
    val targets = remember(item) { item.channelTargets(emptyList()) }
    var channels by remember(item.source, item.itemId) { mutableStateOf<List<ChannelTarget>?>(null) }
    val openCreator = rememberItemChannelAction(item, targets) { channels = it }
    val e = RowItem(item, ui, menu, if (blurred) title.masked() else title, blurred, onClick, openCreator = openCreator)
    val scheme = MaterialTheme.colorScheme
    val length = item.durationSeconds?.takeIf { it > 0 }?.let { formatTime(it * 1000) }
    val line = listOfNotNull(item.creatorName, length.takeUnless { wide }).joinToString(" · ").ifEmpty { null }
    val likedLabel = stringResource(CoreRes.string.playlists_liked)
    CompositionLocalProvider(LocalContentColor provides if (current) scheme.onSecondaryContainer else scheme.onSurface) {
        EntrySurface(
            e,
            e.title,
            listOfNotNull(line, length.takeIf { wide }, likedLabel.takeIf { liked }).joinToString(" · ").ifEmpty { null },
            MaterialTheme.shapes.medium,
            scheme.secondaryContainer.takeIf { current },
            // why: the cover stands on the page's margin, with the row's own box around it
            modifier.padding(horizontal = (inset - Spacing.sm).coerceAtLeast(0.dp)).fillMaxWidth().testTag(if (current) "song-current" else "song-row"),
        ) { itemMenu, openMenu ->
            Row(Modifier.heightIn(min = SONG_HEIGHT).padding(start = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Thumbnail(
                    rememberThumbnailCandidates(item, CardShape.SQUARE), item.type, Modifier.width(SONG_COVER).testTag("row-thumb"), shape = MaterialTheme.shapes.small, aspect = CardShape.SQUARE.aspect,
                    itemSource = item.source, decorative = true, pinned = ui.pinnedThumbnail, blurred = blurred, typeBadge = false,
                )
                Column(Modifier.weight(1f).padding(horizontal = Spacing.md, vertical = Spacing.sm)) {
                    EntryTitle(e, e.title, if (current) litAccent() else LocalContentColor.current)
                    if (line != null) {
                        Text(
                            if (blurred) line.masked() else line,
                            Modifier.channelClick(item, openCreator).sfwBlur(blurred),
                            color = quietTone(),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (ui.status.downloaded) SongMark(Icons.Default.DownloadDone)
                if (liked) SongMark(Icons.Default.Favorite)
                if (wide) Text(length.orEmpty(), Modifier.widthIn(min = SONG_LENGTH).clearAndSetSemantics {}, color = quietTone(), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                Box {
                    IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), openMenu, tint = quietTone())
                    itemMenu()
                }
            }
        }
    }
    channels?.let { ChannelListScreen(it, onDismiss = { channels = null }) }
}

// why: the row says the state itself, so the mark has no name of its own to say twice
@Composable
private fun SongMark(icon: ImageVector) = Icon(icon, null, Modifier.padding(horizontal = Spacing.xs).size(20.dp), tint = quietTone())
