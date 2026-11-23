package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.core.library.PartProgress
import io.gitlab.marcosfariasdev.tyba.extensionapi.EpisodeRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.PartsKind
import io.gitlab.marcosfariasdev.tyba.ui.Sizes
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import io.gitlab.marcosfariasdev.tyba.ui.Thumbnail
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** (1-based index, count) of the playing part when the item has 2+ parts, else null. */
internal fun partPosition(n: NowPlaying): Pair<Int, Int>? =
    n.partIndex?.takeIf { n.parts.size >= 2 }?.let { it + 1 to n.parts.size }

/** "Part 3 of 12" / "Episode 3 of 12". */
@Composable
internal fun partLabel(n: NowPlaying): String? = partPosition(n)?.let { (i, c) ->
    stringResource(if (n.detail?.partsKind == PartsKind.EPISODES) Res.string.episodes_position else Res.string.parts_position, i, c)
}

/** True when the side panel lists a season's episodes: an episode with no parts whose season has 2+ of them. */
internal fun showsEpisodes(n: NowPlaying): Boolean = partPosition(n) == null && n.episodes.size >= 2

/** 5 for 5.0, 12.5 for a special. */
internal fun episodeNumberText(number: Double): String = if (number % 1.0 == 0.0) number.toLong().toString() else number.toString()

/** "S2 E5" from what the ref knows, or null when it knows neither. */
@Composable
internal fun episodeCode(ref: EpisodeRef): String? {
    val season = ref.season
    val number = ref.number?.let(::episodeNumberText)
    return when {
        season != null && number != null -> stringResource(Res.string.player_episode_code, season, number)
        season != null -> stringResource(Res.string.player_episode_season, season)
        number != null -> stringResource(Res.string.player_episode_number, number)
        else -> null
    }
}

/** "Series title · S2 E5" for a playing episode, else null. */
@Composable
internal fun episodeLabel(n: NowPlaying): String? {
    val ref = n.episodeRef ?: return null
    return listOfNotNull(ref.seriesTitle.takeIf { it.isNotBlank() }, episodeCode(ref)).joinToString(" · ").ifEmpty { null }
}

@Composable
internal fun EpisodesList(n: NowPlaying, progress: Map<String, HistoryEntry>, onPick: (Item) -> Unit, modifier: Modifier) {
    val playLabel = stringResource(Res.string.a11y_episode_play)
    val list = rememberLazyListState()
    // why: opening the tab lands on the episode playing now, not the first one
    LaunchedEffect(Unit) { n.episodeIndex?.takeIf { it > 0 }?.let { list.scrollToItem(it) } }
    LazyColumn(modifier, list, contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs)) {
        itemsIndexed(n.episodes, key = { _, e -> e.id }) { i, e ->
            val current = i == n.episodeIndex
            val done = progress[e.id]
            val fraction = done?.durationMillis?.takeIf { it > 0 }?.let { (done.positionMillis.toFloat() / it).coerceIn(0f, 1f) }
            val number = e.episode?.number?.let(::episodeNumberText)
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .background(if (current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable(onClickLabel = playLabel, role = Role.Button) { onPick(e) }
                    .semantics { selected = current }
                    .padding(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumbnail(
                    e.thumbnail ?: n.item.thumbnail, ContentType.VIDEO, Modifier.width(Sizes.chapterThumbnail),
                    durationSeconds = e.durationSeconds, progress = fraction.takeIf { done?.finished != true },
                    watched = done?.finished == true, shape = MaterialTheme.shapes.small,
                )
                Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                    Text(
                        if (number != null) "$number. ${e.title}" else e.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (current) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
internal fun PartsList(n: NowPlaying, progress: Map<String, PartProgress>, onPick: (Int) -> Unit, modifier: Modifier) {
    val playLabel = stringResource(Res.string.a11y_part_play)
    val list = rememberLazyListState()
    // why: opening the tab lands on the part playing now, not the first one
    LaunchedEffect(Unit) { n.partIndex?.takeIf { it > 0 }?.let { list.scrollToItem(it) } }
    LazyColumn(modifier, list, contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs)) {
        itemsIndexed(n.parts, key = { _, p -> p.id }) { i, p ->
            val current = i == n.partIndex
            val done = progress[p.id]
            val fraction = done?.durationMillis?.takeIf { it > 0 }?.let { (done.positionMillis.toFloat() / it).coerceIn(0f, 1f) }
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .background(if (current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable(onClickLabel = playLabel, role = Role.Button) { onPick(i) }
                    .semantics { selected = current }
                    .padding(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumbnail(
                    p.thumbnail ?: n.item.thumbnail, ContentType.VIDEO, Modifier.width(Sizes.chapterThumbnail),
                    durationSeconds = p.durationSeconds, progress = fraction.takeIf { done?.finished != true },
                    watched = done?.finished == true, shape = MaterialTheme.shapes.small,
                )
                Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                    Text(
                        "${i + 1}. ${p.title}", style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (current) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
