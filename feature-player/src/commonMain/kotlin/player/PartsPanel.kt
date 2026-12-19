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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PartsKind
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.a11y_chapter_play
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.a11y_part_play
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audiobook_left
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audiobook_mark_heard
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audiobook_mark_unheard
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.bookPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryNumberText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playRes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.chapters_position
import io.gitlab.marcosfariasdev.tyba.uicore.resources.episodes_position
import io.gitlab.marcosfariasdev.tyba.uicore.resources.parts_position
import org.jetbrains.compose.resources.stringResource

/** (1-based index, count) of the playing part when the item has 2+ parts, else null. */
fun partPosition(n: NowPlaying): Pair<Int, Int>? = n.partIndex?.takeIf { n.parts.size >= 2 }?.let { it + 1 to n.parts.size }

/** "Part 3 of 12" / "Episode 3 of 12" / "Chapter 3 of 12" (an audiobook, docs/library.md). */
@Composable
fun partLabel(n: NowPlaying): String? = partPosition(n)?.let { (i, c) ->
    val res = when {
        n.item.type == ContentType.AUDIOBOOK -> CoreRes.string.chapters_position
        n.detail?.partsKind == PartsKind.EPISODES -> CoreRes.string.episodes_position
        else -> CoreRes.string.parts_position
    }
    stringResource(res, i, c)
}

/** An audiobook's place in the whole book, above its chapters (docs/library.md): a bar over the sum of the chapters and the time left. Nothing when a chapter has no length. */
@Composable
fun BookProgress(n: NowPlaying, positionMillis: Long, modifier: Modifier = Modifier) {
    val place = n.partIndex?.let { bookPlace(n.parts, it, positionMillis) } ?: return
    Column(modifier.fillMaxWidth().testTag("book-progress").padding(horizontal = Spacing.md, vertical = Spacing.sm)) {
        LinearProgressIndicator({ place.fraction }, Modifier.fillMaxWidth())
        Text(
            stringResource(PlayerRes.string.audiobook_left, formatTime(place.remainingMillis)),
            Modifier.padding(top = Spacing.xs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A row's own still when it has one (never replaced by DeArrow), else the item's [itemThumbs]. */
fun ownOrItem(own: String?, itemThumbs: List<String>): List<String> = own?.let(::listOf) ?: itemThumbs

/** True when the side panel lists a section's entries: an entry with no parts whose section has 2+ of them. */
fun showsEntries(n: NowPlaying): Boolean = partPosition(n) == null && n.entries.size >= 2

@Composable
fun EntriesList(n: NowPlaying, progress: Map<String, HistoryEntry>, onPick: (Item) -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier) {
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
fun PartsList(
    n: NowPlaying,
    progress: Map<String, PartProgress>,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    positionMillis: Long = 0,
    onHeard: ((Int, Boolean) -> Unit)? = null,
) {
    val itemThumbs = rememberThumbnailCandidates(n.item)
    val audiobook = n.item.type == ContentType.AUDIOBOOK
    val playLabel = stringResource(if (audiobook) PlayerRes.string.a11y_chapter_play else PlayerRes.string.a11y_part_play)
    val list = rememberLazyListState()
    // why: opening the tab lands on the part playing now, not the first one
    LaunchedEffect(Unit) { n.partIndex?.takeIf { it > 0 }?.let { list.scrollToItem(it) } }
    LazyColumn(modifier, list, contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs)) {
        if (audiobook) item(key = "book", contentType = "book") { BookProgress(n, positionMillis) }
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
                if (onHeard != null) HeardToggle(done?.finished == true) { onHeard(i, it) }
            }
        }
    }
}

/** Marks a chapter heard or not heard (docs/library.md): a filled check while heard. */
@Composable
private fun HeardToggle(heard: Boolean, onChange: (Boolean) -> Unit) {
    val label = stringResource(if (heard) PlayerRes.string.audiobook_mark_unheard else PlayerRes.string.audiobook_mark_heard)
    Tip(label) {
        IconToggleButton(heard, onChange, Modifier.testTag("chapter-heard")) {
            Icon(if (heard) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle, label)
        }
    }
}
