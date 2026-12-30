package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.columnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.ComicWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.seriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiMark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonBlock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonLines
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ThumbnailSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryNumberText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.hoverTone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberWorkText
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comics_all_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comics_continue_plain
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comics_continue_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comics_continue_spoken_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comics_continue_spoken_volume
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comics_new_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comics_work_open
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.CoverStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.cardProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.unlessUnread
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The grid of the Comics feed (docs/ui.md): the fixed columns [LayoutScreen.FEED_COMICS] fits in [width], in the window's own margin. */
@Composable
@ReadOnlyComposable
internal fun comicsGridLayout(density: FeedDensity, width: Dp): GridLayout {
    val compact = LocalCompactWindow.current
    return GridLayout(density, width, margin = LocalGridMargin.current, fixedColumns = LayoutScreen.FEED_COMICS.columnsFor(density, width.value.toInt(), compact), compactWindow = compact)
}

/** Opens [work]: its followed series' or channel's page, or the series its newest chapter names when the subscription row is gone. */
internal fun Navigator.openWork(work: ComicWork, subscription: Subscription?) {
    val entry = work.newest.entry
    when {
        subscription != null -> openSubscription(subscription)
        entry != null -> openSeries(SeriesRoute(work.key.source, entry.seriesId, entry.seriesTitle, work.cover))
        else -> openChannel(ChannelRoute(work.key.source, work.key.creatorId, work.name, work.cover))
    }
}

/** The grid key of a work's card, apart from the keys of chapters so a switch to the list never reuses a card's state. */
internal fun comicWorkKey(work: ComicWork): String = "work/${work.key.source}/${work.key.creatorId}"

/**
 * The channels whose items the grid's visible [keys] stand for: a chapter row's key ("source/itemId") names its item in [items], a work card's key
 * ([comicWorkKey]) names its work in [works], so the titles reload (docs/library.md) follows the Comics cards as it does the rows.
 */
internal fun onScreenChannels(keys: Set<Any?>, items: List<FeedItem>, works: List<ComicWork>): List<SubKey> = (items.filter { "${it.source}/${it.itemId}" in keys }.map { SubKey(it.source, it.creatorId) } + works.filter { comicWorkKey(it) in keys }.map { it.key }).distinct()

/** [works] as cover cards in a grid, each saying where the person is in it when [saved] holds its series: a tap on the cover or name goes to [onOpen], the Continue button hands its chapter to [onContinue]. */
internal fun LazyGridScope.comicWorkCards(works: List<ComicWork>, saved: Map<SubKey, TrackedWork>, onOpen: (ComicWork) -> Unit, onContinue: (FeedItem) -> Unit) {
    items(works, key = ::comicWorkKey, contentType = { "work" }) { work ->
        val series = SubKey(work.key.source, work.newest.entry?.seriesId ?: work.key.creatorId)
        ComicWorkCard(work, saved[series], { onOpen(work) }, onContinue)
    }
}

/** Measures like [ComicWorkCard]: a 2:3 cover with its badge area, a two-line title and the Continue button block. */
@Composable
fun ComicWorkCardSkeleton(modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    val shape = MaterialTheme.shapes.largeIncreased
    val interaction = remember { MutableInteractionSource() }
    Column(modifier.testTag("comic-work-skeleton").clip(shape).contrastOutline(shape).background(hoverTone(interaction)).clearAndSetSemantics {}.padding(Spacing.sm)) {
        Box {
            ThumbnailSkeleton(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, CardShape.PORTRAIT.aspect)
            SkeletonBlock(Modifier.align(Alignment.TopEnd).padding(Spacing.sm).size(width = 28.dp, height = 20.dp))
        }
        SkeletonLines(type.titleSmall, Modifier.padding(top = Spacing.sm), 1f, 0.6f)
        SkeletonBlock(Modifier.fillMaxWidth().padding(top = Spacing.sm).height(40.dp), CircleShape)
    }
}

/**
 * One followed work with recent chapters (docs/ui.md): its poster with the unread count badge and, for a saved work, its list and progress, its name, and a Continue button naming the first unread
 * chapter; once every one is read, a line saying so takes the button's place and the badge goes. The poster and name open the work; the button is a sibling of that target, so a screen reader reaches both. The gate blurs the cover and
 * masks the name where it blurs the chapters.
 */
