package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagedList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.MUSIC_SHELF_ROW
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.MusicArtist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.MusicShelf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.MusicShelfContent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiMarked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FeedRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PagedFooter
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonBlock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonLines
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ThumbnailSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberCardText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_artists
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_new_releases
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_new_tracks
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_see_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_see_all_named
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_done
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// why: a square cover wide enough to read a title under it, the size of a shelf card in Metrolist's Home (a layout reference only)
private val COVER = 180.dp

private val ARTIST_AVATAR = 96.dp
private val ARTIST_WIDTH = 112.dp

/** The shelf's title (docs/ui.md). */
internal val MusicShelf.label: StringResource
    get() = when (this) {
        MusicShelf.NEW_RELEASES -> Res.string.music_shelf_new_releases
        MusicShelf.NEW_TRACKS -> Res.string.music_shelf_new_tracks
        MusicShelf.ARTISTS -> Res.string.music_shelf_artists
    }

/** [this] with the cards the content gate hides taken out and the shelves left with none dropped, so no header is drawn over an empty row. */
@Composable
internal fun List<MusicShelfContent>.withoutHiddenCards(): List<MusicShelfContent> {
    val gate = LocalContentGate.current
    return remember(this, gate) {
        mapNotNull { shelf ->
            when (shelf.shelf) {
                MusicShelf.ARTISTS -> {
                    val artists = shelf.artists.mapNotNull { artist ->
                        val items = artist.items.filter { gate.visibility(it) != ContentVisibility.HIDE }
                        if (items.isEmpty()) null else artist.copy(items = items)
                    }
                    if (artists.isEmpty()) null else shelf.copy(artists = artists)
                }

                else -> {
                    val items = shelf.items.filter { gate.visibility(it) != ContentVisibility.HIDE }
                    if (items.isEmpty()) null else shelf.copy(items = items)
                }
            }
        }
    }
}

/**
 * The Music feed's body (docs/ui.md): one shelf after another, each a title with See all (except Artists) over its row.
 * A card's tap goes to [onPlay] like any Feed item's, an artist's tap to [onOpenArtist], and [onSeeAll] narrows the Feed to that shelf's grid.
 * [margin] is where the artwork's edge lands; the end of the shelves asks [pager] for its next page.
 */
@Composable
internal fun MusicShelves(
    shelves: List<MusicShelfContent>,
    statuses: ItemStatuses,
    margin: Dp,
    pager: PagedList,
    onPlay: (PlayItem) -> Unit,
    onSeeAll: (MusicShelf) -> Unit,
    modifier: Modifier = Modifier,
    onOpenArtist: (MusicArtist) -> Unit = {},
) {
    val state = rememberLazyListState()
    // why: tapping Feed again in the navigation bar scrolls the shelves to the top as it does the grid
    ScrollToTopOnReselect(FeedRoute, state)
    Box(modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().testTag("music-shelves"), state, contentPadding = PaddingValues(bottom = Spacing.lg)) {
            items(shelves, key = { it.shelf }, contentType = { "shelf" }) { content ->
                MusicShelfRow(content, statuses, margin, onPlay, onOpenArtist) { onSeeAll(content.shelf) }
            }
            // why: a shelf holds what the pages read so far hold, so the end of the shelves reads on; a page adds to the shelves without
            // pushing the end out of view, so it reads one at a time, or opening Music would read the whole window
            item(key = "more", contentType = "more") { PagedFooter(pager, once = true) }
        }
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun MusicShelfRow(
    content: MusicShelfContent,
    statuses: ItemStatuses,
    margin: Dp,
    onPlay: (PlayItem) -> Unit,
    onOpenArtist: (MusicArtist) -> Unit,
    onSeeAll: () -> Unit,
) {
    val title = stringResource(content.shelf.label)
    val seeAllLabel = stringResource(Res.string.music_shelf_see_all_named, title)
    val trailing: (@Composable () -> Unit)? = if (content.shelf == MusicShelf.ARTISTS) {
        null
    } else {
        {
            TextButton(
                onSeeAll,
                Modifier.testTag("music-see-all/${content.shelf.name}").semantics { contentDescription = seeAllLabel },
            ) { Text(stringResource(Res.string.music_shelf_see_all)) }
        }
    }
    Column(Modifier.testTag("music-shelf/${content.shelf.name}")) {
        SectionHeader(title, inset = margin, trailing = trailing)
        when (content.shelf) {
            MusicShelf.ARTISTS -> ArtistsRow(content.artists, margin, onOpenArtist)
            else -> CardsRow(content.items, statuses, margin, onPlay)
        }
    }
}

@Composable
private fun CardsRow(items: List<ItemRow>, statuses: ItemStatuses, margin: Dp, onPlay: (PlayItem) -> Unit) {
    val rowState = rememberLazyListState()
    HorizontalScrollFrame(rowState) {
        LazyRow(state = rowState, contentPadding = PaddingValues(horizontal = (margin - Spacing.sm).coerceAtLeast(0.dp))) {
            items(items.take(MUSIC_SHELF_ROW), key = { "${it.source}/${it.itemId}" }, contentType = { "card" }) { item ->
                val play = remember(item) { item.toPlayItem() }
                val ui = remember(play, statuses) { statuses.of(play) }
                MusicCard(item, ui) { onPlay(play) }
            }
        }
    }
}

@Composable
private fun ArtistsRow(artists: List<MusicArtist>, margin: Dp, onOpenArtist: (MusicArtist) -> Unit) {
    val rowState = rememberLazyListState()
    HorizontalScrollFrame(rowState) {
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = (margin - Spacing.sm).coerceAtLeast(0.dp)),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            items(artists.take(MUSIC_SHELF_ROW), key = { "${it.source}/${it.creatorId}" }, contentType = { "artist" }) { artist ->
                MusicArtistCard(artist) { onOpenArtist(artist) }
            }
        }
    }
}

