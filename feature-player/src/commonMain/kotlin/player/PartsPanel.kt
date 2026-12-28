package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.bookPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ProgressLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.begunFraction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryNumberText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playRes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playingMasked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.remainingMillis
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.timeLeftText
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.chapters_position
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.episodes_position
import io.gitlab.marcosfariasdev.tyba.uicore.resources.parts_position
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import org.jetbrains.compose.resources.stringResource

/** [title] with its entry's [number] before it ("2. Low water"), unless it starts with that number already. */
fun numberedTitle(number: Double?, title: String): String {
    val text = number?.let(::entryNumberText) ?: return title
    val said = title.startsWith(text) && title.getOrNull(text.length)?.isDigit() != true
    return if (said) title else "$text. $title"
}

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
fun EntriesList(
    n: NowPlaying,
    progress: Map<String, HistoryEntry>,
    onPick: (Item) -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: Dp = Sizes.rowThumbnail,
    menu: ItemMenuEvents? = null,
) {
    val list = rememberLazyListState()
    // why: opening the tab lands on the entry playing now, not the first one
    LaunchedEffect(Unit) { n.entryIndex?.takeIf { it > 0 }?.let { list.scrollToItem(it) } }
    LazyColumn(modifier, list, contentPadding = PanelPadding) {
        itemsIndexed(n.entries, key = { _, e -> e.id }) { i, e -> EntryRow(n, e, progress[e.id], { onPick(e) }, thumbnail, current = i == n.entryIndex, menu = menu) }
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
    thumbnail: Dp = Sizes.rowThumbnail,
) {
    val list = rememberLazyListState()
    // why: opening the tab lands on the part playing now, not the first one
    LaunchedEffect(Unit) { n.partIndex?.takeIf { it > 0 }?.let { list.scrollToItem(it) } }
    LazyColumn(modifier, list, contentPadding = PanelPadding) {
        if (n.item.type == ContentType.AUDIOBOOK) item(key = "book", contentType = "book") { BookProgress(n, positionMillis) }
        itemsIndexed(n.parts, key = { _, p -> p.id }) { i, p -> PartRow(n, i, progress[p.id], { onPick(i) }, thumbnail, onHeard?.let { heard -> { heard(i, it) } }) }
    }
}

private val PanelPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs)

/**
 * An entry of the section playing: its number and title, its section, and with [menu] what can be done with it. The one playing ([current]) is masked when the
 * mini player masks it ([playingMasked]), and any other by its own rating.
 */
@Composable
internal fun EntryRow(n: NowPlaying, e: Item, done: HistoryEntry?, onPick: () -> Unit, thumbnail: Dp, current: Boolean = false, menu: ItemMenuEvents? = null) {
    val terms = Terms.of(n.item.type)
    val play = remember(e, n.item) { e.toPlayItem(n.item.source, n.item.sourceId) }
    val masked = rememberVisibility(play) != ContentVisibility.SHOW || (current && playingMasked(n))
    PanelRow(
        numberedTitle(e.entry?.number, e.title),
        e.entry?.section?.let { sectionName(terms.section, it) },
        ownOrItem(e.thumbnail, rememberThumbnailCandidates(n.item)),
        n.item,
        stringResource(terms.entry.playRes()),
        onPick,
        thumbnail,
        e.durationSeconds,
        done?.progress?.fraction,
        done?.finished == true,
        current,
        masked,
    ) {
        if (menu != null) RowMenu(play, menu, if (current) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, masked)
    }
}

/** Part [i] of the item playing; [onHeard] marks an audiobook's chapter heard or not. */
@Composable
internal fun PartRow(n: NowPlaying, i: Int, done: PartProgress?, onPick: () -> Unit, thumbnail: Dp, onHeard: ((Boolean) -> Unit)? = null) {
    val p = n.parts[i]
    PanelRow(
        "${i + 1}. ${p.title}",
        null,
        ownOrItem(p.thumbnail, rememberThumbnailCandidates(n.item)),
        n.item,
        stringResource(if (n.item.type == ContentType.AUDIOBOOK) PlayerRes.string.a11y_chapter_play else PlayerRes.string.a11y_part_play),
        onPick,
        thumbnail,
        p.durationSeconds,
        done?.progress(n.item.type)?.fraction,
        done?.finished == true,
        i == n.partIndex,
        masked = false,
    ) {
        if (onHeard != null) HeardToggle(done?.finished == true, onHeard)
    }
}

/** A row of the player's panel: the artwork, the title level with its top and [meta] with its foot, then [trailing]; [masked] draws neither the artwork nor the title readable. */
@Composable
private fun PanelRow(
    title: String,
    meta: String?,
    thumbnails: List<String>,
    item: PlayItem,
    clickLabel: String,
    onClick: () -> Unit,
    thumbnail: Dp,
    durationSeconds: Long?,
    progress: Float?,
    watched: Boolean,
    current: Boolean,
    masked: Boolean,
    trailing: @Composable () -> Unit,
) {
    val content = if (current) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
    val fraction = begunFraction(progress, watched)
    val hidden = stringResource(CoreRes.string.sfw_blurred)
    val left = remainingMillis(item.type, durationSeconds, fraction)?.let { timeLeftText(it) }
    val line = listOfNotNull(left, meta).joinToString(" · ").ifEmpty { null }
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .background(if (current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
            .semantics { selected = current }
            .padding(start = Spacing.sm, top = ROW_GAP / 2, bottom = ROW_GAP / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumbnail(
            thumbnails,
            item.type,
            Modifier.width(thumbnail),
            durationSeconds = durationSeconds,
            watched = watched,
            shape = MaterialTheme.shapes.small,
            itemSource = item.source,
            blurred = masked,
        )
        Column(
            Modifier.weight(1f).heightIn(min = thumbnail * 9f / 16f).padding(start = Spacing.md, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm),
            if (line == null && fraction == null) Arrangement.Center else Arrangement.SpaceBetween,
        ) {
            Text(
                if (masked) title.masked() else title,
                if (masked) Modifier.clearAndSetSemantics { contentDescription = hidden }.sfwBlur(true) else Modifier,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = content,
            )
            CompositionLocalProvider(LocalContentColor provides content) {
                if (line == null) {
                    ProgressLine(fraction)
                } else {
                    ProgressLine(fraction) { Text(line, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (current) content else MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        trailing()
    }
}

private val ROW_GAP = 12.dp

@Composable
private fun RowMenu(item: PlayItem, menu: ItemMenuEvents, tint: Color, blurred: Boolean) = Box {
    var open by remember { mutableStateOf(false) }
    IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), { open = true }, tint = tint)
    ItemMenu(open, { open = false }, item, menu, blurred = blurred)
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