@Composable
internal fun ComicWorkCard(work: ComicWork, saved: TrackedWork?, onOpen: () -> Unit, onContinue: (FeedItem) -> Unit, modifier: Modifier = Modifier) {
    val chapter = work.next ?: work.newest
    val visibility = LocalContentGate.current.visibility(chapter)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val name = rememberWorkText(work.key.source, work.newest.entry?.seriesId ?: work.key.creatorId, work.name, work.newest.seriesInfo(work.cover), visible = !blurred)
    val title = if (blurred) name.title.masked() else name.title
    val shape = MaterialTheme.shapes.largeIncreased
    val interaction = remember { MutableInteractionSource() }
    val tag = "${work.key.source}/${work.key.creatorId}"
    Column(modifier.testTag("comic-work-$tag").clip(shape).contrastOutline(shape).background(hoverTone(interaction)).padding(Spacing.sm)) {
        Column(
            Modifier.clip(MaterialTheme.shapes.medium).clickable(interaction, LocalIndication.current, onClickLabel = stringResource(Res.string.comics_work_open, title), role = Role.Button, onClick = onOpen),
        ) {
            Box {
                Thumbnail(
                    listOfNotNull(work.cover),
                    ContentType.COMIC,
                    Modifier.fillMaxWidth().testTag("comic-cover"),
                    aspect = CardShape.PORTRAIT.aspect,
                    itemSource = work.key.source,
                    decorative = true,
                    blurred = blurred,
                )
                if (saved != null) CoverStatus(saved, saved.cardProgress(null).unlessUnread(work.unread), ContentType.COMIC)
                if (work.unread > 0) {
                    val count = pluralStringResource(Res.plurals.comics_new_chapters, work.unread, work.unread)
                    BadgeBox(Modifier.align(Alignment.TopEnd).padding(Spacing.sm).testTag("comic-unread-$tag"), MaterialTheme.colorScheme.primary) {
                        Text(work.unread.toString(), Modifier.clearAndSetSemantics { contentDescription = count }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
            // why: a title that fits one line still reserves two, so cards in a row end at the same height and their Continue buttons line up (#1164)
            Row(Modifier.padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                // why: the card has no line of facts to hold the mark, so it stands before the title, on its first line
                if (name.translated) AiMark(Modifier.padding(top = 3.dp), spoken = true)
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        val next = work.next
        if (next == null) AllRead(Modifier.testTag("comic-read-$tag")) else ContinueButton(next, blurred) { onContinue(next) }
    }
}

@Composable
private fun ContinueButton(next: FeedItem, blurred: Boolean, onClick: () -> Unit) {
    val terms = remember { Terms.of(ContentType.COMIC) }
    val entry = next.entry
    // why: the button is narrow, so it names the chapter alone; the volume stays in what a screen reader says
    val chapter = entry?.number?.let { entryLabel(terms, null, it) }
    val line = if (chapter == null) stringResource(Res.string.comics_continue_plain) else stringResource(Res.string.comics_continue_short, chapter)
    val number = entry?.number?.let(::entryNumberText)
    val volume = entry?.section
    val spoken = when {
        number == null -> stringResource(Res.string.comics_continue_plain)
        volume == null -> stringResource(Res.string.comics_continue_spoken_chapter, number)
        else -> stringResource(Res.string.comics_continue_spoken_volume, volume, number)
    }
    FilledTonalButton(
        onClick,
        Modifier.fillMaxWidth().padding(top = Spacing.sm).semantics { contentDescription = if (blurred) spoken.masked() else spoken },
        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs),
    ) {
        Icon(Icons.Default.PlayArrow, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        // why: two lines of this style are as tall as the button, so a longer translation wraps and the row's cards stay level
        Text(if (blurred) line.masked() else line, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

// why: as tall as the Continue button with its touch target, so the cards of a row end at the same height
@Composable
private fun AllRead(modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(top = Spacing.sm).minimumInteractiveComponentSize().height(ButtonDefaults.MinHeight),
        horizontalArrangement = Arrangement.spacedBy(ButtonDefaults.IconSpacing, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Check, null, Modifier.size(ButtonDefaults.IconSize), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(Res.string.comics_all_read), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
