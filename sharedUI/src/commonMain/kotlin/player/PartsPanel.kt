package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PartsKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.entryNumberText
import io.gitlab.marcosfariasdev.tyba.sharedui.playRes
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_part_play
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.episodes_position
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.parts_position
import org.jetbrains.compose.resources.stringResource

/** (1-based index, count) of the playing part when the item has 2+ parts, else null. */
internal fun partPosition(n: NowPlaying): Pair<Int, Int>? = n.partIndex?.takeIf { n.parts.size >= 2 }?.let { it + 1 to n.parts.size }

/** "Part 3 of 12" / "Episode 3 of 12". */
@Composable
internal fun partLabel(n: NowPlaying): String? = partPosition(n)?.let { (i, c) ->
    stringResource(if (n.detail?.partsKind == PartsKind.EPISODES) Res.string.episodes_position else Res.string.parts_position, i, c)
}

/** A row's own still when it has one (never replaced by DeArrow), else the item's [itemThumbs]. */
internal fun ownOrItem(own: String?, itemThumbs: List<String>): List<String> = own?.let(::listOf) ?: itemThumbs

/** True when the side panel lists a section's entries: an entry with no parts whose section has 2+ of them. */
internal fun showsEntries(n: NowPlaying): Boolean = partPosition(n) == null && n.entries.size >= 2

@Composable
internal fun EntriesList(n: NowPlaying, progress: Map<String, HistoryEntry>, onPick: (Item) -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier) {
    val itemThumbs = rememberThumbnailCandidates(n.item)
    val playLabel = stringResource(Terms.of(n.item.type).entry.playRes())
    val list = rememberLazyListState()
    // why: opening the tab lands on the entry playing now, not the first one
    LaunchedEffect(Unit) { n.entryIndex?.takeIf { it > 0 }?.let { list.scrollToItem(it) } }
    LazyColumn(modifier, list, contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs)) {
        itemsIndexed(n.entries, key = { _, e -> e.id }) { i, e ->
            val current = i == n.entryIndex
            val done = progress[e.id]
            val fraction = done?.progress?.fraction
            val number = e.entry?.number?.let(::entryNumberText)
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .background(if (current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable(onClickLabel = playLabel, role = Role.Button) { onPick(e) }
                    .semantics { selected = current }
                    .padding(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumbnail(
                    ownOrItem(e.thumbnail, itemThumbs),
                    n.item.type,
                    Modifier.width(Sizes.chapterThumbnail),
                    durationSeconds = e.durationSeconds,
                    progress = fraction.takeIf { done?.finished != true },
                    watched = done?.finished == true,
                    shape = MaterialTheme.shapes.small,
                    itemSource = n.item.source,
                )
                Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                    Text(
                        if (number != null) "$number. ${e.title}" else e.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = if (current) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        n.entriesCursor?.let { cursor ->
            item(key = "more", contentType = "more") {
                // why: coming into view pulls the next page, and again when it lands while the footer is still in view
                val onMoreNow by rememberUpdatedState(onMore)
                DisposableEffect(cursor) {
                    onMoreNow()
                    onDispose {}
                }
                Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) }
            }
        }
    }
}

@Composable
internal fun PartsList(n: NowPlaying, progress: Map<String, PartProgress>, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val itemThumbs = rememberThumbnailCandidates(n.item)
    val playLabel = stringResource(Res.string.a11y_part_play)
    val list = rememberLazyListState()
    // why: opening the tab lands on the part playing now, not the first one
    LaunchedEffect(Unit) { n.partIndex?.takeIf { it > 0 }?.let { list.scrollToItem(it) } }
    LazyColumn(modifier, list, contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs)) {
        itemsIndexed(n.parts, key = { _, p -> p.id }) { i, p ->
            val current = i == n.partIndex
            val done = progress[p.id]
            val fraction = done?.progress(n.item.type)?.fraction
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .background(if (current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable(onClickLabel = playLabel, role = Role.Button) { onPick(i) }
                    .semantics { selected = current }
                    .padding(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumbnail(
                    ownOrItem(p.thumbnail, itemThumbs),
                    n.item.type,
                    Modifier.width(Sizes.chapterThumbnail),
                    durationSeconds = p.durationSeconds,
                    progress = fraction.takeIf { done?.finished != true },
                    watched = done?.finished == true,
                    shape = MaterialTheme.shapes.small,
                    itemSource = n.item.source,
                )
                Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                    Text(
                        "${i + 1}. ${p.title}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = if (current) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
