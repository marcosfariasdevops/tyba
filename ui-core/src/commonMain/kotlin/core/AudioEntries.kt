package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionPage
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_loading_named
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_pause_named
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_play_named
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_time_left
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entry_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import org.jetbrains.compose.resources.stringResource

// why: docs/ui.md, what is listened to is a filled row with a play button of its own: a podcast's episodes, an album's tracks and the parts of an audiobook

private val AUDIO_HEIGHT = 72.dp
private val AUDIO_PROGRESS = 180.dp
private val MARK = 16.dp
private const val LIT_TRACK = 0.24f

/** Whether [entries] have pictures of their own: one cover repeated on every row, or the work's [poster], tells nothing apart. */
internal fun ownArt(entries: List<PlayItem>, poster: String?): Boolean = (entries.mapNotNull { it.thumbnail }.toSet() - setOfNotNull(poster)).size > 1

/** There is a list to search and order: more than one entry, or one the tools have already narrowed. */
internal val SeriesBody.hasListTools: Boolean get() = searchable && ((page?.items?.size ?: 0) > 1 || tools.open || tools.view.changes)

/** What stands over the entries: their heading where no tab names them ([named]) and the bar has the tools ([barTools]), the filters, the search while it is open, and how much of a long list they cover. */
internal fun LazyGridScope.audioTools(b: SeriesBody, layout: GridLayout, barTools: Boolean, named: Boolean) {
    val headed = barTools && named
    if (headed) {
        item(key = "entries-head", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
            Text(stringResource(b.terms.entry.titleRes()), Modifier.padding(horizontal = layout.inset, vertical = Spacing.xs).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
    }
    // why: a list right under its tabs would touch their line
    if (!headed && !b.hasListTools) item(key = "entries-top", span = { GridItemSpan(maxLineSpan) }, contentType = "space") { Spacer(Modifier.height(Spacing.sm)) }
    if (!b.hasListTools) return
    val section = b.section ?: return
    val page = b.page ?: return
    item(key = "entry-chips", span = { GridItemSpan(maxLineSpan) }, contentType = "tools") {
        // why: an icon button's glyph, not its touch target, ends at the margin
        Row(Modifier.fillMaxWidth().padding(start = layout.inset, end = if (barTools) layout.inset else (layout.inset - Spacing.md).coerceAtLeast(0.dp), top = if (headed) 0.dp else Spacing.sm)) {
            EntryChips(b, emptyList(), Modifier.weight(1f))
            if (!barTools) EntryListTools(b) {}
        }
    }
    if (b.tools.open) item(key = "volume-tools", span = { GridItemSpan(maxLineSpan) }, contentType = "tools") { EntryToolsPanel(b, emptyList(), layout.inset, filters = false) }
    // why: a changed list has no footer to page it on, and one whose page failed stops there, so it says that it stops at what is loaded
    if (page.partial && (b.tools.view.changes || page.error != null || section.id in b.loadingRest)) {
        item(key = "part-loaded", span = { GridItemSpan(maxLineSpan) }, contentType = "note") {
            PartLoadedNote(entryCountText(b.terms.entry, page.items.size), section.id in b.loadingRest, layout.inset) { b.rest(section.id) }
        }
    }
}

/** The loaded entries of [page] as rows, one column at every width: tracks, episodes or the parts of a book (docs/ui.md). */
internal fun LazyGridScope.audioEntries(b: SeriesBody, page: SectionPage, layout: GridLayout, open: (PlayItem) -> Unit) {
    val published = page.walk.items.associate { it.id to it.publishedAtMillis }
    val art = ownArt(page.items, b.info?.series?.poster)
    val entries = b.listed
    if (entries.isEmpty()) return item(key = "no-match", span = { GridItemSpan(maxLineSpan) }) { NoEntryMatches(b.tools) }
    items(entries, key = { it.itemId }, span = { GridItemSpan(maxLineSpan) }, contentType = { "entry" }) { AudioEntryRow(b, page, it, published[it.itemId], art, layout, open) }
}

/** "25 min left": what is still to hear of an entry begun, or where it is while its length is not known; null for one not begun. */
@Composable
private fun timeLeft(seen: HistoryEntry?, lengthSeconds: Long?): String? {
    if (seen == null || seen.positionMillis <= 0) return null
    val length = seen.durationMillis?.takeIf { it > 0 } ?: lengthSeconds?.takeIf { it > 0 }?.let { it * 1000 } ?: return timePosition(seen)
    return stringResource(CoreRes.string.entry_time_left, watchTime((length - seen.positionMillis).coerceAtLeast(MINUTE)))
}

private const val MINUTE = 60_000L

/** How long an entry is, in minutes; a track, and what is shorter than a minute, to the second. */
@Composable
private fun lengthText(play: PlayItem): String? {
    val seconds = play.durationSeconds?.takeIf { it > 0 } ?: return null
    return if (play.type == ContentType.MUSIC || seconds < 60) duration(seconds) else watchTime(seconds * 1000)
}

/**
 * An entry to listen to: its play button, which pauses it while it plays, its title over what is new, its place in the work, its date and its length, or what is left of
 * one begun, and its menu. A wide page has room for how far it is and its download. The one playing, or else the one the page goes on with, is lit.
 */
@Composable
private fun AudioEntryRow(b: SeriesBody, page: SectionPage, play: PlayItem, publishedAtMillis: Long?, art: Boolean, layout: GridLayout, open: (PlayItem) -> Unit) {
    val ui = b.ui(play)
    val item = ui.item
    val visibility = rememberVisibility(item)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val title = rememberCardTitle(item, rememberBranded(item).title)
    val e = RowItem(play, ui, b.items.menu, if (blurred) title.masked() else title, blurred, { open(play) }, new = play.itemId in b.pending)
    val playing = LocalPlayingNow.current
    val held = playing.holds(play)
    val heard = ui.status.watched || b.progress[play.itemId]?.finished == true
    val seen = b.progress[play.itemId].takeUnless { heard }
    val left = timeLeft(seen, play.durationSeconds)
    // why: the player's own entry is the one being heard; the page's place counts only while the player has none of its entries
    val current = held || (left != null && b.continuing == play.itemId && page.items.none(playing::holds))
    // why: the header names who made the whole; a row names only someone else, as on a compilation
    val artist = play.creatorName?.takeIf { it != b.info?.series?.creator?.name }
    val place = listOfNotNull(artist, left, play.entry?.let { entryLabel(b.terms, null, it.number) }, publishedAtMillis?.let { relativeTime(it) })
    val new = stringResource(CoreRes.string.series_entry_new).takeIf { e.new }
    val shown = (listOfNotNull(new) + place + listOfNotNull(lengthText(play).takeIf { left == null })).joinToString(" · ")
    val scheme = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalContentColor provides if (current) scheme.onSecondaryContainer else scheme.onSurface) {
        EntrySurface(
            e,
            e.title,
            // why: the row says that it is new, and its length, to a screen reader itself
            place.joinToString(" · ").ifEmpty { null },
            MaterialTheme.shapes.large,
            if (current) scheme.secondaryContainer else scheme.surfaceContainer,
            Modifier.padding(horizontal = layout.inset, vertical = Spacing.xs).fillMaxWidth().testTag(if (current) "audio-current" else "audio-row"),
        ) { menu, openMenu ->
            Row(Modifier.heightIn(min = AUDIO_HEIGHT).padding(start = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                AudioPlayButton(if (blurred) stringResource(CoreRes.string.sfw_blurred) else e.title, playing.state.takeIf { held } ?: PlayingState.PAUSED, lit = current, enabled = play.unavailable == null) { playing.press(play, open) }
                if (art) AudioPicture(e)
                Column(Modifier.weight(1f).padding(start = Spacing.lg, top = Spacing.sm, bottom = Spacing.sm)) {
                    EntryTitle(
                        e,
                        e.title,
                        if (heard && !current) scheme.onSurfaceVariant else LocalContentColor.current,
                        style = if (layout.wide) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        if (heard) Mark(Icons.Default.Check)
                        // why: a phone's row has no room for the download, whose button is in the menu, but still says that it is there
                        if (!layout.wide) downloadMark(e)?.let { Mark(it) }
                        Text(
                            if (blurred) shown.masked() else shown,
                            Modifier.clearAndSetSemantics {}.sfwBlur(blurred),
                            color = if (e.new && !current) scheme.tertiary else quietTone(),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    EntryStatusLine(play)
                }
                if (layout.wide) {
                    seen?.progress?.fraction?.let {
                        LinearProgressIndicator(
                            { it },
                            Modifier.padding(horizontal = Spacing.lg).width((layout.width / 4).coerceAtMost(AUDIO_PROGRESS)).clearAndSetSemantics {}.testTag("audio-progress"),
                            color = if (current) litAccent() else ProgressIndicatorDefaults.linearColor,
                            // why: the usual track is the lit row's own colour
                            trackColor = if (current) LocalContentColor.current.copy(alpha = LIT_TRACK) else ProgressIndicatorDefaults.linearTrackColor,
                        )
                    }
                    DownloadMark(e)
                }
                Box {
                    IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), openMenu, tint = quietTone())
                    menu()
                }
            }
        }
    }
}

/** Plays the entry called [title], or pauses it while it plays; says that it loads where the player is still at that. */
@Composable
private fun AudioPlayButton(title: String, state: PlayingState, lit: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val onAccent = if (litAccent() == scheme.primary) scheme.onPrimary else scheme.secondaryContainer
    val label = stringResource(
        when (state) {
            PlayingState.LOADING -> CoreRes.string.entry_loading_named
            PlayingState.PLAYING -> CoreRes.string.entry_pause_named
            PlayingState.PAUSED, PlayingState.FAILED -> CoreRes.string.entry_play_named
        },
        title,
    )
    Tip(label) {
        FilledIconButton(
            onClick,
            Modifier.size(Sizes.touchTarget).testTag("audio-play"),
            enabled = enabled,
            colors = IconButtonDefaults.filledIconButtonColors(if (lit) litAccent() else scheme.surfaceContainerHighest, if (lit) onAccent else scheme.onSurface),
        ) {
            if (state == PlayingState.LOADING) {
                LoadingIndicator(Modifier.size(24.dp).semantics { contentDescription = label }, color = LocalContentColor.current)
            } else {
                Icon(if (state == PlayingState.PLAYING) Icons.Default.Pause else Icons.Default.PlayArrow, label)
            }
        }
    }
}

/** An entry's own picture, where each has one. */
@Composable
private fun AudioPicture(e: RowItem) = Thumbnail(
    rememberThumbnailCandidates(e.ui.item, CardShape.SQUARE), e.ui.item.type, Modifier.padding(start = Spacing.md).width(Sizes.touchTarget).testTag("row-thumb"), shape = MaterialTheme.shapes.small, aspect = CardShape.SQUARE.aspect,
    itemSource = e.ui.item.source, decorative = true, pinned = e.ui.pinnedThumbnail, blurred = e.blurred, typeBadge = false,
)

private fun downloadMark(e: RowItem): ImageVector? = when {
    e.ui.status.downloaded -> Icons.Default.DownloadDone
    e.ui.status.downloading -> Icons.Default.Downloading
    else -> null
}

// why: the row says the state itself, so the mark has no name of its own to say twice
@Composable
private fun Mark(icon: ImageVector) = Icon(icon, null, Modifier.size(MARK), tint = quietTone())

/** Measures like an [AudioEntryRow]. */
@Composable
internal fun AudioRowSkeleton(inset: Dp) = Row(
    Modifier.fillMaxWidth().padding(horizontal = inset, vertical = Spacing.xs).testTag("audio-skeleton").clearAndSetSemantics {}.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer).heightIn(min = AUDIO_HEIGHT).padding(horizontal = Spacing.md),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(Sizes.touchTarget).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape))
    Column(Modifier.weight(1f).padding(start = Spacing.lg)) {
        SkeletonLines(MaterialTheme.typography.titleSmall, Modifier, 0.6f)
        SkeletonLines(MaterialTheme.typography.bodySmall, Modifier, 0.4f)
    }
}