/** A followed artist: a round avatar with the name under it, one button named by the artist, opening their channel (docs/ui.md). */
@Composable
internal fun MusicArtistCard(artist: MusicArtist, onClick: () -> Unit) {
    val gate = LocalContentGate.current
    val blurred = remember(artist, gate) {
        artist.items.isNotEmpty() && artist.items.all { gate.visibility(it) == ContentVisibility.BLUR }
    }
    ArtistCard(artist.name, artist.avatar, artist.source, blurred, Modifier.testTag("music-artist/${artist.creatorId}"), onClick)
}

/** Who makes something, as a round avatar with the [name] under it, one button named by it. [blurred] by the content gate, it says neither. */
@Composable
internal fun ArtistCard(name: String, avatar: String?, source: String, blurred: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shown = if (blurred) name.masked() else name
    Column(
        Modifier.width(ARTIST_WIDTH).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick).padding(Spacing.xs)
            .semantics(mergeDescendants = true) { contentDescription = shown }.then(modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // why: an initial or a face would name a blurred artist
        Box(Modifier.size(ARTIST_AVATAR).testTag("music-artist-avatar")) { Avatar(if (blurred) "" else name, avatar.takeUnless { blurred }, ARTIST_AVATAR, source = source) }
        Text(
            shown,
            Modifier.padding(top = Spacing.xs).sfwBlur(blurred),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Measures like [MusicCard]: its 180 dp square cover, two title lines and the artist line. */
@Composable
fun MusicCardSkeleton(modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    Column(modifier.clearAndSetSemantics {}.width(COVER + Spacing.sm * 2).padding(Spacing.sm)) {
        ThumbnailSkeleton(Modifier.width(COVER), MaterialTheme.shapes.medium, CardShape.SQUARE.aspect)
        SkeletonLines(type.titleSmall, Modifier.padding(top = Spacing.xs), 1f, 0.6f)
        SkeletonLines(type.bodySmall, Modifier, 0.5f)
    }
}

/** Measures like [MusicArtistCard]: its 96 dp round avatar and the name line. */
@Composable
fun MusicArtistCardSkeleton(modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    Column(modifier.clearAndSetSemantics {}.width(ARTIST_WIDTH).padding(Spacing.xs), horizontalAlignment = Alignment.CenterHorizontally) {
        SkeletonBlock(Modifier.size(ARTIST_AVATAR).testTag("skeleton-thumb"), CircleShape)
        SkeletonLines(type.bodySmall, Modifier.padding(top = Spacing.xs), 0.65f)
    }
}

/** The Music feed's loading state: a few shelf rows of [MusicCardSkeleton] and [MusicArtistCardSkeleton]. */
@Composable
fun MusicShelvesSkeleton(modifier: Modifier = Modifier) {
    val margin = LocalGridMargin.current
    Column(modifier.testTag("music-shelves-skeleton").clearAndSetSemantics {}.fillMaxSize()) {
        repeat(3) { row ->
            Row(Modifier.fillMaxWidth().padding(start = margin, end = margin, top = Spacing.md, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                SkeletonBlock(Modifier.size(width = 120.dp, height = 24.dp))
                Spacer(Modifier.weight(1f))
                if (row < 2) SkeletonBlock(Modifier.size(width = 48.dp, height = 24.dp))
            }
            LazyRow(
                Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = (margin - Spacing.sm).coerceAtLeast(0.dp)),
                userScrollEnabled = false,
            ) {
                items(4) {
                    if (row == 2) MusicArtistCardSkeleton() else MusicCardSkeleton()
                }
            }
        }
    }
}

/** A shelf's card: the cover as a square, the title and the artist under it; the whole card is one button named by both (docs/ui.md). */
@Composable
internal fun MusicCard(item: ItemRow, ui: MediaItemUi, onClick: () -> Unit) {
    val visibility = rememberVisibility(ui.item)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val candidates = rememberThumbnailCandidates(ui.item)
    val text = rememberCardText(ui.item, item.title)
    val shown = text.title
    val byAi = stringResource(CoreRes.string.ai_text_done).takeIf { text.translated }
    val title = if (blurred) shown.masked() else shown
    val artist = item.creatorName?.let { if (blurred) it.masked() else it }
    val label = listOfNotNull(title, artist, byAi).joinToString(", ")
    Column(
        Modifier.width(COVER + Spacing.sm * 2).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick).padding(Spacing.sm)
            .semantics(mergeDescendants = true) { contentDescription = label }.testTag("music-card"),
    ) {
        Thumbnail(candidates, ContentType.MUSIC, Modifier.width(COVER).testTag("music-card-thumb"), durationSeconds = item.durationSeconds, watched = ui.status.watched, shape = MaterialTheme.shapes.medium, aspect = CardShape.SQUARE.aspect, itemSource = item.source, decorative = true, pinned = ui.pinnedThumbnail, blurred = blurred, typeBadge = false)
        Text(title, Modifier.padding(top = Spacing.xs).sfwBlur(blurred), style = MaterialTheme.typography.titleSmall, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (artist != null) {
            AiMarked(text.translated) { Text(artist, Modifier.sfwBlur(blurred), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
