package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_play_named
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_see_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_see_all_named
import org.jetbrains.compose.resources.stringResource
// why: the parts of a page of Library that is not a list of saved works (docs/ui.md), one look for every type of media that has one

/** The width of a square cover on a shelf. */
internal val ShelfCover = 144.dp

/** The most cards a shelf shows before See all. */
internal const val SHELF_MAX = 20

/** One chip of a page's parts. */
internal class PartChip(val key: String, val label: String, val selected: Boolean, val onClick: () -> Unit)

/** The parts of a page as chips on one line, exactly one of them picked, with what the page does as a whole ([action]) at the line's end. */
@Composable
internal fun PartChips(chips: List<PartChip>, tag: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val margin = LocalGridMargin.current
    val state = rememberLazyListState()
    val picked = chips.indexOfFirst { it.selected }
    // why: See all picks a chip that may be past the edge of a phone
    LaunchedEffect(picked) { if (picked >= 0 && state.layoutInfo.visibleItemsInfo.none { it.index == picked }) state.animateScrollToItem(picked) }
    Row(modifier.fillMaxWidth().padding(end = if (action == null) 0.dp else margin), verticalAlignment = Alignment.CenterVertically) {
        HorizontalScrollFrame(state, Modifier.weight(1f), buttons = false) {
            LazyRow(
                Modifier.selectableGroup().testTag("$tag-parts"),
                state,
                contentPadding = PaddingValues(start = margin, end = if (action == null) margin else Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(chips, key = { it.key }) { c ->
                    FilterChip(
                        c.selected,
                        c.onClick,
                        { Text(c.label) },
                        Modifier.testTag("$tag-part-${c.key}").semantics { role = Role.RadioButton },
                        leadingIcon = if (c.selected) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
                    )
                }
            }
        }
        action?.invoke()
    }
}

/** What a page offers at once: a tap opens the part with it, and the button plays it. */
internal class QuickPick(val key: String, val icon: ImageVector, val title: String, val line: String, val onOpen: () -> Unit, val onPlay: () -> Unit)

/** The [picks] as cards side by side, as many as a pane of this width has room for. */
@Composable
internal fun QuickPicks(picks: List<QuickPick>, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = LocalGridMargin.current)) {
    val columns = (maxWidth / QUICK_MIN).toInt().coerceIn(1, picks.size)
    val playable = maxWidth / columns >= QUICK_ROOMY
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) { picks.take(columns).forEach { QuickCard(it, Modifier.weight(1f), playable) } }
}

/** The narrowest quick card, so a phone shows two. */
private val QUICK_MIN = 160.dp

/** The narrowest quick card with room for its play button. */
private val QUICK_ROOMY = 220.dp

@Composable
private fun QuickCard(pick: QuickPick, modifier: Modifier, playable: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Card(pick.onOpen, modifier.testTag("quick-${pick.key}"), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface)) {
        Row(Modifier.padding(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).background(scheme.primaryContainer, MaterialTheme.shapes.medium), Alignment.Center) { Icon(pick.icon, null, tint = scheme.onPrimaryContainer) }
            Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                Text(pick.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(pick.line, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (playable) IconActionTonal(Icons.Default.PlayArrow, stringResource(Res.string.library_play_named, pick.title), pick.onPlay)
        }
    }
}

@Composable
private fun IconActionTonal(icon: ImageVector, label: String, onClick: () -> Unit) = Tip(label) { FilledTonalIconButton(onClick) { Icon(icon, label) } }

/** A titled row of cards that scrolls to the edges of the pane, with See all where a part of the page lists the rest. The cards leave [cardInset] around their own artwork. */
@Composable
internal fun Shelf(title: String, key: String, onSeeAll: (() -> Unit)?, cardInset: Dp = 0.dp, content: LazyListScope.() -> Unit) = Column(Modifier.testTag("shelf-$key")) {
    val margin = LocalGridMargin.current
    val state = rememberLazyListState()
    ShelfHeader(title, key, onSeeAll)
    HorizontalScrollFrame(state) {
        LazyRow(state = state, contentPadding = PaddingValues(horizontal = margin - cardInset), horizontalArrangement = Arrangement.spacedBy(maxOf(0.dp, Spacing.md - cardInset * 2)), content = content)
    }
}

/** The title over a shelf, with its See all. */
@Composable
internal fun ShelfHeader(title: String, key: String, onSeeAll: (() -> Unit)?) {
    val named = stringResource(Res.string.music_shelf_see_all_named, title)
    SectionHeader(
        title,
        inset = LocalGridMargin.current,
        trailing = onSeeAll?.let { open -> { TextButton(open, Modifier.testTag("see-all-$key").semantics { contentDescription = named }) { Text(stringResource(Res.string.music_shelf_see_all)) } } },
    )
}

/** A card of a page: its [art], square, over its [title] and one [line]. */
@Composable
internal fun CoverCard(title: String, line: String, onClick: () -> Unit, modifier: Modifier = Modifier, art: @Composable (Modifier) -> Unit) = Column(
    modifier.clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onClick).padding(bottom = Spacing.sm).testTag("cover-card"),
) {
    art(Modifier.fillMaxWidth().aspectRatio(CardShape.SQUARE.aspect).clip(MaterialTheme.shapes.large).clearAndSetSemantics {})
    Text(title, Modifier.padding(start = Spacing.xs, end = Spacing.xs, top = Spacing.sm), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(line, Modifier.padding(horizontal = Spacing.xs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** A grid of cards at least [cell] wide, for a part of a page listed whole. */
@Composable
internal fun PartGrid(cell: Dp, content: LazyGridScope.() -> Unit) {
    val state = rememberLazyGridState()
    val margin = LocalGridMargin.current
    ScrollToTopOnReselect(LibraryRoute, state)
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Adaptive(cell),
            Modifier.fillMaxSize(),
            state,
            contentPadding = PaddingValues(start = margin, end = margin, top = Spacing.sm, bottom = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            content = content,
        )
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}
