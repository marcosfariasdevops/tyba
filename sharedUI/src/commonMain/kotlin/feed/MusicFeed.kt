package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.MUSIC_SHELF_ROW
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.MusicShelf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.MusicShelfContent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Routes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberCardTitle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_continue_listening
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_more_from_artists
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_new_releases
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_see_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_see_all_named
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// why: a square cover wide enough to read a title under it, the size of a shelf card in Metrolist's Home (a layout reference only)
private val COVER = 148.dp

/** The shelf's title (docs/ui.md). */
internal val MusicShelf.label: StringResource
    get() = when (this) {
        MusicShelf.NEW_RELEASES -> Res.string.music_shelf_new_releases
        MusicShelf.CONTINUE_LISTENING -> Res.string.music_shelf_continue_listening
        MusicShelf.MORE_FROM_ARTISTS -> Res.string.music_shelf_more_from_artists
    }

/** [this] with the cards the content gate hides taken out and the shelves left with none dropped, so no header is drawn over an empty row. */
@Composable
internal fun List<MusicShelfContent>.withoutHiddenCards(): List<MusicShelfContent> {
    val gate = LocalContentGate.current
    return remember(this, gate) { mapNotNull { s -> s.items.filter { gate.shows(it.source, it.contentRating) }.takeIf { it.isNotEmpty() }?.let { s.copy(items = it) } } }
}

/**
 * The Music feed's body (docs/ui.md): one shelf after another, each a title with See all over a row of square cover cards that scrolls sideways.
 * A card's tap goes to [onPlay] like any Feed item's; [onSeeAll] narrows the Feed to that shelf's grid. [margin] is where the artwork's edge lands.
 */
@Composable
internal fun MusicShelves(shelves: List<MusicShelfContent>, statuses: ItemStatuses, margin: Dp, onPlay: (PlayItem) -> Unit, onSeeAll: (MusicShelf) -> Unit, modifier: Modifier = Modifier) {
    val state = rememberLazyListState()
    // why: tapping Feed again in the navigation bar scrolls the shelves to the top as it does the grid
    ScrollToTopOnReselect(Routes.FEED, state)
    Box(modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().testTag("music-shelves"), state, contentPadding = PaddingValues(bottom = Spacing.lg)) {
            items(shelves, key = { it.shelf }, contentType = { "shelf" }) { content -> MusicShelfRow(content, statuses, margin, onPlay) { onSeeAll(content.shelf) } }
        }
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun MusicShelfRow(content: MusicShelfContent, statuses: ItemStatuses, margin: Dp, onPlay: (PlayItem) -> Unit, onSeeAll: () -> Unit) {
    val title = stringResource(content.shelf.label)
    val seeAllLabel = stringResource(Res.string.music_shelf_see_all_named, title)
    val rowState = rememberLazyListState()
    Column(Modifier.testTag("music-shelf/${content.shelf.name}")) {
        SectionHeader(
            title,
            inset = margin,
            trailing = {
                TextButton(onSeeAll, Modifier.testTag("music-see-all/${content.shelf.name}").semantics { contentDescription = seeAllLabel }) { Text(stringResource(Res.string.music_shelf_see_all)) }
            },
        )
        HorizontalScrollFrame(rowState) {
            LazyRow(state = rowState, contentPadding = PaddingValues(horizontal = (margin - Spacing.sm).coerceAtLeast(0.dp))) {
                items(content.items.take(MUSIC_SHELF_ROW), key = { "${it.source}/${it.itemId}" }, contentType = { "card" }) { item ->
                    val play = remember(item) { item.toPlayItem() }
                    val ui = remember(play, statuses) { statuses.of(play) }
                    MusicCard(item, ui) { onPlay(play) }
                }
            }
        }
    }
}

/** A shelf's card: the cover as a square, the title and the artist under it; the whole card is one button named by both (docs/ui.md). */
@Composable
private fun MusicCard(item: ItemRow, ui: MediaItemUi, onClick: () -> Unit) {
    val visibility = rememberVisibility(ui.item)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val candidates = rememberThumbnailCandidates(ui.item)
    val shown = rememberCardTitle(ui.item, item.title)
    val title = if (blurred) shown.masked() else shown
    val artist = item.creatorName?.let { if (blurred) it.masked() else it }
    val label = listOfNotNull(title, artist).joinToString(", ")
    Column(
        Modifier.width(COVER + Spacing.sm * 2).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick).padding(Spacing.sm)
            .semantics(mergeDescendants = true) { contentDescription = label }.testTag("music-card"),
    ) {
        Thumbnail(candidates, ContentType.MUSIC, Modifier.width(COVER), durationSeconds = item.durationSeconds, watched = ui.status.watched, shape = MaterialTheme.shapes.medium, aspect = 1f, itemSource = item.source, decorative = true, pinned = ui.pinnedThumbnail, blurred = blurred, typeBadge = false)
        Text(title, Modifier.padding(top = Spacing.xs).sfwBlur(blurred), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (artist != null) {
            Text(artist, Modifier.sfwBlur(blurred), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
